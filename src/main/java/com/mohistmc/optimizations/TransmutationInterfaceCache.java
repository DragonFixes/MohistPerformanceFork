package com.mohistmc.optimizations;

import net.minecraft.world.item.ItemStack;
import net.minecraftforge.items.IItemHandler;

/**
 * Per-tick cache for the item handler of ProjectExpansion's Transmutation Interface
 * ({@code cool.furry.mc.forge.projectexpansion.block.entity.BlockEntityTransmutationInterface}).
 * <p>
 * The interface exposes one slot per item its owner has learned, and every {@code getStackInSlot} call
 * recomputes the slot from scratch: an EMC lookup (which builds an ItemStack and gathers its capabilities),
 * a knowledge-provider lookup, a config read and a BigInteger division. AE2 storage buses, ME interfaces and
 * open terminals scan every slot several times per tick, so on a player with a large knowledge list this
 * dominates the server tick. This class serves repeat reads within one tick from a cache.
 * <p>
 * The mod is wired to this class at load time by {@code com.mohistmc.asm.TransmutationInterfaceImplementer}:
 * the block entity implements {@link Holder} and clears the cache at the start of its own tick, and the item
 * handler implements {@link Source}, routes {@code getStackInSlot} through {@link #getStackInSlot}, and calls
 * {@link #onTransfer} before every insert or extract so a change to the owner's EMC is visible immediately.
 * Extraction itself is untouched and always checks the live EMC balance.
 */
public final class TransmutationInterfaceCache {

    private TransmutationInterfaceCache() {
    }

    /** Implemented by the block entity; stores this tick's cached stacks, or null when nothing is cached. */
    public interface Holder {
        ItemStack[] tenet$getSlotCache();

        void tenet$setSlotCache(ItemStack[] cache);
    }

    /** Implemented by the item handler; the mod's own, uncached {@code getStackInSlot}. */
    public interface Source {
        ItemStack tenet$uncachedStackInSlot(int slot);
    }

    /**
     * Returns the stack for {@code slot}, computing it at most once per tick. {@code IItemHandler#getStackInSlot}
     * results must not be modified by callers, so one instance is shared by every read in the tick.
     */
    public static ItemStack getStackInSlot(Object blockEntity, IItemHandler handler, int slot) {
        Source source = (Source) handler;
        if (!(blockEntity instanceof Holder holder) || slot < 0) {
            return source.tenet$uncachedStackInSlot(slot);
        }
        int slots = handler.getSlots();
        if (slot >= slots) {
            return source.tenet$uncachedStackInSlot(slot);
        }
        ItemStack[] cache = holder.tenet$getSlotCache();
        if (cache == null || cache.length != slots) {
            cache = new ItemStack[slots];
            holder.tenet$setSlotCache(cache);
        }
        ItemStack stack = cache[slot];
        if (stack == null) {
            stack = source.tenet$uncachedStackInSlot(slot);
            cache[slot] = stack;
        }
        return stack;
    }

    /** Called at the start of every insert or extract; a real one may change the owner's EMC and so every slot. */
    public static void onTransfer(Object blockEntity, boolean simulate) {
        if (!simulate && blockEntity instanceof Holder holder) {
            holder.tenet$setSlotCache(null);
        }
    }
}
