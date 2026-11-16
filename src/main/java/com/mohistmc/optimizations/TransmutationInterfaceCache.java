package com.mohistmc.optimizations;

import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraftforge.items.IItemHandler;

import java.math.BigInteger;
import java.util.Arrays;

/**
 * Slot cache for the item handler of ProjectExpansion's Transmutation Interface
 * ({@code cool.furry.mc.forge.projectexpansion.block.entity.BlockEntityTransmutationInterface}).
 * <p>
 * The interface exposes one slot per item its owner has learned, and every {@code getStackInSlot} call
 * recomputes the slot from scratch: an EMC lookup through ProjectE (which builds an ItemStack and runs every NBT
 * processor over it), a knowledge-provider lookup, a config read, a BigInteger division and a new ItemStack. AE2
 * storage buses, ME interfaces, terminals and item pushers scan every slot, often many times per tick with real
 * transfers in between, so on a player with a large knowledge list this dominates the server tick.
 * <p>
 * Two caches cut that down:
 * <ul>
 *     <li>{@link EmcValues}: each learned item's EMC value, held for {@link #EMC_TTL_TICKS} ticks. It is reached
 *     from the mod's own {@code getMaxCount}, so displayed counts and simulated extracts use it. A real extract
 *     drops the entry for its slot first, so the EMC actually charged and the amount it is capped to are always
 *     computed from a live value.</li>
 *     <li>{@link Slots}: the stack last returned for each slot. A stack is served as-is for the rest of the tick
 *     until a real insert or extract changes the owner's EMC. After that, or on a later tick, it is revalidated
 *     with the mod's {@code getMaxCount} and reused when the slot still holds the same learned item at the same
 *     count. {@code getMaxCount} is 0 whenever the owner is offline or cannot afford the item, which are exactly
 *     the cases where the mod returns an empty stack.</li>
 * </ul>
 * The mod is wired to this class at load time by {@code com.mohistmc.asm.TransmutationInterfaceImplementer}: the
 * block entity implements {@link Holder} and, when its {@code getMaxCount} has the expected shape,
 * {@link EmcHolder}; the item handler implements {@link Source}, routes {@code getStackInSlot} through
 * {@link #getStackInSlot}, and calls {@link #onTransfer} before every insert or extract. Without {@link EmcHolder}
 * a cached stack cannot be revalidated, so it is served only within the tick and transfer it was computed in.
 */
public final class TransmutationInterfaceCache {

    /**
     * How long an item's EMC value is reused. Values only change when ProjectE remaps EMC (a reload), and a stale
     * value only affects displayed counts and simulated extracts, never what a real extract charges.
     */
    static final int EMC_TTL_TICKS = 100;

    private TransmutationInterfaceCache() {
    }

    /** The stacks last returned for each slot, and when each was last confirmed current. */
    public static final class Slots {
        final ItemStack[] stacks;
        /** The learned item each stack was built from, compared by identity on revalidation. */
        final Object[] infos;
        final long[] checkedTick;
        final int[] checkedTransfer;
        /** Bumped by every real insert or extract, which changes the owner's EMC and so every slot's count. */
        int transfers;

        Slots(int size) {
            this.stacks = new ItemStack[size];
            this.infos = new Object[size];
            this.checkedTick = new long[size];
            this.checkedTransfer = new int[size];
        }
    }

    /** EMC values by knowledge index, each tagged with the learned item it belongs to and when it was looked up. */
    public static final class EmcValues {
        Object[] infos;
        long[] values;
        long[] ticks;

        EmcValues(int size) {
            this.infos = new Object[size];
            this.values = new long[size];
            this.ticks = new long[size];
        }

        void ensureCapacity(int size) {
            if (size <= infos.length) {
                return;
            }
            int grown = Math.max(size, infos.length * 2);
            infos = Arrays.copyOf(infos, grown);
            values = Arrays.copyOf(values, grown);
            ticks = Arrays.copyOf(ticks, grown);
        }
    }

    /** Implemented by the block entity; holds the slot cache, or null when nothing is cached. */
    public interface Holder {
        Slots tenet$getSlots();

        void tenet$setSlots(Slots slots);
    }

    /** Implemented by the block entity when its {@code getMaxCount} reads EMC values through {@link #itemEmc}. */
    public interface EmcHolder {
        EmcValues tenet$getEmcValues();

        void tenet$setEmcValues(EmcValues values);

        /** ProjectE's live {@code IEMCProxy#getValue(ItemInfo)}. */
        long tenet$emcValue(Object proxy, Object info);

        /** The mod's own {@code getMaxCount} for a knowledge index (handler slot minus one). */
        int tenet$maxCount(int index);
    }

    /** Implemented by the item handler; the mod's own, uncached {@code getStackInSlot}. */
    public interface Source {
        ItemStack tenet$uncachedStackInSlot(int slot);
    }

