package com.mohistmc.optimizations.ae2;

import appeng.api.stacks.AEKey;
import appeng.api.stacks.AEKeyType;
import appeng.api.storage.MEStorage;

import java.util.Map;

/**
 * Added to AE2's {@code CompositeStorage} (the storage behind a storage bus) by
 * {@code com.mohistmc.optimizations.mixin.ae2.CompositeStorageMixin}.
 */
public interface CompositeStorageView {

    Map<AEKeyType, MEStorage> tenet$storages();

    void tenet$attachCache(InventoryCacheView cache);

    /**
     * Whether {@code what} was absent from the attached inventory at the storage bus's last scan, with no insert
     * or extract through AE2 since. True means a one-item simulated extract would have found nothing at that scan;
     * false means "present" or "unknown", so the caller must check the inventory itself.
     */
    boolean tenet$knownAbsent(AEKey what);
}
