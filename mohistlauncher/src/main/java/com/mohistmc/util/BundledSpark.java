package com.mohistmc.util;

import com.mohistmc.config.MohistConfigUtil;
import java.io.BufferedReader;
import java.io.File;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.Locale;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;

/**
 * Decides whether the spark profiler bundled in the server jar is loaded.
 * <p>
 * The jar is extracted to {@link #JAR_PATH} and picked up by FML's
 * {@code BundledModLocator}. The decision reaches that locator through the
 * {@link #PROPERTY} system property, since the launcher and FML share a JVM.
 */
public final class BundledSpark {

    /** Location of the extracted spark-forge jar, relative to the server directory. */
    public static final String JAR_PATH = "com/mohistmc/builtin/spark-forge.jar";
    /** Path of the jar inside the server jar. */
    public static final String JAR_RESOURCE = "data/spark-forge.jar";
    /** Read by {@code BundledModLocator}; {@code "false"} keeps the bundled spark unloaded. */
    public static final String PROPERTY = "mohist.spark.bundled";

    private BundledSpark() {
    }

    /**
     * @return true unless {@code spark.enabled} is off in mohist.yml or the spark
     * Bukkit plugin is installed, which would register a second sampler and a
     * second {@code /spark} command
     */
    public static boolean shouldLoad() {
        if (!MohistConfigUtil.SPARK_ENABLED()) {
            System.out.println("[Mohist] The bundled spark profiler is disabled in mohist-config/mohist.yml (spark.enabled).");
            return false;
        }
        File plugin = findSparkPlugin(new File("plugins"));
        if (plugin != null) {
            System.out.println("[Mohist] Found the spark plugin (" + plugin.getName() + "), so the bundled spark profiler will not be loaded.");
            return false;
        }
        return true;
    }

    private static File findSparkPlugin(File pluginsDir) {
        File[] jars = pluginsDir.listFiles((dir, name) -> name.toLowerCase(Locale.ROOT).endsWith(".jar"));
        if (jars == null) return null;
        for (File jar : jars) {
            if (isSparkPlugin(jar)) return jar;
        }
        return null;
    }

    private static boolean isSparkPlugin(File jar) {
        try (ZipFile zip = new ZipFile(jar)) {
            ZipEntry entry = zip.getEntry("plugin.yml");
            if (entry == null) entry = zip.getEntry("paper-plugin.yml");
            if (entry == null) return false;
            try (BufferedReader reader = new BufferedReader(new InputStreamReader(zip.getInputStream(entry), StandardCharsets.UTF_8))) {
                String line;
                while ((line = reader.readLine()) != null) {
                    if (line.startsWith("name:")) {
                        String name = line.substring("name:".length()).trim().replace("\"", "").replace("'", "");
                        return name.equalsIgnoreCase("spark");
                    }
                }
            }
        } catch (Exception ignored) {
            // Unreadable jars are not spark; the plugin loader reports them on its own.
        }
        return false;
    }
}
