package com.mohistmc.optimizations.mixin.ae2;

import appeng.api.networking.crafting.ICraftingProvider;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

import java.util.List;

/**
 * The providers behind AE2's {@code NetworkCraftingProviders$CraftingProviderList}. Iterating the list itself
 * advances its shared round-robin cursor; reading this underlying list does not.
 */
@Mixin(targets = "appeng.me.service.helpers.NetworkCraftingProviders$CraftingProviderList", remap = false)
public interface CraftingProviderListAccessor {

    @Accessor("providers")
    List<ICraftingProvider> tenet$providers();
}
