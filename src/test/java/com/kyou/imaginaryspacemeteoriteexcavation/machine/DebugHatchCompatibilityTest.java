package com.kyou.imaginaryspacemeteoriteexcavation.machine;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNotSame;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertThrows;
import static org.junit.Assert.assertTrue;

import java.util.Arrays;
import java.util.Collections;
import java.util.List;

import net.minecraft.block.Block;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraftforge.fluids.Fluid;
import net.minecraftforge.fluids.FluidRegistry;
import net.minecraftforge.fluids.FluidStack;

import org.junit.BeforeClass;
import org.junit.Test;

import com.kyou.imaginaryspacemeteoriteexcavation.meteor.RecipeCatalogue;
import com.kyou.imaginaryspacemeteoriteexcavation.meteor.RecipeSnapshot;
import com.kyou.imaginaryspacemeteoriteexcavation.meteor.WeightedComponent;
import com.kyou.imaginaryspacemeteoriteexcavation.meteor.runtime.ItemIdentity;
import com.kyou.imaginaryspacemeteoriteexcavation.processing.BoundNetwork;
import com.kyou.imaginaryspacemeteoriteexcavation.processing.HeadlessForgeFixture;
import com.kyou.imaginaryspacemeteoriteexcavation.processing.MachinePower;
import com.kyou.imaginaryspacemeteoriteexcavation.processing.MeteorProcessPlanner;
import com.kyou.imaginaryspacemeteoriteexcavation.processing.PreparedProcess;
import com.kyou.imaginaryspacemeteoriteexcavation.processing.ProcessFailure;
import com.kyou.imaginaryspacemeteoriteexcavation.processing.ProcessingPorts;
import com.kyou.imaginaryspacemeteoriteexcavation.processing.runtime.LocalStartResources;
import com.kyou.imaginaryspacemeteoriteexcavation.processing.runtime.NativeInputChecksAssertions;
import com.kyou.imaginaryspacemeteoriteexcavation.processing.runtime.NativePowerSupply;

import bartworks.common.tileentities.tiered.MTEHumongousInputHatch;
import ggfab.mte.MTELinkedInputBus;
import gregtech.api.enums.ItemList;
import gregtech.api.interfaces.ITexture;
import gregtech.api.metatileentity.implementations.MTEHatchEnergy;
import gregtech.api.metatileentity.implementations.MTEHatchEnergyDebug;
import gregtech.api.metatileentity.implementations.MTEHatchInput;
import gregtech.api.metatileentity.implementations.MTEHatchInputBus;
import gregtech.api.metatileentity.implementations.MTEHatchInputBusDebug;
import gregtech.api.metatileentity.implementations.MTEHatchInputDebug;
import gregtech.api.metatileentity.implementations.MTEHatchMultiInput;
import gregtech.api.metatileentity.implementations.MTEHatchQuadrupleHumongous;
import gregtech.common.tileentities.machines.MTEHatchInputBusME;
import gregtech.common.tileentities.machines.MTEHatchInputME;
import gregtech.common.tileentities.machines.StockingGridFixture;
import gtPlusPlus.xmod.gregtech.api.metatileentity.implementations.MTEHatchSuperBusInput;
import tectech.thing.metaTileEntity.hatch.MTEHatchCreativeMaintenance;

/** Actual fixed-version hatch classes and public callbacks, without World or a rendered structure. */
public final class DebugHatchCompatibilityTest {

    private static Item focus, ore, filler;
    private static Fluid drilling, otherFluid;
    private static MeteoriteExcavation prototype;

    @BeforeClass
    public static void registerTestFixtures() {
        if (!HeadlessForgeFixture.inside()) return;
        Block.registerBlocks();
        Item.registerItems();
        focus = item(30001, "focus");
        ore = item(30002, "ore");
        filler = item(30003, "filler");
        drilling = new Fluid("isme_debug_drilling");
        FluidRegistry.registerFluid(drilling);
        otherFluid = new Fluid("isme_debug_other");
        FluidRegistry.registerFluid(otherFluid);
        ItemList.sDrillingFluid = drilling;
        gregtech.api.GregTechAPI.sPreloadStarted = true;
        gregtech.api.GregTechAPI.sPostloadStarted = false;
        prototype = new MeteoriteExcavation(31976, "isme_debug_controller", "Debug compatibility test");
    }

