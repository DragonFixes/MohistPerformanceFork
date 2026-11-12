package io.papermc.paper.datapack;

import java.util.Collection;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

/**
 * Lists the server's datapacks. Mirrors the read-only part of Paper's {@code DatapackManager}.
 */
public interface DatapackManager {

    /**
     * Rescans the datapack folders so newly added packs are listed.
     */
    void refreshPacks();

    /**
     * @param name the id of the datapack
     * @return the datapack, or null if no datapack has that id
     */
    @Nullable Datapack getPack(@NotNull String name);

    /**
     * @return every available datapack
     */
    @NotNull Collection<Datapack> getPacks();

    /**
     * @return every enabled datapack
     */
    @NotNull Collection<Datapack> getEnabledPacks();
}
