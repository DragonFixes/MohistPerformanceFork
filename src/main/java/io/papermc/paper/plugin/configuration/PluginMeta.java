package io.papermc.paper.plugin.configuration;

import java.util.List;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

/**
 * The metadata of a plugin, as declared in its plugin.yml.
 * <p>
 * Mirrors the read-only core of Paper's {@code PluginMeta};
 * {@link org.bukkit.plugin.PluginDescriptionFile} implements it.
 */
public interface PluginMeta {

    /**
     * @return the name of the plugin
     */
    @NotNull String getName();

    /**
     * @return the name and version of the plugin
     */
    @NotNull String getDisplayName();

    /**
     * @return the fully qualified name of the plugin's main class
     */
    @NotNull String getMainClass();

    /**
     * @return the version of the plugin
     */
    @NotNull String getVersion();

    /**
     * @return the authors of the plugin
     */
    @NotNull List<String> getAuthors();

    /**
     * @return the contributors of the plugin
     */
    @NotNull List<String> getContributors();

    /**
     * @return the description of the plugin, or null if none is set
     */
    @Nullable String getDescription();

    /**
     * @return the website of the plugin, or null if none is set
     */
    @Nullable String getWebsite();
}