    private static Item item(int id, String name) {
        Item result = new Item();
        Item.itemRegistry.addObject(id, "minecraft:isme_debug_" + name, result);
        return result;
    }

    private boolean delegated(String name) throws Exception {
        if (HeadlessForgeFixture.inside()) return false;
        String previous = Thread.currentThread()
            .getName();
        try {
            Thread.currentThread()
                .setName("Server thread");
            HeadlessForgeFixture.run(getClass().getName(), name);
        } finally {
            Thread.currentThread()
                .setName(previous);
        }
        return true;
    }

    private static MTEHatchInputBusDebug debug(int amount, boolean finite) {
        MTEHatchInputBusDebug bus = new MTEHatchInputBusDebug(
            "debug_input",
            (byte) 1,
            new String[0],
            new ITexture[0][][]);
        new PublicTileFixture().bind(bus);
        bus.stackSizeParseAs = amount;
        bus.finiteMode = finite;
        ItemStack sample = new ItemStack(focus);
        sample.setTagCompound(new NBTTagCompound());
        sample.getTagCompound()
            .setString("identity", "original");
        bus.phantomHolder.setStackInSlot(0, sample);
        return bus;
    }

    private static MTEHatchInput fluid(int amount) {
        MTEHatchInput hatch = new MTEHatchInput("debug_test_fluid", 1, new String[0], new ITexture[0][][]);
        new PublicTileFixture().bind(hatch);
        hatch.mFluid = new FluidStack(drilling, amount);
        return hatch;
    }

    private static MTEHatchInputDebug debugFluid() {
        MTEHatchInputDebug hatch = new MTEHatchInputDebug("debug_fluid", 14, new String[0], new ITexture[0][][]);
        new PublicTileFixture().bind(hatch);
        return hatch;
    }

    private static LocalStartResources resources(MTEHatchInputBusDebug bus, MTEHatchInput fluid) {
        return LocalStartResources.ordinary(Collections.singletonList(bus), Collections.singletonList(fluid));
    }

    private static final class Network implements ProcessingPorts.LpAccess {

        private int amount = 100, charges;

        public long balance(String owner) {
            return amount;
        }

        public boolean debit(String owner, int cost) {
            amount -= cost;
            charges++;
            return true;
        }
    }

    private static PreparedProcess<ItemIdentity> plan(LocalStartResources resources, Network network) {
        RecipeCatalogue.Entry<ItemIdentity> recipe = new RecipeCatalogue.Entry<>(
            "standard:debug_test",
            "test",
            "source",
            new RecipeSnapshot<>(
                ItemIdentity.focusSignature(new ItemStack(focus)),
                1,
                4,
                0,
                Arrays.asList(
                    new WeightedComponent<>(new ItemIdentity(new ItemStack(ore)), 8),
                    new WeightedComponent<>(new ItemIdentity(new ItemStack(filler)), 87)),
                Collections.emptyList(),
                ItemIdentity::signature));
        MeteorProcessPlanner<ItemIdentity> planner = new MeteorProcessPlanner<>((ticks, power, choose, advance) -> {
            int count = choose.applyAsInt(3);
            advance.accept(count);
            return ProcessingPorts.Schedule.success(count, 100, 3072);
        });
        return planner.prepare(
            recipe,
            12,
            () -> new BoundNetwork("owner", "orb", false),
            resources,
            network,
            MachinePower.fromHatches(1, 0, new long[] { 8192 }, new long[] { 2 }),
            item -> true,
            items -> true,
            () -> true).process;
    }

    @Test
    public void nativeDebugHatchesPreserveInputPowerAndMaintenanceContracts() throws Exception {
        if (delegated("nativeDebugHatchesPreserveInputPowerAndMaintenanceContracts")) return;
        // Share one isolated native class loader across the related native hatch scenarios.
        finiteDebugSlotZeroAndOrdinaryInputChargeTheSameWholeBatch();
        infiniteOffersAndFiniteLimitsRemainReusable();
        debugConfigurationChangesRejectStartBeforeLpOrFluidCharges();
        debugWhitelistDoesNotAdmitUnknownInputSubclasses();
        debugEnergyUsesConfiguredAmperageButNormalSingleHatchStaysOneAmp();
        nativeEnergyAdderAndRuntimeDrainAcceptDebugHatch();
        nativeDebugMaintenanceRepairsAndResetsItsToolFlags();
        debugFluidUsesAllSlotsAndPreservesSamplesAcrossBatches();
        debugFluidAndOrdinaryHatchesRespectAllocationOrder();
        debugFluidLongTotalsAndFullValueRevalidation();
        debugFluidWhitelistAndNonDrillingFluidsStayIsolated();
    }

