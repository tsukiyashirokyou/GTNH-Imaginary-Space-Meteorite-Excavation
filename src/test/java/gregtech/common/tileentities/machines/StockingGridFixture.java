package gregtech.common.tileentities.machines;

import java.lang.reflect.InvocationHandler;
import java.lang.reflect.Proxy;

import appeng.api.config.Actionable;
import appeng.api.networking.energy.IEnergyGrid;
import appeng.api.networking.storage.IStorageGrid;
import appeng.api.storage.IMEMonitor;
import appeng.api.storage.data.IAEStack;
import appeng.me.helpers.AENetworkProxy;
import appeng.me.helpers.IGridProxyable;

/** Test package access only to attach a controlled AE proxy to the exact GT classes. */
public final class StockingGridFixture {

    public long items = 10, liters = 1000;
    public double power = 1000;
    public int itemCharges, fluidCharges;
    public boolean active = true;
    private final IMEMonitor<?> itemMonitor = monitor(false);
    private final IMEMonitor<?> fluidMonitor = monitor(true);
    private final IStorageGrid storage = proxy(IStorageGrid.class, (p, method, args) -> switch (method.getName()) {
        case "getItemInventory" -> itemMonitor;
        case "getFluidInventory" -> fluidMonitor;
        default -> throw new AssertionError(method);
    });
    private final IEnergyGrid energy = proxy(IEnergyGrid.class, (p, method, args) -> {
        if (!method.getName()
            .equals("extractAEPower")) throw new AssertionError(method);
        double taken = Math.min(power, (double) args[0]);
        if (args[1] == Actionable.MODULATE) power -= taken;
        return taken;
    });

    private static <T> T proxy(Class<T> type, InvocationHandler handler) {
        return type.cast(Proxy.newProxyInstance(type.getClassLoader(), new Class<?>[] { type }, handler));
    }

    private IMEMonitor<?> monitor(boolean fluid) {
        return proxy(IMEMonitor.class, (p, method, args) -> {
            if (!method.getName()
                .equals("extractItems")) throw new AssertionError(method);
            IAEStack<?> request = (IAEStack<?>) args[0];
            long taken = Math.min(fluid ? liters : items, request.getStackSize());
            if (taken <= 0) return null;
            if (args[1] == Actionable.MODULATE) {
                if (fluid) {
                    liters -= taken;
                    fluidCharges++;
                } else {
                    items -= taken;
                    itemCharges++;
                }
            }
            return request.copy()
                .setStackSize(taken);
        });
    }

    public void attach(MTEHatchInputBusME bus) {
        bus.gridProxy = network(bus);
    }

    public void attach(MTEHatchInputME hatch) {
        hatch.gridProxy = network(hatch);
    }

    private AENetworkProxy network(IGridProxyable owner) {
        return new AENetworkProxy(owner, "test", null, false) {

            @Override
            public boolean isReady() {
                return true;
            }

            @Override
            public boolean isActive() {
                return active;
            }

            @Override
            public IStorageGrid getStorage() {
                return storage;
            }

            @Override
            public IEnergyGrid getEnergy() {
                return energy;
            }
        };
    }
}
