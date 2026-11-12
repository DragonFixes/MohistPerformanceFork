package net.minecraftforge.fml.loading.moddiscovery;

import com.mojang.logging.LogUtils;
import net.minecraftforge.fml.loading.FMLPaths;
import net.minecraftforge.fml.loading.LogMarkers;
import org.slf4j.Logger;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Map;
import java.util.stream.Stream;

/**
 * Loads the mods that ship inside the server jar, currently the spark profiler.
 * <p>
 * The launcher extracts the jar to {@code libraries/com/mohistmc/builtin/} and
 * sets {@code mohist.spark.bundled} to {@code false} when {@code spark.enabled}
 * is off in mohist.yml or the spark Bukkit plugin is installed. Without the
 * property (a server started from the args files) the extracted jar is loaded.
 * <p>
 * A spark jar in the mods folder shares the {@code spark} mod id, so
 * {@code UniqueModListBuilder} keeps whichever of the two is newer.
 */
public class BundledModLocator extends AbstractJarFileModLocator
{
    private static final Logger LOGGER = LogUtils.getLogger();
    private static final String SPARK_PROPERTY = "mohist.spark.bundled";
    private static final String SPARK_JAR = "com/mohistmc/builtin/spark-forge.jar";

    @Override
    public Stream<Path> scanCandidates() {
        if ("false".equalsIgnoreCase(System.getProperty(SPARK_PROPERTY))) {
            return Stream.empty();
        }
        Path spark = FMLPaths.GAMEDIR.get().resolve("libraries").resolve(SPARK_JAR);
        if (!Files.isRegularFile(spark)) {
            return Stream.empty();
        }
        LOGGER.debug(LogMarkers.SCAN, "Loading bundled spark profiler from {}", spark);
        return Stream.of(spark);
    }

    @Override
    public String name() {
        return "bundled mods";
    }

    @Override
    public String toString() {
        return "{bundled mods locator}";
    }

    @Override
    public void initArguments(final Map<String, ?> arguments) {
    }
}