    private void finiteDebugSlotZeroAndOrdinaryInputChargeTheSameWholeBatch() {
        MTEHatchInputBusDebug debug = debug(4, true);
        MeteoriteExcavation machine = (MeteoriteExcavation) prototype.newMetaEntity(null);
        new PublicTileFixture().bind(machine);
        assertTrue(machine.addInputBusToMachineList(debug.getBaseMetaTileEntity(), 62));
        debug.setInventorySlotContents(debug.getCircuitSlot(), new ItemStack(focus, 50));
        assertEquals(16, LocalStartResources.recipeCircuitSlot(debug));
        // Native circuit setters normalize to zero; even a nonzero saved circuit must remain excluded.
        assertEquals(0, debug.getStackInSlot(16).stackSize);
        debug.getStackInSlot(16).stackSize = 50;
        assertEquals(50, debug.getStackInSlot(16).stackSize);
        MTEHatchInputBus real = new MTEHatchInputBus("real_input", 1, 2, new String[0], new ITexture[0][][]);
        new PublicTileFixture().bind(real);
        real.setInventorySlotContents(0, new ItemStack(focus, 2));
        MTEHatchInput fluid = fluid(100);
        LocalStartResources local = LocalStartResources
            .ordinary(Arrays.asList(real, debug), Collections.singletonList(fluid));
        assertEquals(
            6,
            local.capture(ItemIdentity.focusSignature(new ItemStack(focus)))
                .focuses());
        Network network = new Network();
        PreparedProcess<ItemIdentity> prepared = plan(local, network);
        assertNotNull(prepared);
        assertEquals(3, prepared.schedule().batch);
        assertEquals(
            56,
            prepared.prefilterYield()
                .prefilterTotal());
        assertEquals(ProcessFailure.NONE, prepared.start());
        assertEquals(0, real.getStackInSlot(0).stackSize);
        assertEquals(4, debug.getStackInSlot(0).stackSize);
        assertEquals(1, debug.phantomHolder.getStackInSlot(0).stackSize);
        assertEquals(50, debug.getStackInSlot(16).stackSize);
        assertEquals(44, fluid.getFluid().amount);
        assertEquals(88, network.amount);
        assertEquals(1, network.charges);
        assertEquals(ProcessFailure.ALREADY_DECIDED, prepared.start());
        assertEquals(1, network.charges);
    }

    private void infiniteOffersAndFiniteLimitsRemainReusable() {
        MTEHatchInputBusDebug debug = debug(2, false);
        assertNotSame(debug.getStackInSlot(0), debug.getStackInSlot(0));
        ProcessingPorts.Snapshot snapshot = resources(debug, fluid(100))
            .capture(ItemIdentity.focusSignature(new ItemStack(focus)));
        assertEquals(Integer.MAX_VALUE, snapshot.focuses());
        ProcessingPorts.Debit debit = snapshot.prepareDebit(Integer.MAX_VALUE, 0);
        assertTrue(debit.unchanged());
        debit.apply();
        assertFalse(debit.unchanged());
        assertEquals(Integer.MAX_VALUE, debug.getStackInSlot(0).stackSize);
        assertEquals(1, debug.phantomHolder.getStackInSlot(0).stackSize);
        debug.finiteMode = true;
        PreparedProcess<ItemIdentity> finite = plan(resources(debug, fluid(100)), new Network());
        assertEquals(2, finite.schedule().batch);
        assertEquals(ProcessFailure.NONE, finite.start());
        assertEquals(2, debug.getStackInSlot(0).stackSize);
    }

