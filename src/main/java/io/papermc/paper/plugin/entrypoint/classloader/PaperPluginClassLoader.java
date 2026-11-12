package io.papermc.paper.plugin.entrypoint.classloader;

import org.bukkit.plugin.java.JavaPlugin;

/**
 * Placeholder for Paper's class loader for paper-plugin.yml plugins, which
 * this server does not load.
 * <p>
 * The bundled spark profiler resolves this class and its
 * {@code loadedJavaPlugin} field by reflection when it starts and fails to
 * initialise if either is missing. No instance ever exists, so spark
 * attributes plugin classes through {@code PluginClassLoader} alone.
 */
public final class PaperPluginClassLoader {

    @SuppressWarnings("unused")
    private JavaPlugin loadedJavaPlugin;

    private PaperPluginClassLoader() {
    }
}
