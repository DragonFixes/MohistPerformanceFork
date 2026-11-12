package io.papermc.paper;

import org.jetbrains.annotations.NotNull;

/**
 * Information about the current server build.
 * <p>
 * Mirrors Paper's {@code io.papermc.paper.ServerBuildInfo} so code written
 * against Paper, such as the bundled spark profiler, can read it.
 */
public interface ServerBuildInfo {

    /**
     * Gets the {@code ServerBuildInfo}.
     *
     * @return the {@code ServerBuildInfo}
     */
    static @NotNull ServerBuildInfo buildInfo() {
        return ServerBuildInfoImpl.INSTANCE;
    }

    /**
     * Gets the brand name of the server, such as {@code Mohist}.
     *
     * @return the brand name
     */
    @NotNull String brandName();

    /**
     * Gets the Minecraft version id, such as {@code 1.20.1}.
     *
     * @return the Minecraft version id
     */
    @NotNull String minecraftVersionId();

    /**
     * Gets the Minecraft version name, such as {@code 1.20.1}.
     *
     * @return the Minecraft version name
     */
    @NotNull String minecraftVersionName();

    /**
     * Creates a string representation of the server build information.
     *
     * @param representation the type of representation
     * @return a string
     */
    @NotNull String asString(@NotNull StringRepresentation representation);

    /**
     * String representation types.
     */
    enum StringRepresentation {
        /**
         * A simple version string, in format {@code <minecraftVersionId>-<brand version>}.
         */
        VERSION_SIMPLE,
        /**
         * A full version string, including the brand name.
         */
        VERSION_FULL,
    }
}