    /**
     * Returns the stack for {@code slot}, reusing the previous one while it is still current.
     * {@code IItemHandler#getStackInSlot} results must not be modified by callers, so one instance is shared by
     * every read until the slot's item or count changes.
     */
    public static ItemStack getStackInSlot(Object blockEntity, IItemHandler handler, int slot) {
        Source source = (Source) handler;
        // Slot 0 is the insert-only slot and always empty; it is cheap and not worth caching.
        if (slot <= 0 || !(blockEntity instanceof Holder holder) || !(blockEntity instanceof BlockEntity be)) {
            return source.tenet$uncachedStackInSlot(slot);
        }
        Level level = be.getLevel();
        int size = handler.getSlots();
        if (level == null || slot >= size) {
            return source.tenet$uncachedStackInSlot(slot);
        }
        long now = level.getGameTime();
        Slots slots = holder.tenet$getSlots();
        if (slots == null || slots.stacks.length != size) {
            slots = new Slots(size);
            holder.tenet$setSlots(slots);
        }

        ItemStack stack = slots.stacks[slot];
        if (stack != null) {
            if (slots.checkedTick[slot] == now && slots.checkedTransfer[slot] == slots.transfers) {
                return stack;
            }
            if (blockEntity instanceof EmcHolder emc) {
                int count = emc.tenet$maxCount(slot - 1);
                if (count <= 0) {
                    stack = ItemStack.EMPTY;
                    slots.stacks[slot] = stack;
                    slots.infos[slot] = null;
                    markChecked(slots, slot, now);
                    return stack;
                }
                Object info = slots.infos[slot];
                if (info != null && !stack.isEmpty() && stack.getCount() == count
                        && info == currentInfo(emc, slot - 1)) {
                    markChecked(slots, slot, now);
                    return stack;
                }
            }
        }

        stack = source.tenet$uncachedStackInSlot(slot);
        slots.stacks[slot] = stack;
        // A non-empty result went through getMaxCount, which recorded the learned item it used for this index.
        slots.infos[slot] = !stack.isEmpty() && blockEntity instanceof EmcHolder emc
                ? currentInfo(emc, slot - 1) : null;
        markChecked(slots, slot, now);
        return stack;
    }

    private static void markChecked(Slots slots, int slot, long now) {
        slots.checkedTick[slot] = now;
        slots.checkedTransfer[slot] = slots.transfers;
    }

    private static Object currentInfo(EmcHolder emc, int index) {
        EmcValues values = emc.tenet$getEmcValues();
        return values != null && index >= 0 && index < values.infos.length ? values.infos[index] : null;
    }

    /**
     * Replaces {@code IEMCProxy.INSTANCE.getValue(fetchKnowledge()[index])} inside the mod's {@code getMaxCount}.
     * The value is reused while the same learned item sits at {@code index} and the entry is younger than
     * {@link #EMC_TTL_TICKS}.
     */
    public static long itemEmc(Object proxy, Object info, Object blockEntity, int index) {
        EmcHolder emc = (EmcHolder) blockEntity;
        Level level = blockEntity instanceof BlockEntity be ? be.getLevel() : null;
        if (level == null || index < 0 || info == null) {
            return emc.tenet$emcValue(proxy, info);
        }
        long now = level.getGameTime();
        EmcValues values = emc.tenet$getEmcValues();
        if (values == null) {
            values = new EmcValues(index + 1);
            emc.tenet$setEmcValues(values);
        } else {
            values.ensureCapacity(index + 1);
        }
        long tick = values.ticks[index];
        if (values.infos[index] == info && tick <= now && now - tick < EMC_TTL_TICKS) {
            return values.values[index];
        }
        long value = emc.tenet$emcValue(proxy, info);
        values.infos[index] = info;
        values.values[index] = value;
        values.ticks[index] = now;
        return value;
    }

    /** Larger than any int, so {@code min(cap).intValue()} on it yields the cap. */
    private static final BigInteger SATURATED_QUOTIENT = BigInteger.ONE.shiftLeft(32);

    /**
     * Replaces {@code emc.divide(itemEmc)} inside the mod's {@code getMaxCount}, whose result is only ever passed
     * to {@code min(BigInteger.valueOf(cap)).intValue()} with an int {@code cap}. The quotient is exact whenever it
     * could be at or below any int; above that it may be returned as {@link #SATURATED_QUOTIENT} instead. Late-game
     * ProjectE balances are far beyond a long, where a full {@code BigInteger} division per slot read is a
     * measurable share of the tick while the answer is always the cap.
     */
    public static BigInteger countQuotient(BigInteger emc, BigInteger itemEmc) {
        if (emc.signum() > 0 && itemEmc.signum() > 0) {
            int emcBits = emc.bitLength();
            int itemBits = itemEmc.bitLength();
            if (emcBits < 64 && itemBits < 64) {
                return BigInteger.valueOf(emc.longValue() / itemEmc.longValue());
            }
            // emc >= 2^(emcBits-1) and itemEmc < 2^itemBits, so the quotient exceeds 2^(emcBits-itemBits-1) >= 2^32.
            if (emcBits - itemBits > 32) {
                return SATURATED_QUOTIENT;
            }
        }
        return emc.divide(itemEmc);
    }

    /**
     * Called at the start of every insert or extract. A real insert into slot 0 or extract from a learned slot
     * changes the owner's EMC and so every slot's count; a real extract also gets a live EMC value for the item it
     * charges for. Other calls are rejected by the mod without touching EMC, and item pushers make many of them
     * (one per slot), so they leave the cache alone.
     */
    public static void onTransfer(Object blockEntity, int slot, boolean simulate, boolean extract) {
        if (simulate || (extract ? slot <= 0 : slot != 0)) {
            return;
        }
        if (blockEntity instanceof Holder holder) {
            Slots slots = holder.tenet$getSlots();
            if (slots != null) {
                slots.transfers++;
            }
        }
        if (slot > 0 && blockEntity instanceof EmcHolder emc) {
            EmcValues values = emc.tenet$getEmcValues();
            if (values != null && slot - 1 < values.infos.length) {
                values.infos[slot - 1] = null;
            }
        }
    }
}
