package com.mohistmc.optimizations.mixin.ae2;

import com.mohistmc.optimizations.TransmutationInterfaceCache;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.items.IItemHandler;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

/**
 * Skips the "is it extractable?" probe AE2 storage buses make per slot when the attached inventory is a
 * ProjectExpansion Transmutation Interface.
 * <p>
 * With "extractable only" set, a storage bus scan calls {@code extractItem(slot, 1, simulate)} on every non-empty
 * slot. The Transmutation Interface answers by building a fresh ItemStack per slot per scan. For that handler the
 * probe can never say no: a slot is non-empty exactly when the owner is online and {@code getMaxCount} is above
 * zero, and a one-item simulated extract succeeds under the same two conditions. The slot's own (cached) stack is
 * returned instead; AE2 only checks it for emptiness. Every other handler is probed as usual.
 */
@Mixin(targets = "appeng.me.storage.ExternalStorageFacade$ItemHandlerFacade", remap = false)
public abstract class ItemHandlerFacadeMixin {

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
