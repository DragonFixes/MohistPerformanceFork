package com.mohistmc.asm;

import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

/**
 * Registers {@value #CONFIG}, the mixin config holding ForgeFastPaper's optimizations for third-party mods.
 * <p>
 * Mods declare their mixin configs in their jar manifest; ForgeFastPaper's own classes are not a mod jar Mixin scans, so
 * the config is added through Mixin's API while the launch is being set up, before any game class is transformed.
 * Mixin only selects configs added before its first transformation, which is why this cannot wait for a mod
 * event. Mixin lives in the same launcher layer as this class but is not a compile dependency of fmlloader, so it
 * is reached reflectively.
 * <p>
 * The config's plugin ({@code com.mohistmc.optimizations.TenetMixinPlugin}) decides per mixin whether its target
 * mod is installed at a tested version. Start the server with {@code -Dtenet.mixins=false} to skip the config
 * entirely.
 */
public final class TenetMixins {

    private static final Logger LOGGER = LogManager.getLogger("ForgeFastPaper");
    static final String CONFIG = "tenet.mixins.json";

    private static boolean registered;

    private TenetMixins() {
    }

    static synchronized void register() {
        if (registered) {
            return;
        }
        registered = true;
        if ("false".equalsIgnoreCase(System.getProperty("tenet.mixins"))) {
            LOGGER.info("ForgeFastPaper mod optimization mixins disabled by -Dtenet.mixins=false");
            return;
        }
        try {
            Class<?> mixins = Class.forName("org.spongepowered.asm.mixin.Mixins", true, TenetMixins.class.getClassLoader());
            mixins.getMethod("addConfiguration", String.class).invoke(null, CONFIG);
            LOGGER.info("Registered mixin config {}", CONFIG);
        } catch (ReflectiveOperationException | LinkageError e) {
            LOGGER.warn("Could not register mixin config {}; mod optimization mixins are disabled", CONFIG, e);
        }
    }
}
