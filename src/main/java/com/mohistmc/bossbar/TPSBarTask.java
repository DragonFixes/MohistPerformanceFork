package com.mohistmc.bossbar;

import com.mohistmc.MohistConfig;
import com.mohistmc.paper.adventure.PaperAdventure;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.minimessage.tag.resolver.Placeholder;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerBossEvent;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.BossEvent;

/**
 * Boss bar showing TPS, MSPT and the viewer's ping, ported from Purpur's
 * {@code TPSBarTask}.
 */
public class TPSBarTask extends BossBarTask {

    private static TPSBarTask instance;
    private double tps = 20.0D;
    private double mspt = 0.0D;

    private TPSBarTask() {
        super("tpsbar");
    }

    public static TPSBarTask instance() {
        if (instance == null) {
            instance = new TPSBarTask();
        }
        return instance;
    }

    @Override
    protected ServerBossEvent createBossBar() {
        return new ServerBossEvent(net.minecraft.network.chat.Component.empty(), getBossBarColor(), MohistConfig.tpsbarOverlay);
    }

    @Override
    protected void updateBossBar(ServerBossEvent bossbar, ServerPlayer player) {
        bossbar.setProgress(getBossBarProgress());
        bossbar.setColor(getBossBarColor());
        bossbar.setName(PaperAdventure.asVanilla(MINI_MESSAGE.deserialize(MohistConfig.tpsbarTitle,
                Placeholder.component("tps", getTPSColor()),
                Placeholder.component("mspt", getMSPTColor()),
                Placeholder.component("ping", getPingColor(player.latency))
        )));
    }

    @Override
    protected void sample() {
        MinecraftServer server = MinecraftServer.getServer();
        this.tps = Math.max(Math.min(server.recentTps[0], 20.0D), 0.0D);
        long total = 0L;
        for (long tickTime : server.tickTimes) {
            total += tickTime;
        }
        this.mspt = (double) total / server.tickTimes.length * 1.0E-6D;
    }

    @Override
    protected int tickInterval() {
        return MohistConfig.tpsbarTickInterval;
    }

    private float getBossBarProgress() {
        if (MohistConfig.tpsbarFillMode == FillMode.MSPT) {
            return Math.max(Math.min((float) mspt / 50.0F, 1.0F), 0.0F);
        } else {
            return Math.max(Math.min((float) tps / 20.0F, 1.0F), 0.0F);
        }
    }

    private BossEvent.BossBarColor getBossBarColor() {
        if (isGood(MohistConfig.tpsbarFillMode, 0)) {
            return MohistConfig.tpsbarColorGood;
        } else if (isMedium(MohistConfig.tpsbarFillMode, 0)) {
            return MohistConfig.tpsbarColorMedium;
        } else {
            return MohistConfig.tpsbarColorLow;
        }
    }

    private boolean isGood(FillMode mode, int ping) {
        return switch (mode) {
            case MSPT -> mspt < 40;
            case TPS -> tps >= 19;
            case PING -> ping < 100;
        };
    }

    private boolean isMedium(FillMode mode, int ping) {
        return switch (mode) {
            case MSPT -> mspt < 50;
            case TPS -> tps >= 15;
            case PING -> ping < 200;
        };
    }

    private Component colored(FillMode mode, int ping, String text) {
        String color;
        if (isGood(mode, ping)) {
            color = MohistConfig.tpsbarTextColorGood;
        } else if (isMedium(mode, ping)) {
            color = MohistConfig.tpsbarTextColorMedium;
        } else {
            color = MohistConfig.tpsbarTextColorLow;
        }
        return MINI_MESSAGE.deserialize(color, Placeholder.parsed("text", text));
    }

    private Component getTPSColor() {
        return colored(FillMode.TPS, 0, String.format("%.2f", tps));
    }

    private Component getMSPTColor() {
        return colored(FillMode.MSPT, 0, String.format("%.2f", mspt));
    }

    private Component getPingColor(int ping) {
        return colored(FillMode.PING, ping, String.valueOf(ping));
    }

    public enum FillMode {
        TPS, MSPT, PING
    }
}
