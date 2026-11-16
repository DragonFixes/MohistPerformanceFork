package com.mohistmc.optimizations;

import java.util.Collection;
import java.util.Set;

/**
 * Snapshot cache for the shared knowledge of a TeamProjectE team
 * ({@code cn.leomc.teamprojecte.KnowledgeData$Sharing}).
 * <p>
 * The mod answers every {@code getKnowledge} call with {@code Set.copyOf} of the team's live knowledge set, which
 * re-hashes every learned {@code ItemInfo} (an NBT-aware hash) into a new immutable set. Transmutation Interfaces
 * ask for the knowledge list at least once per tick each, and every item pusher or AE2 bus that calls their
 * {@code getSlots} reaches it, so on a team with a large knowledge list the copy alone is several percent of the
 * server tick. The set only changes when a member learns, forgets or loads knowledge, so one immutable snapshot is
 * reused until then.
 * <p>
 * The mod is wired to this class at load time by {@code com.mohistmc.asm.TeamKnowledgeImplementer}: the class gains
 * a {@link Snapshot} field created in its constructor and {@code getKnowledge} returns {@link Snapshot#get}.
 * {@code addKnowledge} and {@code removeKnowledge}, which report whether they changed the set, invalidate through
 * {@link Snapshot#invalidateIf} with that result. Every other method that touches the knowledge set calls
 * {@link Snapshot#invalidate} on entry and before returning, so a mutation that throws part-way still drops the
 * snapshot.
 */
public final class TeamKnowledgeCache {

    private TeamKnowledgeCache() {
    }

    /** The current immutable copy of one team's knowledge set, or null when it has to be rebuilt. */
    public static final class Snapshot {
        private Set<?> set;
        /** Bumped by every invalidation, so a copy taken across a mutation is never stored. */
        private int version;

        /**
         * Returns the cached copy of {@code live}, building it when missing. The result is the same kind of
         * immutable set {@code Set.copyOf} returns, so callers see no difference except that it is shared.
         */
        public Set<?> get(Collection<?> live) {
            int seen;
            synchronized (this) {
                Set<?> cached = set;
                if (cached != null) {
                    return cached;
                }
                seen = version;
            }
            Set<?> copy = Set.copyOf(live);
            synchronized (this) {
                if (version == seen) {
                    set = copy;
                }
            }
            return copy;
        }

        public synchronized void invalidate() {
            version++;
            set = null;
        }

        /**
         * Invalidates only when {@code changed}: called with the result of {@code addKnowledge} or
         * {@code removeKnowledge}, which report whether the set actually changed. ProjectExpansion's Transmutation
         * Interface calls {@code addKnowledge} for every item inserted, almost always for an item already known.
         */
        public void invalidateIf(boolean changed) {
            if (changed) {
                invalidate();
            }
        }
    }
}
