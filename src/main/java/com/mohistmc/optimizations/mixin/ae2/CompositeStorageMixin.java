package com.mohistmc.optimizations.mixin.ae2;

import appeng.api.networking.ticking.TickRateModulation;
import appeng.api.stacks.AEKey;
import appeng.api.stacks.AEKeyType;
import appeng.api.storage.MEStorage;
import appeng.me.storage.CompositeStorage;
import com.mohistmc.optimizations.ae2.CompositeStorageView;
import com.mohistmc.optimizations.ae2.InventoryCacheView;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.util.Map;

/**
 * Exposes whether a storage bus's inventory cache can vouch that an item is absent, for
 * {@link MEInventoryHandlerMixin}.
 * <p>
 * The cache is the storage bus's scan of the attached inventory, rebuilt on every storage bus tick; it is what AE2
 * shows in terminals for that inventory. It vouches for absence only once a tick has built it, and only until
 * the next insert or extract AE2 makes through this storage (AE2 then sets {@code forceCacheRebuild}) or the bus
 * is pointed at a different inventory.
 */
@Mixin(value = CompositeStorage.class, remap = false)
public abstract class CompositeStorageMixin implements CompositeStorageView {

    @Shadow
    private Map<AEKeyType, MEStorage> storages;

    @Shadow
    private boolean forceCacheRebuild;

    @Unique
    private InventoryCacheView tenet$cache;

    @Unique
    private boolean tenet$cacheBuilt;

    @Override
    public Map<AEKeyType, MEStorage> tenet$storages() {
        return storages;
    }

    @Override
    public void tenet$attachCache(InventoryCacheView cache) {
        this.tenet$cache = cache;
    }

    @Override
    public boolean tenet$knownAbsent(AEKey what) {
        InventoryCacheView cache = tenet$cache;
        return tenet$cacheBuilt && !forceCacheRebuild && cache != null && !cache.tenet$contains(what);
    }

    @Inject(method = "onTick", at = @At("RETURN"))
    private void tenet$markCacheBuilt(CallbackInfoReturnable<TickRateModulation> cir) {
        tenet$cacheBuilt = true;
    }

    @Inject(method = "setStorages", at = @At("HEAD"))
    private void tenet$invalidateCache(Map<AEKeyType, MEStorage> newStorages, CallbackInfo ci) {
        tenet$cacheBuilt = false;
    }
}
