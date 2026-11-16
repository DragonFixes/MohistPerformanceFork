package com.mohistmc.optimizations.mixin.ae2;

import appeng.api.config.Actionable;
import appeng.api.stacks.AEItemKey;
import appeng.api.stacks.AEKey;
import com.mohistmc.optimizations.TransmutationInterfaceCache;
import it.unimi.dsi.fastutil.objects.Object2IntOpenHashMap;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.items.IItemHandler;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Two shortcuts in AE2's adapter from an item handler to ME storage ({@code ExternalStorageFacade$ItemHandlerFacade}),
 * both aimed at large handlers such as a ProjectExpansion Transmutation Interface, which exposes one slot per item
 * its owner has learned.
 * <ul>
 *     <li><b>First-slot hint for extraction.</b> AE2 extracts an item by walking every slot from the first until it
 *     has taken enough. Every item inserted into the network also triggers a one-item simulated extract per storage
 *     bus (to find storage that already holds it), so on a Transmutation Interface each insert walked up to
 *     thousands of slots. The storage bus scans every slot anyway on each of its ticks; that scan now records the
 *     first slot each item was seen in. An extract checks that slot first, and when it alone covers the whole
 *     amount it is taken from there. This is the same slot AE2's walk would reach first unless the inventory
 *     changed since the scan, in which case the item may come from a later slot holding the same item. A hint that
 *     does not cover the request falls back to AE2's walk.</li>
 *     <li><b>No extractability probe for Transmutation Interfaces.</b> With "extractable only" set, a storage bus
 *     scan calls {@code extractItem(slot, 1, simulate)} on every non-empty slot, and the Transmutation Interface
 *     answers by building a fresh ItemStack each time. For that handler the probe can never say no: a slot is
 *     non-empty exactly when the owner is online and {@code getMaxCount} is above zero, and a one-item simulated
 *     extract succeeds under the same two conditions. The slot's own (cached) stack is returned instead; AE2 only
 *     checks it for emptiness. Every other handler is probed as usual.</li>
 * </ul>
 */
@Mixin(targets = "appeng.me.storage.ExternalStorageFacade$ItemHandlerFacade", remap = false)
public abstract class ItemHandlerFacadeMixin {

    @Shadow
    @Final
    private IItemHandler handler;

    /** First slot each item was seen in during the last scan; rebuilt by every scan. */
    @Unique
    private final Object2IntOpenHashMap<AEItemKey> tenet$firstSlot = tenet$newSlotMap();

    /** The slot the scan read last, so the key it produces next can be filed under it. */
    @Unique
    private int tenet$scanSlot;

    @Shadow
    private static int extractFromHandler(IItemHandler handler, int slot, AEItemKey itemKey, int maxExtract,
            Actionable actionable) {
        throw new AssertionError();
    }

    @Unique
    private static Object2IntOpenHashMap<AEItemKey> tenet$newSlotMap() {
        Object2IntOpenHashMap<AEItemKey> map = new Object2IntOpenHashMap<>();
        map.defaultReturnValue(-1);
        return map;
    }

    @Inject(method = "getAvailableStacks", at = @At("HEAD"))
    private void tenet$startScan(appeng.api.stacks.KeyCounter out, CallbackInfo ci) {
        tenet$firstSlot.clear();
    }

    @Redirect(method = "getAvailableStacks", at = @At(value = "INVOKE",
            target = "Lnet/minecraftforge/items/IItemHandler;getStackInSlot(I)Lnet/minecraft/world/item/ItemStack;"))
    private ItemStack tenet$noteScanSlot(IItemHandler handler, int slot) {
        tenet$scanSlot = slot;
        return handler.getStackInSlot(slot);
    }

    @Redirect(method = "getAvailableStacks", at = @At(value = "INVOKE",
            target = "Lappeng/api/stacks/AEItemKey;of(Lnet/minecraft/world/item/ItemStack;)Lappeng/api/stacks/AEItemKey;"))
    private AEItemKey tenet$recordFirstSlot(ItemStack stack) {
        AEItemKey key = AEItemKey.of(stack);
        if (key != null) {
            tenet$firstSlot.putIfAbsent(key, tenet$scanSlot);
        }
        return key;
    }

    @Inject(method = "extractExternal", at = @At("HEAD"), cancellable = true)
    private void tenet$extractFromHintedSlot(AEKey what, int amount, Actionable mode, CallbackInfoReturnable<Integer> cir) {
        if (amount <= 0 || !(what instanceof AEItemKey key)) {
            return;
        }
        int slot = tenet$firstSlot.getInt(key);
        if (slot < 0 || slot >= handler.getSlots()) {
            return;
        }
        if (extractFromHandler(handler, slot, key, amount, Actionable.SIMULATE) < amount) {
            return;
        }
        if (mode == Actionable.SIMULATE) {
            cir.setReturnValue(amount);
            return;
        }
        int total = extractFromHandler(handler, slot, key, amount, mode);
        // The handler gave less than its simulation promised: take the rest the way AE2 would, from the first slot.
        for (int i = 0; total < amount && i < handler.getSlots(); i++) {
            if (i != slot) {
                total += extractFromHandler(handler, i, key, amount - total, mode);
            }
        }
        cir.setReturnValue(total);
    }

    @Redirect(method = "getAvailableStacks", at = @At(value = "INVOKE",
            target = "Lnet/minecraftforge/items/IItemHandler;extractItem(IIZ)Lnet/minecraft/world/item/ItemStack;",
            ordinal = 0))
    private ItemStack tenet$skipTransmutationProbe(IItemHandler handler, int slot, int amount, boolean simulate) {
        if (simulate && handler instanceof TransmutationInterfaceCache.Source) {
            return handler.getStackInSlot(slot);
        }
        return handler.extractItem(slot, amount, simulate);
    }
}
