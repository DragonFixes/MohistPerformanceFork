package com.mohistmc.optimizations;

import net.minecraftforge.fml.loading.LoadingModList;
import net.minecraftforge.fml.loading.moddiscovery.ModFileInfo;
import net.minecraftforge.forgespi.language.IModInfo;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;
import org.objectweb.asm.tree.ClassNode;
import org.spongepowered.asm.mixin.extensibility.IMixinConfigPlugin;
import org.spongepowered.asm.mixin.extensibility.IMixinInfo;

import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * Gates the mixins in {@code tenet.mixins.json}, ForgeFastPaper's optimizations for third-party mods.
 * <p>
 * Each mixin names the mods it patches and the versions whose source it was written against. A mixin is applied
 * only when every one of those mods is installed at one of those versions; otherwise it is skipped with a log line
 * and the mod runs unmodified. Several mixins replace or bypass a method body, so applying them to a version whose
 * code moved on could silently drop that version's changes, which is why an untested version is skipped rather
 * than attempted.
 * <p>
 * Individual mixins can be turned off with {@code -Dtenet.mixins.disabled=<SimpleName>,<SimpleName>}.
 */
public class TenetMixinPlugin implements IMixinConfigPlugin {

    private static final Logger LOGGER = LogManager.getLogger("ForgeFastPaper");

    /** AE2 releases whose storage and crafting classes match what the AE2 mixins were written against. */
    private static final Set<String> AE2 = Set.of("15.4.10", "15.4.11", "15.4.12");
    private static final Set<String> ADVANCED_AE = Set.of("1.3.6-1.20.1");
    private static final Set<String> POWAH = Set.of("5.0.11");

    /** Required mod id and accepted versions, per mixin (simple class name relative to the mixin package). */
    private static final Map<String, Map<String, Set<String>>> REQUIREMENTS = Map.ofEntries(
            Map.entry("ae2.CompositeStorageMixin", Map.of("ae2", AE2)),
            Map.entry("ae2.CompositeStorageInventoryCacheMixin", Map.of("ae2", AE2)),
            Map.entry("ae2.MEInventoryHandlerMixin", Map.of("ae2", AE2)),
            Map.entry("ae2.ItemHandlerFacadeMixin", Map.of("ae2", AE2)),
            Map.entry("ae2.CraftingProviderListAccessor", Map.of("ae2", AE2)),
            Map.entry("advancedae.AdvCraftingCPULogicMixin", Map.of("ae2", AE2, "advanced_ae", ADVANCED_AE)),
            // custom.infinite_power: these check com.mohistmc.feature.InfinitePower at run time
            Map.entry("power.AE2EnergyServiceMixin", Map.of("ae2", AE2)),
            Map.entry("power.AE2PoweredBlockEntityMixin", Map.of("ae2", AE2)),
            Map.entry("power.AE2PoweredItemMixin", Map.of("ae2", AE2)),
            Map.entry("power.PowahEnergyMixin", Map.of("powah", POWAH))
    );

    private String mixinPackage;
    private Set<String> disabled = Set.of();

    @Override
    public void onLoad(String mixinPackage) {
        this.mixinPackage = mixinPackage + ".";
        String property = System.getProperty("tenet.mixins.disabled", "");
        if (!property.isBlank()) {
            this.disabled = new HashSet<>(Arrays.asList(property.split("\\s*,\\s*")));
        }
    }

    @Override
    public String getRefMapperConfig() {
        return null;
    }

    @Override
    public boolean shouldApplyMixin(String targetClassName, String mixinClassName) {
        String name = mixinClassName.startsWith(mixinPackage) ? mixinClassName.substring(mixinPackage.length()) : mixinClassName;
        String simpleName = name.substring(name.lastIndexOf('.') + 1);
        if (disabled.contains(simpleName) || disabled.contains(name)) {
            LOGGER.info("ForgeFastPaper optimization {} disabled by -Dtenet.mixins.disabled", name);
            return false;
        }
        Map<String, Set<String>> requirements = REQUIREMENTS.get(name);
        if (requirements == null) {
            LOGGER.warn("ForgeFastPaper optimization {} has no declared mod requirements; skipping it", name);
            return false;
        }
        for (Map.Entry<String, Set<String>> requirement : requirements.entrySet()) {
            String version = modVersion(requirement.getKey());
            if (version == null) {
                LOGGER.debug("ForgeFastPaper optimization {} skipped: {} is not installed", name, requirement.getKey());
                return false;
            }
            if (!requirement.getValue().contains(version)) {
                LOGGER.warn("ForgeFastPaper optimization {} skipped: {} {} is not a tested version (tested: {})",
                        name, requirement.getKey(), version, requirement.getValue());
                return false;
            }
        }
        return true;
    }

    private static String modVersion(String modId) {
        LoadingModList mods = LoadingModList.get();
        ModFileInfo file = mods == null ? null : mods.getModFileById(modId);
        if (file == null) {
            return null;
        }
        for (IModInfo mod : file.getMods()) {
            if (mod.getModId().equals(modId)) {
                return mod.getVersion().toString().toLowerCase(Locale.ROOT);
            }
        }
        return null;
    }

    @Override
    public void acceptTargets(Set<String> myTargets, Set<String> otherTargets) {
    }

    @Override
    public List<String> getMixins() {
        return null;
    }

    @Override
    public void preApply(String targetClassName, ClassNode targetClass, String mixinClassName, IMixinInfo mixinInfo) {
    }

    @Override
    public void postApply(String targetClassName, ClassNode targetClass, String mixinClassName, IMixinInfo mixinInfo) {
        LOGGER.info("Applied ForgeFastPaper optimization {} to {}", mixinClassName.substring(mixinPackage.length()), targetClassName);
    }
}