    private void debugConfigurationChangesRejectStartBeforeLpOrFluidCharges() {
        for (int change = 0; change < 4; change++) {
            MTEHatchInputBusDebug debug = debug(4, true);
            MTEHatchInput fluid = fluid(100);
            Network network = new Network();
            PreparedProcess<ItemIdentity> prepared = plan(resources(debug, fluid), network);
            assertNotNull(prepared);
            if (change == 0) debug.stackSizeParseAs = 1;
            if (change == 1) debug.finiteMode = false;
            if (change == 2) debug.phantomHolder.getStackInSlot(0)
                .getTagCompound()
                .setString("identity", "changed");
            if (change == 3) debug.phantomHolder.setStackInSlot(0, null);
            assertEquals(ProcessFailure.CONDITIONS_CHANGED, prepared.start());
            assertEquals(100, network.amount);
            assertEquals(0, network.charges);
            assertEquals(100, fluid.getFluid().amount);
        }
    }

    private void debugWhitelistDoesNotAdmitUnknownInputSubclasses() {
        MTEHatchInputBus unknown = new MTEHatchInputBus("unknown", 1, 2, new String[0], new ITexture[0][][]) {};
        assertFalse(LocalStartResources.supportsItemBus(unknown));
        assertTrue(LocalStartResources.supportsItemBus(debug(1, true)));
        assertThrows(
            UnsupportedOperationException.class,
            () -> LocalStartResources.ordinary(Collections.singletonList(unknown), Collections.emptyList()));
    }

    private void debugEnergyUsesConfiguredAmperageButNormalSingleHatchStaysOneAmp() {
        MTEHatchEnergyDebug debug = new MTEHatchEnergyDebug(
            "debug_energy",
            (byte) 5,
            new String[0],
            new ITexture[0][][]);
        PublicTileFixture tile = new PublicTileFixture();
        tile.voltage = debug.maxEUInput();
        tile.bind(debug);
        MachinePower defaults = NativePowerSupply.capture(Collections.singletonList(debug), Collections.emptyList());
        assertEquals(8589934592L, defaults.voltage());
        assertEquals(2, defaults.amperage());
        assertEquals(17179869184L, defaults.eut());
        debug.setVoltageTier(5);
        debug.setAmperage(8);
        tile.voltage = debug.maxEUInput();
        MachinePower power = NativePowerSupply.capture(Collections.singletonList(debug), Collections.emptyList());
        assertEquals(8192, power.voltage());
        assertEquals(8, power.amperage());
        assertEquals(65536, power.eut());
        debug.setAmperage(16);
        assertEquals(
            16,
            NativePowerSupply.capture(Collections.singletonList(debug), Collections.emptyList())
                .amperage());
        MTEHatchEnergy normal = new MTEHatchEnergy("normal_energy", 5, new String[0], new ITexture[0][][]);
        new PublicTileFixture().bind(normal);
        assertEquals(
            1,
            NativePowerSupply.capture(Collections.singletonList(normal), Collections.emptyList())
                .amperage());
        assertThrows(
            IllegalArgumentException.class,
            () -> MachinePower.fromHatches(1, 1, new long[] { 8192, 8192 }, new long[] { 8, 8 }, true));
        debug.setAmperage(0);
        assertThrows(
            IllegalArgumentException.class,
            () -> NativePowerSupply.capture(Collections.singletonList(debug), Collections.emptyList()));
    }

    private void nativeEnergyAdderAndRuntimeDrainAcceptDebugHatch() {
        MeteoriteExcavation machine = (MeteoriteExcavation) prototype.newMetaEntity(null);
        new PublicTileFixture().bind(machine);
        MTEHatchEnergyDebug debug = new MTEHatchEnergyDebug(
            "debug_energy",
            (byte) 5,
            new String[0],
            new ITexture[0][][]);
        PublicTileFixture supply = new PublicTileFixture();
        supply.energy = 10000;
        assertTrue(machine.addEnergyInputToMachineList(supply.bind(debug), 62));
        assertEquals(1, machine.normalEnergyHatches());
        assertTrue(machine.drainEnergyInput(3072));
        assertEquals(6928, supply.energy);
    }

