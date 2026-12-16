package org.bukkit;

import org.jetbrains.annotations.NotNull;

import java.util.Locale;

/**
 * Represents a fluid type.
 */
public enum Fluid implements Keyed {

    /**
     * Stationary water.
     */
    WATER,
    /**
     * Flowing water.
     */
    FLOWING_WATER,
    /**
     * Stationary lava.
     */
    LAVA,
    /**
     * Flowing lava.
     */
    FLOWING_LAVA;

    private final NamespacedKey key;

    private Fluid() {
        this.key = NamespacedKey.minecraft(this.name().toLowerCase(Locale.ROOT));
    }

    // Mohist - mod fluids carry their own registry key, since two mods may use the same path
    private Fluid(NamespacedKey key) {
        this.key = key;
    }

    @NotNull
    @Override
    public NamespacedKey getKey() {
        return key;
    }
}
