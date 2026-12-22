package com.kyou.imaginaryspacemeteoriteexcavation.processing.runtime;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.BooleanSupplier;
import java.util.function.Supplier;

import net.minecraft.item.ItemStack;
import net.minecraftforge.fluids.FluidStack;

import appeng.api.config.Actionable;
import appeng.api.config.PowerMultiplier;
import appeng.api.networking.energy.IEnergyGrid;
import appeng.api.networking.security.IActionHost;
import appeng.api.networking.security.MachineSource;
import appeng.api.networking.storage.IStorageGrid;
import appeng.api.storage.data.IAEFluidStack;
import appeng.api.storage.data.IAEItemStack;
import appeng.api.storage.data.IAEStack;
import appeng.me.GridAccessException;
import appeng.me.helpers.AENetworkProxy;
import appeng.util.Platform;
import appeng.util.item.AEFluidStack;
import appeng.util.item.AEItemStack;
import gregtech.api.metatileentity.implementations.MTEHatch;
import gregtech.api.metatileentity.implementations.MTEHatchInputBusCompressed;
import gregtech.common.tileentities.machines.MTEHatchInputBusME;
import gregtech.common.tileentities.machines.MTEHatchInputME;

/** Same-check backing-store validation. Only GT's endRecipeProcessing may perform the actual extraction. */
final class NativeInputChecks {

    private final List<BooleanSupplier> references = new ArrayList<>();
    private final List<Connection> connections = new ArrayList<>();
    private final Map<IStorageGrid, Set<IAEStack<?>>> seen = new IdentityHashMap<>();
    private final List<Offer> offers = new ArrayList<>();

    void addCompressedBus(MTEHatchInputBusCompressed bus) {
        references.add(() -> {
            if (bus.getSizeInventory() != bus.slotCount + 1) return false;
            for (int i = 0; i < bus.slotCount; i++) {
                if (!matchesCompressedSlot(
                    bus.getStackInSlot(i),
                    bus.getAEInventory()
                        .getAEStackInSlot(i)))
                    return false;
            }
            return true;
        });
    }

    static boolean matchesCompressedSlot(ItemStack offer, IAEItemStack actual) {
        // The native recipe view saturates at Integer.MAX_VALUE even for a quantum bus with a larger backing stack.
        return ItemStack.areItemStacksEqual(offer, actual == null ? null : actual.getItemStack());
    }

    void addStockingBus(MTEHatchInputBusME bus, List<Supplier<ItemStack>> items) {
        Connection connection = connect(bus, bus.getProxy());
        if (connection != null) {
            for (int i = 0; i < MTEHatchInputBusME.SLOT_COUNT; i++) {
                ItemStack stack = bus.getStackInSlot(i);
                if (stack == null || stack.stackSize == 0) continue;
                var identity = AEItemStack.create(stack);
                if (!distinct(connection, identity)) continue;
                offers.add(new Offer(connection, identity, items.size()));
                int index = i;
                items.add(() -> bus.getStackInSlot(index));
            }
        }
        // The manual slot has independent, physical contents even if it holds the same item as a stocking slot.
        items.add(() -> bus.getStackInSlot(MTEHatchInputBusME.SLOT_COUNT + bus.getManualSlot()));
    }

    void addStockingHatch(MTEHatchInputME hatch, List<Supplier<FluidStack>> fluids) {
        Connection connection = connect(hatch, hatch.getProxy());
        if (connection == null) return;
        FluidStack[] stored = hatch.getStoredFluids();
        // GT builds a new, compacted array on every call. Check the references once for the entire hatch.
        references.add(() -> {
            FluidStack[] current = hatch.getStoredFluids();
            if (current.length != stored.length) return false;
            for (int i = 0; i < stored.length; i++) if (stored[i] != current[i]) return false;
            return true;
        });
        for (FluidStack stack : stored) {
            if (stack == null || stack.amount == 0) continue;
            var identity = AEFluidStack.create(stack);
            if (!distinct(connection, identity)) continue;
            offers.add(new Offer(connection, identity, fluids.size()));
            fluids.add(() -> stack);
        }
    }

    private boolean distinct(Connection connection, IAEStack<?> identity) {
        // Two hatches on the same storage grid may both report its entire stock. AE identity includes NBT.
        return seen.computeIfAbsent(connection.storage, ignored -> new HashSet<>())
            .add(identity);
    }

    private Connection connect(MTEHatch hatch, AENetworkProxy proxy) {
        try {
            Connection connection = new Connection(hatch, proxy, proxy.getStorage(), proxy.getEnergy());
            connections.add(connection);
            return connection;
        } catch (GridAccessException unavailable) {
            // Even unused stocking hatches access the grid at the end of the native check.
            references.add(() -> false);
            return null;
        }
    }

    boolean canCommit(int[] items, int[] fluids) {
        if (!connections.isEmpty()) {
            Map<IEnergyGrid, Long> power = new IdentityHashMap<>();
            try {
                for (Connection connection : connections) {
                    if (connection.proxy.getStorage() != connection.storage
                        || connection.proxy.getEnergy() != connection.energy) return false;
                }
                for (Offer offer : offers) {
                    int amount = (offer.identity instanceof IAEFluidStack ? fluids : items)[offer.index];
                    if (amount > 0 && !offer.available(amount, power)) return false;
                }
            } catch (GridAccessException unavailable) {
                return false;
            }
            // Separate poweredExtraction simulations would spend the same available AE power several times.
            for (var entry : power.entrySet()) {
                long needed = entry.getValue();
                if (!(entry.getKey()
                    .extractAEPower(needed, Actionable.SIMULATE, PowerMultiplier.CONFIG) >= needed)) return false;
            }
        }
        for (BooleanSupplier check : references) if (!check.getAsBoolean()) return false;
        return true;
    }

    private record Connection(MTEHatch hatch, AENetworkProxy proxy, IStorageGrid storage, IEnergyGrid energy) {}

    private record Offer(Connection connection, IAEStack<?> identity, int index) {

        boolean available(int amount, Map<IEnergyGrid, Long> power) {
            var tile = connection.hatch.getBaseMetaTileEntity();
            if (!tile.isAllowedToWork() || !connection.proxy.isActive() || !(tile instanceof IActionHost host))
                return false;
            var storage = connection.storage;
            var source = new MachineSource(host);
            IAEStack<?> result;
            if (identity instanceof IAEItemStack item) {
                result = storage.getItemInventory()
                    .extractItems(
                        item.copy()
                            .setStackSize(amount),
                        Actionable.SIMULATE,
                        source);
            } else if (identity instanceof IAEFluidStack fluid) {
                result = storage.getFluidInventory()
                    .extractItems(
                        fluid.copy()
                            .setStackSize(amount),
                        Actionable.SIMULATE,
                        source);
            } else {
                return false;
            }
            if (result == null || !identity.equals(result) || result.getStackSize() != amount) return false;
            power.merge(connection.energy, Platform.ceilDiv(amount, identity.getAmountPerUnit()), Math::addExact);
            return true;
        }
    }
}