    private void nativeDebugMaintenanceRepairsAndResetsItsToolFlags() {
        MeteoriteExcavation machine = (MeteoriteExcavation) prototype.newMetaEntity(null);
        new PublicTileFixture().bind(machine);
        MTEHatchCreativeMaintenance debug = new MTEHatchCreativeMaintenance(
            "debug_maintenance",
            1,
            new String[0],
            new ITexture[0][][]);
        assertTrue(machine.addMaintenanceToMachineList(new PublicTileFixture().bind(debug), 62));
        assertEquals(0, machine.getRepairStatus());
        machine.checkMaintenance();
        assertEquals(6, machine.getRepairStatus());
        assertTrue(
            debug.mWrench && debug.mScrewdriver
                && debug.mSoftMallet
                && debug.mHardHammer
                && debug.mSolderingTool
                && debug.mCrowbar);
        machine.mWrench = false;
        machine.checkMaintenance();
        assertEquals(6, machine.getRepairStatus());
        assertTrue(debug.mWrench);
    }

    private void debugFluidUsesAllSlotsAndPreservesSamplesAcrossBatches() {
        MTEHatchInputDebug hatch = debugFluid();
        hatch.fluidList[0] = new FluidStack(otherFluid, 1);
        hatch.fluidList[15] = new FluidStack(drilling, 1);
        assertEquals(
            otherFluid,
            hatch.getFluid()
                .getFluid());
        MeteoriteExcavation machine = (MeteoriteExcavation) prototype.newMetaEntity(null);
        new PublicTileFixture().bind(machine);
        assertTrue(machine.addInputHatchToMachineList(hatch.getBaseMetaTileEntity(), 62));
        LocalStartResources local = resources(debug(4, true), hatch);
        assertEquals(
            Integer.MAX_VALUE,
            local.capture(ItemIdentity.focusSignature(new ItemStack(focus)))
                .drillingLiters());
        Network network = new Network();
        for (int batch = 0; batch < 2; batch++) {
            PreparedProcess<ItemIdentity> prepared = plan(local, network);
            assertNotNull(prepared);
            assertEquals(3, prepared.schedule().batch);
            assertEquals(
                56,
                prepared.prefilterYield()
                    .prefilterTotal());
            assertEquals(ProcessFailure.NONE, prepared.start());
            assertEquals(ProcessFailure.ALREADY_DECIDED, prepared.start());
        }
        assertEquals(76, network.amount);
        assertEquals(2, network.charges);
        assertEquals(1, hatch.fluidList[0].amount);
        assertEquals(1, hatch.fluidList[15].amount);
        NBTTagCompound saved = new NBTTagCompound();
        hatch.saveNBTData(saved);
        MTEHatchInputDebug restored = debugFluid();
        restored.loadNBTData(saved);
        assertEquals(
            Integer.MAX_VALUE,
            resources(debug(1, true), restored).capture(ItemIdentity.focusSignature(new ItemStack(focus)))
                .drillingLiters());
        assertEquals(1, restored.fluidList[15].amount);
    }

    private void debugFluidAndOrdinaryHatchesRespectAllocationOrder() {
        for (boolean virtualFirst : new boolean[] { false, true }) {
            MTEHatchInputDebug hatch = debugFluid();
            hatch.fluidList[15] = new FluidStack(drilling, 1);
            MTEHatchInput real = fluid(20);
            LocalStartResources local = LocalStartResources.ordinary(
                Collections.singletonList(debug(4, true)),
                virtualFirst ? Arrays.asList(hatch, real) : Arrays.asList(real, hatch));
            Network network = new Network();
            PreparedProcess<ItemIdentity> prepared = plan(local, network);
            assertNotNull(prepared);
            assertEquals(ProcessFailure.NONE, prepared.start());
            assertEquals(virtualFirst ? 20 : 0, real.getFluid().amount);
            assertEquals(1, hatch.fluidList[15].amount);
            assertEquals(88, network.amount);
            assertEquals(1, network.charges);
        }
    }

