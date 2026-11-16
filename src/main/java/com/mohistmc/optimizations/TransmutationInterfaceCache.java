package com.mohistmc.optimizations;

import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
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
 * the block entity implements {@link Holder}, and the item handler implements {@link Source}, routes
 * {@code getStackInSlot} through {@link #getStackInSlot}, and calls {@link #onTransfer} before every insert or
 * extract. The cache is keyed on the level's game time, which is constant for a whole level tick (including the
 * end-of-tick pass where AE2 runs), so it never outlives the tick it was filled in, whether or not the block
 * entity itself ticks. Extraction is untouched and always checks the live EMC balance.
 */
public final class TransmutationInterfaceCache {

    private TransmutationInterfaceCache() {
    }

    /** Stacks cached for one game tick. */
    public static final class Slots {
        final long gameTime;
        final ItemStack[] stacks;

        Slots(long gameTime, int size) {
            this.gameTime = gameTime;
            this.stacks = new ItemStack[size];
        }
    }

    /** Implemented by the block entity; holds the cache, or null when nothing is cached. */
    public interface Holder {
        Slots tenet$getSlots();

        void tenet$setSlots(Slots slots);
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
        if (slot < 0 || !(blockEntity instanceof Holder holder) || !(blockEntity instanceof BlockEntity be)) {
            return source.tenet$uncachedStackInSlot(slot);
        }
        Level level = be.getLevel();
        int size = handler.getSlots();
        if (level == null || slot >= size) {
            return source.tenet$uncachedStackInSlot(slot);
        }
        long gameTime = level.getGameTime();
        Slots slots = holder.tenet$getSlots();
        if (slots == null || slots.gameTime != gameTime || slots.stacks.length != size) {
            slots = new Slots(gameTime, size);
            holder.tenet$setSlots(slots);
        }
        ItemStack stack = slots.stacks[slot];
        if (stack == null) {
            stack = source.tenet$uncachedStackInSlot(slot);
            slots.stacks[slot] = stack;
        }
        return stack;
    }

    /** Called at the start of every insert or extract; a real one may change the owner's EMC and so every slot. */
    public static void onTransfer(Object blockEntity, boolean simulate) {
        if (!simulate && blockEntity instanceof Holder holder) {
            holder.tenet$setSlots(null);
        }
    }
}
