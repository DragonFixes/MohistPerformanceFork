package com.mohistmc.bossbar;

import java.util.HashMap;
import java.util.Iterator;
import java.util.Map;
import java.util.UUID;
import net.kyori.adventure.text.minimessage.MiniMessage;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerBossEvent;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import org.bukkit.NamespacedKey;
import org.bukkit.persistence.PersistentDataContainer;
import org.bukkit.persistence.PersistentDataType;

/**
 * A per-player boss bar that refreshes on an interval, ported from Purpur's
 * {@code BossBarTask}.
 *
 * <p>Every method runs on the server thread: bars are vanilla
 * {@link ServerBossEvent}s, which send packets directly and are not
 * thread-safe, so updates are driven from the Forge server tick rather than an
 * async scheduler. Whether a player has the bar enabled is kept in their
 * persistent data container, so it survives relogs and restarts.
 */
public abstract class BossBarTask {

    protected static final MiniMessage MINI_MESSAGE = MiniMessage.miniMessage();

    private static boolean tickerRegistered;

    private final Map<UUID, ServerBossEvent> bossbars = new HashMap<>();
    private final NamespacedKey key;
    private int tick;

    protected BossBarTask(String id) {
        this.key = new NamespacedKey("mohist", id);
    }

    protected abstract ServerBossEvent createBossBar();

    protected abstract void updateBossBar(ServerBossEvent bossbar, ServerPlayer player);

    /** Samples the values the bar shows; called once per interval before any bar updates. */
    protected abstract void sample();

    protected abstract int tickInterval();

    final void tick() {
        if (bossbars.isEmpty()) {
            return;
        }
        if (++tick < tickInterval()) {
            return;
        }
        tick = 0;
        sample();

        MinecraftServer server = MinecraftServer.getServer();
        Iterator<Map.Entry<UUID, ServerBossEvent>> iter = bossbars.entrySet().iterator();
        while (iter.hasNext()) {
            Map.Entry<UUID, ServerBossEvent> entry = iter.next();
            ServerBossEvent bossbar = entry.getValue();
            ServerPlayer player = server.getPlayerList().getPlayer(entry.getKey());
            if (player == null) {
                bossbar.removeAllPlayers();
                iter.remove();
                continue;
            }
            // Respawning and some dimension changes replace the ServerPlayer
            // instance, so the bar follows whichever entity holds the UUID now.
            if (!bossbar.getPlayers().contains(player)) {
                bossbar.removeAllPlayers();
                bossbar.addPlayer(player);
            }
            updateBossBar(bossbar, player);
        }
    }

    public boolean hasPlayer(UUID uuid) {
        return bossbars.containsKey(uuid);
    }

    public boolean removePlayer(ServerPlayer player) {
        ServerBossEvent bossbar = bossbars.remove(player.getUUID());
        if (bossbar != null) {
            bossbar.removeAllPlayers();
            return true;
        }
        return false;
    }

    public void addPlayer(ServerPlayer player) {
        removePlayer(player);
        sample();
        ServerBossEvent bossbar = createBossBar();
        bossbars.put(player.getUUID(), bossbar);
        updateBossBar(bossbar, player);
        bossbar.addPlayer(player);
    }

    /**
     * Shows or hides the bar for a player and remembers the choice.
     *
     * @return whether the bar is now shown
     */
    public boolean togglePlayer(ServerPlayer player) {
        boolean enabled = !removePlayer(player);
        if (enabled) {
            addPlayer(player);
        }
        PersistentDataContainer pdc = player.getBukkitEntity().getPersistentDataContainer();
        if (enabled) {
            pdc.set(key, PersistentDataType.BYTE, (byte) 1);
        } else {
            pdc.remove(key);
        }
        return enabled;
    }

    final boolean isEnabledFor(ServerPlayer player) {
        return player.getBukkitEntity().getPersistentDataContainer().has(key, PersistentDataType.BYTE);
    }

    public static void registerTicker() {
        if (tickerRegistered) {
            return;
        }
        tickerRegistered = true;
        MinecraftForge.EVENT_BUS.addListener(EventPriority.NORMAL, false, TickEvent.ServerTickEvent.class, event -> {
            if (event.phase == TickEvent.Phase.END) {
                TPSBarTask.instance().tick();
                RamBarTask.instance().tick();
            }
        });
    }

    /** Restores the bars a player had enabled when they last left. */
    public static void addToAll(ServerPlayer player) {
        if (RamBarTask.instance().isEnabledFor(player)) {
            RamBarTask.instance().addPlayer(player);
        }
        if (TPSBarTask.instance().isEnabledFor(player)) {
            TPSBarTask.instance().addPlayer(player);
        }
    }

    public static void removeFromAll(ServerPlayer player) {
        RamBarTask.instance().removePlayer(player);
        TPSBarTask.instance().removePlayer(player);
    }
}