    private void debugFluidLongTotalsAndFullValueRevalidation() {
        String signature = ItemIdentity.focusSignature(new ItemStack(focus));
        MTEHatchInputDebug hatch = debugFluid();
        hatch.fluidList[0] = new FluidStack(drilling, 1);
        hatch.fluidList[15] = new FluidStack(drilling, 1);
        ProcessingPorts.Snapshot snapshot = resources(debug(4, true), hatch).capture(signature);
        assertEquals(2L * Integer.MAX_VALUE, snapshot.drillingLiters());
        ProcessingPorts.Debit debit = snapshot.prepareDebit(0, 2L * Integer.MAX_VALUE);
        assertTrue(debit.unchanged());
        // Replacing the phantom object with the same exposed value is safe; it is not physical storage.
        hatch.fluidList[15] = hatch.fluidList[15].copy();
        assertTrue(debit.unchanged());
        debit.apply();
        assertFalse(debit.unchanged());
        assertEquals(1, hatch.fluidList[0].amount);
        assertEquals(1, hatch.fluidList[15].amount);
        for (int change = 0; change < 4; change++) {
            MTEHatchInputDebug changed = debugFluid();
            changed.fluidList[15] = new FluidStack(drilling, 1);
            MTEHatchInput real = fluid(20);
            Network network = new Network();
            LocalStartResources local = LocalStartResources
                .ordinary(Collections.singletonList(debug(4, true)), Arrays.asList(real, changed));
            PreparedProcess<ItemIdentity> prepared = plan(local, network);
            assertNotNull(prepared);
            if (change == 0) changed.fluidList[15] = null;
            if (change == 1) changed.fluidList[15] = new FluidStack(otherFluid, 1);
            if (change == 2) {
                changed.fluidList[15].tag = new NBTTagCompound();
                changed.fluidList[15].tag.setString("identity", "changed");
            }
            if (change == 3) changed.fluidList[0] = new FluidStack(drilling, 1);
            assertEquals(ProcessFailure.CONDITIONS_CHANGED, prepared.start());
            assertEquals(100, network.amount);
            assertEquals(0, network.charges);
            assertEquals(20, real.getFluid().amount);
        }
    }

    private void debugFluidWhitelistAndNonDrillingFluidsStayIsolated() {
        MTEHatchInputDebug hatch = debugFluid();
        assertTrue(LocalStartResources.supportsFluidHatch(hatch));
        assertEquals(
            0,
            resources(debug(1, true), hatch).capture(ItemIdentity.focusSignature(new ItemStack(focus)))
                .drillingLiters());
        hatch.fluidList[0] = new FluidStack(otherFluid, 1);
        assertEquals(
            0,
            resources(debug(1, true), hatch).capture(ItemIdentity.focusSignature(new ItemStack(focus)))
                .drillingLiters());
        MTEHatchInput unknown = new MTEHatchInput("unknown_fluid", 1, new String[0], new ITexture[0][][]) {};
        assertFalse(LocalStartResources.supportsFluidHatch(unknown));
        assertThrows(
            UnsupportedOperationException.class,
            () -> LocalStartResources.ordinary(Collections.emptyList(), Collections.singletonList(unknown)));
    }

    private static MeteoriteExcavation controller() {
        MeteoriteExcavation machine = (MeteoriteExcavation) prototype.newMetaEntity(null);
        new PublicTileFixture().bind(machine);
        return machine;
    }

    private static MTEHatchInputBusME stockingBus(StockingGridFixture grid, boolean advanced) {
        var bus = new MTEHatchInputBusME(
            "stocking_bus",
            advanced,
            advanced ? 6 : 4,
            new String[0],
            new ITexture[0][][]);
        new PublicTileFixture().bind(bus);
        grid.attach(bus);
        bus.setSlotConfig(0, new ItemStack(focus));
        return bus;
    }

    private static MTEHatchInputME stockingHatch(StockingGridFixture grid, boolean advanced) {
        var hatch = new MTEHatchInputME(
            "stocking_hatch",
            advanced,
            advanced ? 9 : 8,
            new String[0],
            new ITexture[0][][]);
        new PublicTileFixture().bind(hatch);
        grid.attach(hatch);
        hatch.setSlotConfig(15, new FluidStack(drilling, 1));
        return hatch;
    }

    @Test
    public void nativeStockingInputsRevalidateAndCommitOnce() throws Exception {
        if (delegated("nativeStockingInputsRevalidateAndCommitOnce")) return;
        HeadlessForgeFixture.initializeStorageApi();
        stockingTiersShareStockAndCommitTheNativeDeltaOnce();
        stockingChangesAndSharedPowerShortageRejectBeforePayment();
        independentGridsAndManualSlotContributeSeparateFocuses();
        NativeInputChecksAssertions.compressedAndQuantumOffersMustMatchLiveAeSlots(new ItemStack(focus, 1024));
    }

