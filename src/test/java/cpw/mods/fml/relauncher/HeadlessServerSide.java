package cpw.mods.fml.relauncher;

import java.io.File;

/** Supply the launcher's package-visible server defaults only inside the isolated test loader. */
public final class HeadlessServerSide {

    private HeadlessServerSide() {}

    public static void initialize(File home) {
        FMLLaunchHandler.side = Side.SERVER;
        FMLRelaunchLog.side = Side.SERVER;
        FMLInjectionData.minecraftHome = home;
    }
}
