package com.mohistmc.optimizations.mixin.advancedae;

import appeng.api.crafting.IPatternDetails;
import appeng.api.networking.crafting.ICraftingProvider;
import appeng.api.networking.energy.IEnergyService;
import appeng.api.stacks.KeyCounter;
import appeng.crafting.execution.CraftingCpuHelper;
import appeng.crafting.inv.ICraftingInventory;
import appeng.me.service.CraftingService;
import com.mohistmc.optimizations.mixin.ae2.CraftingProviderListAccessor;
import net.minecraft.world.level.Level;
import net.pedroksl.advanced_ae.common.logic.AdvCraftingCPULogic;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

import java.util.Collection;
import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.Map;

/**
 * Cuts the per-tick overhead of AdvancedAE's crafting CPUs ({@code AdvCraftingCPULogic#executeCrafting}).
 * <p>
 * Every tick, and again after each round that pushed something, a CPU walks every task of its job. For each task
 * it pulls the pattern's inputs out of its inventory, looks up the pattern's providers in the network's
 * pattern-to-provider map, tries each provider, and puts the inputs back if none took them. Two parts of that are
 * pure overhead:
 * <ul>
 *     <li>The map lookup hashes the pattern every time. Some patterns (PackagedAuto's, for one) rebuild their
 *     output stacks to hash and compare, so the lookup alone was about 4% of the server thread. Lookups are
 *     memoized per CPU for the current game tick, by pattern identity. The memo holds the network's own provider
 *     list object, so iterating it advances AE2's round-robin cursor exactly as before.</li>
 *     <li>When every provider of a pattern is busy, the inputs are extracted only to be reinjected. Busy state is
 *     checked first, on the provider list underneath the round-robin cursor so the check moves nothing, and such a
 *     task is skipped with no extraction and no provider loop. AE2's loop would have visited every provider once
 *     and left the cursor where it started, so the outcome is the same.</li>
 * </ul>
 * The skip only applies to the first input extraction of a task; re-extraction after a successful push is
 * untouched.
 */
@Mixin(value = AdvCraftingCPULogic.class, remap = false)
public abstract class AdvCraftingCPULogicMixin {

    @Unique
    private final Map<IPatternDetails, Iterable<ICraftingProvider>> tenet$providers = new IdentityHashMap<>();

    @Unique
    private long tenet$providersTick = Long.MIN_VALUE;

    @Unique
    private CraftingService tenet$providersService;

    /** The task whose providers were all busy, so its provider lookup is answered with an empty list. */
    @Unique
    private IPatternDetails tenet$skippedTask;

    @Redirect(method = "executeCrafting", at = @At(value = "INVOKE",
            target = "Lappeng/crafting/execution/CraftingCpuHelper;extractPatternInputs(Lappeng/api/crafting/IPatternDetails;Lappeng/crafting/inv/ICraftingInventory;Lnet/minecraft/world/level/Level;Lappeng/api/stacks/KeyCounter;Lappeng/api/stacks/KeyCounter;)[Lappeng/api/stacks/KeyCounter;",
            ordinal = 0))
    private KeyCounter[] tenet$extractIfAnyProviderFree(IPatternDetails details, ICraftingInventory inventory,
            Level inputLevel, KeyCounter expectedOutputs, KeyCounter expectedContainerItems,
            int maxPatterns, CraftingService craftingService, IEnergyService energyService, Level level) {
        tenet$skippedTask = null;
        if (tenet$allProvidersBusy(tenet$providersFor(craftingService, details, level))) {
            tenet$skippedTask = details;
            return null;
        }
        return CraftingCpuHelper.extractPatternInputs(details, inventory, inputLevel, expectedOutputs,
                expectedContainerItems);
    }

    @Redirect(method = "executeCrafting", at = @At(value = "INVOKE",
            target = "Lappeng/me/service/CraftingService;getProviders(Lappeng/api/crafting/IPatternDetails;)Ljava/lang/Iterable;"))
    private Iterable<ICraftingProvider> tenet$memoizedProviders(CraftingService service, IPatternDetails details,
            int maxPatterns, CraftingService craftingService, IEnergyService energyService, Level level) {
        if (details == tenet$skippedTask) {
            tenet$skippedTask = null;
            return Collections.emptyList();
        }
        return tenet$providersFor(service, details, level);
    }

    @Unique
    private Iterable<ICraftingProvider> tenet$providersFor(CraftingService service, IPatternDetails details, Level level) {
        if (level == null) {
            return service.getProviders(details);
        }
        long now = level.getGameTime();
        if (now != tenet$providersTick || service != tenet$providersService) {
            tenet$providers.clear();
            tenet$providersTick = now;
            tenet$providersService = service;
        }
        Iterable<ICraftingProvider> providers = tenet$providers.get(details);
        if (providers == null) {
            providers = service.getProviders(details);
            tenet$providers.put(details, providers);
        }
        return providers;
    }

    /**
     * True only when every provider is known to be busy. A provider list of a type whose contents cannot be read
     * without iterating it (and so moving its round-robin cursor) counts as "not all busy".
     */
    @Unique
    private static boolean tenet$allProvidersBusy(Iterable<ICraftingProvider> providers) {
        Iterable<ICraftingProvider> list;
        if (providers instanceof CraftingProviderListAccessor accessor) {
            list = accessor.tenet$providers();
        } else if (providers instanceof Collection<ICraftingProvider> collection) {
            list = collection;
        } else {
            return false;
        }
        for (ICraftingProvider provider : list) {
            if (!provider.isBusy()) {
                return false;
            }
        }
        return true;
    }
}