    private void stockingTiersShareStockAndCommitTheNativeDeltaOnce() {
        for (boolean advanced : new boolean[] { false, true }) {
            var grid = new StockingGridFixture();
            var machine = controller();
            var bus = stockingBus(grid, advanced);
            var second = stockingBus(grid, !advanced);
            var hatch = stockingHatch(grid, advanced);
            var duplicate = stockingHatch(grid, !advanced);
            bus.setSlotConfig(15, new ItemStack(focus));
            bus.mInventory[bus.getManualSlot()] = new ItemStack(focus, 2);
            bus.mInventory[bus.getCircuitSlot()] = new ItemStack(focus, 50);
            var buses = Arrays.<MTEHatchInputBus>asList(bus, second);
            var hatches = Arrays.<MTEHatchInput>asList(hatch, duplicate);
            for (var b : buses) assertTrue(machine.addInputBusToMachineList(b.getBaseMetaTileEntity(), 50));
            for (var h : hatches) assertTrue(machine.addInputHatchToMachineList(h.getBaseMetaTileEntity(), 50));
            machine.startRecipeProcessing();
            assertEquals(16, LocalStartResources.recipeCircuitSlot(bus));
            assertEquals(10, bus.getStackInSlot(0).stackSize);
            var resources = LocalStartResources.ordinary(buses, hatches);
            var snapshot = resources.capture(ItemIdentity.focusSignature(new ItemStack(focus)));
            assertEquals(12, snapshot.focuses());
            assertEquals(1000, snapshot.drillingLiters());
            var network = new Network();
            var prepared = plan(resources, network);
            assertNotNull(prepared);
            assertEquals(ProcessFailure.NONE, prepared.start());
            assertEquals(ProcessFailure.ALREADY_DECIDED, prepared.start());
            assertEquals(1, network.charges);
            assertEquals(88, network.amount);
            assertEquals(10, grid.items);
            assertEquals(1000, grid.liters);
            assertEquals(7, bus.getStackInSlot(0).stackSize);
            assertEquals(50, bus.getStackInSlot(16).stackSize);
            assertEquals(2, bus.getStackInSlot(17).stackSize);
            machine.updateSlots();
            machine.endRecipeProcessing();
            assertEquals(7, grid.items);
            assertEquals(944, grid.liters);
            assertEquals(1, grid.itemCharges);
            assertEquals(1, grid.fluidCharges);
            assertEquals(996, grid.power, 0);
            assertEquals(1, bus.getSlotConfig(0).stackSize);
            assertEquals(1, hatch.getSlotConfig(15).amount);
        }
    }

    private void stockingChangesAndSharedPowerShortageRejectBeforePayment() {
        for (int change = 0; change < 6; change++) {
            var grid = new StockingGridFixture();
            var bus = stockingBus(grid, true);
            var hatch = stockingHatch(grid, false);
            var real = fluid(20);
            var machine = controller();
            assertTrue(machine.addInputBusToMachineList(bus.getBaseMetaTileEntity(), 50));
            assertTrue(machine.addInputHatchToMachineList(hatch.getBaseMetaTileEntity(), 50));
            machine.startRecipeProcessing();
            var network = new Network();
            var prepared = plan(LocalStartResources.ordinary(List.of(bus), List.of(real, hatch)), network);
            assertNotNull(prepared);
            switch (change) {
                case 0 -> grid.items = 2;
                case 1 -> grid.liters = 35;
                case 2 -> grid.power = 3;
                case 3 -> grid.active = false;
                case 4 -> hatch.setSlotConfig(15, new FluidStack(otherFluid, 1));
                case 5 -> bus.setSlotConfig(0, new ItemStack(ore));
            }
            assertEquals(ProcessFailure.CONDITIONS_CHANGED, prepared.start());
            machine.endRecipeProcessing();
            assertEquals(0, network.charges);
            assertEquals(20, real.getFluid().amount);
            assertEquals(0, grid.itemCharges);
            assertEquals(0, grid.fluidCharges);
        }
    }

