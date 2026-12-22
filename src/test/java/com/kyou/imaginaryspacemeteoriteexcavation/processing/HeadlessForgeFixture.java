package com.kyou.imaginaryspacemeteoriteexcavation.processing;

import java.io.File;
import java.lang.reflect.InvocationTargetException;
import java.net.URL;
import java.net.URLClassLoader;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.Set;

import net.minecraft.launchwrapper.Launch;
import net.minecraft.launchwrapper.LaunchClassLoader;

import org.junit.rules.TemporaryFolder;

/** Test-only public class-loader/Loader.injectData bridge. No transformers or private access. */
public final class HeadlessForgeFixture {

    private HeadlessForgeFixture() {}

    public static boolean inside() {
        return HeadlessForgeFixture.class.getClassLoader() instanceof LaunchClassLoader;
    }

    /** AE2's Platform needs Loader.isModLoaded. Stop after FML creates its mod index, before classpath discovery. */
    public static void initializeStorageApi() {
        if (!inside()) throw new IllegalStateException("Isolated test loader required");
        var out = System.out;
        var err = System.err;
        try {
            cpw.mods.fml.common.Loader.instance()
                .loadMods();
            throw new AssertionError("Unexpected classpath discovery");
        } catch (IndexReady expected) {
            cpw.mods.fml.server.FMLServerHandler.instance();
            appeng.core.AEConfig.instance = new appeng.core.AEConfig(
                new File(
                    cpw.mods.fml.common.Loader.instance()
                        .getConfigDir(),
                    "ae-test.cfg"));
            // AEApi builds its block/item definitions and registers entities when the first AE stack is made.
            var metadata = new cpw.mods.fml.common.ModMetadata();
            metadata.modId = appeng.core.AppEng.MOD_ID;
            cpw.mods.fml.common.Loader.instance()
                .getActiveModList()
                .add(new cpw.mods.fml.common.DummyModContainer(metadata) {

                    @Override
                    public Object getMod() {
                        return appeng.core.AppEng.instance();
                    }
                });
        } finally {
            System.setOut(out);
            System.setErr(err);
        }
    }

    private static final class IndexReady extends Error {
    }

    public static final class StopBeforeDiscovery {

        public StopBeforeDiscovery() {
            throw new IndexReady();
        }
    }

    public static synchronized void run(String testClass, String method) throws Exception {
        Set<URL> urls = new LinkedHashSet<>();
        for (ClassLoader current = HeadlessForgeFixture.class.getClassLoader(); current
            != null; current = current.getParent()) {
            if (current instanceof URLClassLoader) {
                for (URL url : ((URLClassLoader) current).getURLs()) urls.add(url);
            }
        }
        if (urls.isEmpty()) {
            for (String element : System.getProperty("java.class.path")
                .split(File.pathSeparator)) {
                urls.add(
                    new File(element).toURI()
                        .toURL());
            }
        }
        LaunchClassLoader original = Launch.classLoader;
        ClassLoader context = Thread.currentThread()
            .getContextClassLoader();
        TemporaryFolder home = TemporaryFolder.builder()
            .parentFolder(
                Files.createDirectories(new File("build/tmp").toPath())
                    .toFile())
            .assureDeletion()
            .build();
        home.create();
        try (LaunchClassLoader loader = new LaunchClassLoader(urls.toArray(new URL[0]))) {
            loader.addClassLoaderExclusion("org.junit.");
            loader.addClassLoaderExclusion("org.hamcrest.");
            Launch.classLoader = loader;
            Thread.currentThread()
                .setContextClassLoader(loader);
            Class<?> fml = Class.forName("cpw.mods.fml.common.Loader", true, loader);
            ArrayList<String> containers = new ArrayList<>();
            containers.add(StopBeforeDiscovery.class.getName());
            Object[] data = { "7", "99", "40", "1614", "1.7.10", "test", home.getRoot(), containers };
            // Reflection invokes public entry points on classes in the isolated loader; no fields are bypassed.
            fml.getMethod("injectData", Object[].class)
                .invoke(null, new Object[] { data });
            Class.forName("cpw.mods.fml.relauncher.HeadlessServerSide", true, loader)
                .getMethod("initialize", File.class)
                .invoke(null, home.getRoot());
            Class<?> tests = Class.forName(testClass, true, loader);
            tests.getMethod("registerTestFixtures")
                .invoke(null);
            tests.getMethod(method)
                .invoke(
                    tests.getConstructor()
                        .newInstance());
        } catch (InvocationTargetException failure) {
            Throwable cause = failure.getCause();
            if (cause instanceof Error) throw (Error) cause;
            if (cause instanceof Exception) throw (Exception) cause;
            throw new AssertionError(cause);
        } finally {
            Launch.classLoader = original;
            Thread.currentThread()
                .setContextClassLoader(context);
            home.delete();
        }
    }
}
