package com.mohistmc.feature;

/**
 * Holds the {@code custom.infinite_power} switch from {@code mohist.yml}.
 * <p>
 * Energy code in Forge and in mod mixins reads {@link #enabled} on every call, so the switch takes effect at once
 * on load, on {@code /mohist reload} and on {@code /mohist config infinite-power}. This class deliberately has no
 * dependencies: it is touched from energy code that can run before the server's config (and Bukkit) is initialised.
 * <p>
 * While enabled, every energy storage ForgeFastPaper knows about reports itself full and pays out whatever is
 * extracted from it without running down:
 * <ul>
 *     <li>Forge's {@code EnergyStorage}, which most Forge Energy mods build their buffers and items on, Refined
 *     Storage's controllers and wireless items included;</li>
 *     <li>AE2 grids, AE2 machines with an internal buffer, and AE2 powered items such as wireless terminals;</li>
 *     <li>Powah's energy storage, used by all of its generators, cells and machines.</li>
 * </ul>
 * A mod with its own energy implementation (Mekanism, Thermal) is not covered. Block buffers are kept topped up
 * rather than faked, so they stay full after the switch is turned off.
 */
public final class InfinitePower {

    public static volatile boolean enabled;

    private InfinitePower() {
    }
}