    private void independentGridsAndManualSlotContributeSeparateFocuses() {
        var first = new StockingGridFixture();
        var second = new StockingGridFixture();
        first.items = 1;
        second.items = 1;
        var a = stockingBus(first, false);
        var b = stockingBus(second, true);
        b.mInventory[b.getManualSlot()] = new ItemStack(focus, 1);
        var machine = controller();
        assertTrue(machine.addInputBusToMachineList(a.getBaseMetaTileEntity(), 50));
        assertTrue(machine.addInputBusToMachineList(b.getBaseMetaTileEntity(), 50));
        machine.startRecipeProcessing();
        var network = new Network();
        var tank = fluid(100);
        var prepared = plan(LocalStartResources.ordinary(List.of(a, b), List.of(tank)), network);
        assertEquals(3, prepared.schedule().batch);
        assertEquals(ProcessFailure.NONE, prepared.start());
        machine.updateSlots();
        machine.endRecipeProcessing();
        assertEquals(0, first.items);
        assertEquals(0, second.items);
        assertEquals(44, tank.getFluid().amount);
        assertEquals(1, network.charges);
        assertNull(b.mInventory[b.getManualSlot()]);
    }

    @Test
    public void superBusLastSlotAndUnlinkedBusRespectCircuitBoundaries() throws Exception {
        if (delegated("superBusLastSlotAndUnlinkedBusRespectCircuitBoundaries")) return;
        var large = new MTEHatchSuperBusInput("super", 5, new String[0], new ITexture[0][][]);
        var linked = new MTELinkedInputBus("linked", 5, new String[0], new ITexture[0][][]);
        new PublicTileFixture().bind(large);
        new PublicTileFixture().bind(linked);
        int last = large.getCircuitSlot() - 1;
        large.mInventory[last] = new ItemStack(focus, 3);
        large.mInventory[last + 1] = new ItemStack(focus, 60);
        linked.mInventory[0] = new ItemStack(focus, 50);
        linked.startRecipeProcessing();
        var resources = LocalStartResources.ordinary(List.of(large, linked), List.of(fluid(100)));
        assertEquals(
            3,
            resources.capture(ItemIdentity.focusSignature(new ItemStack(focus)))
                .focuses());
        assertEquals(ProcessFailure.NONE, plan(resources, new Network()).start());
        assertEquals(0, large.mInventory[last].stackSize);
        assertEquals(60, large.mInventory[last + 1].stackSize);
        assertEquals(50, linked.mInventory[0].stackSize);
        assertTrue(
            linked.endRecipeProcessing(controller())
                .wasSuccessful());
    }

    @Test
    public void humongousAndMultiTankHatchesUseAllPhysicalTanksAndLongTotals() throws Exception {
        if (delegated("humongousAndMultiTankHatchesUseAllPhysicalTanksAndLongTotals")) return;
        var machine = controller();
        var huge = new MTEHumongousInputHatch("huge", 13, new String[0], new ITexture[0][][]);
        var quad = new MTEHatchMultiInput("quad", 4, 5, new String[0], new ITexture[0][][]);
        var giantQuad = new MTEHatchQuadrupleHumongous("giant_quad", 4, 13, new String[0], new ITexture[0][][]);
        var hatches = List.<MTEHatchInput>of(huge, quad, giantQuad);
        for (var hatch : hatches)
            assertTrue(machine.addInputHatchToMachineList(new PublicTileFixture().bind(hatch), 50));
        huge.mFluid = new FluidStack(drilling, 2_000_000_000);
        quad.setFluid(new FluidStack(otherFluid, 500), 0);
        quad.setFluid(new FluidStack(drilling, 32), 3);
        giantQuad.setFluid(new FluidStack(drilling, 500_000_000), 2);
        var resources = LocalStartResources.ordinary(List.of(debug(4, true)), hatches);
        var snapshot = resources.capture(ItemIdentity.focusSignature(new ItemStack(focus)));
        assertEquals(2_500_000_032L, snapshot.drillingLiters());
        var debit = snapshot.prepareDebit(1, 2_400_000_032L);
        assertTrue(debit.unchanged());
        debit.apply();
        assertEquals(0, huge.mFluid.amount);
        assertEquals(500, quad.getFluid(0).amount);
        assertEquals(0, quad.getFluid(3).amount);
        assertEquals(100_000_000, giantQuad.getFluid(2).amount);
        var network = new Network();
        var prepared = plan(resources, network);
        giantQuad.setFluid(
            giantQuad.getFluid(2)
                .copy(),
            2);
        assertEquals(ProcessFailure.CONDITIONS_CHANGED, prepared.start());
        assertEquals(0, network.charges);
        assertEquals(100_000_000, giantQuad.getFluid(2).amount);
    }
}
