package com.mohistmc.optimizations.ae2;

import appeng.api.stacks.AEKey;

/**
 * Added to AE2's {@code CompositeStorage$InventoryCache} by
 * {@code com.mohistmc.optimizations.mixin.ae2.CompositeStorageInventoryCacheMixin}, so the enclosing storage can
 * query the cache, whose type is private.
 */
public interface InventoryCacheView {

    /** Whether the last scan saw a non-zero amount of {@code what}. */
    boolean tenet$contains(AEKey what);
}
