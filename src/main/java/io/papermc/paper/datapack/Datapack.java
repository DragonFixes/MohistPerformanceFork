package io.papermc.paper.datapack;

import net.kyori.adventure.text.Component;
import org.jetbrains.annotations.NotNull;

/**
 * A datapack known to the server. Mirrors the read-only part of Paper's {@code Datapack}.
 */
public interface Datapack {

    /**
     * @return the id of the datapack, such as {@code "vanilla"} or {@code "file/example.zip"}
     */
    @NotNull String getName();

    /**
     * @return the title of the datapack
     */
    @NotNull Component getTitle();

    /**
     * @return the description from the datapack's pack.mcmeta
     */
    @NotNull Component getDescription();

    /**
     * @return whether the datapack is always enabled
     */
    boolean isRequired();

    /**
     * @return whether the datapack is currently enabled
     */
    boolean isEnabled();

    /**
     * @return where the datapack comes from
     */
    @NotNull DatapackSource getSource();
}
