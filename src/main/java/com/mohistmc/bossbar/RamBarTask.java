package com.mohistmc.bossbar;

import com.mohistmc.MohistConfig;
import com.mohistmc.paper.adventure.PaperAdventure;
import java.lang.management.ManagementFactory;
import java.lang.management.MemoryUsage;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.minimessage.tag.resolver.Placeholder;
import net.minecraft.server.level.ServerBossEvent;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.BossEvent;

/**
 * Boss bar showing heap usage, ported from Purpur's {@code RamBarTask}.
 */
public class RamBarTask extends BossBarTask {

    private static RamBarTask instance;
    private long allocated = 0L;
    private long used = 0L;
    private long xmx = 0L;
    private long xms = 0L;
    private float percent = 0F;

    private RamBarTask() {
        super("rambar");
    }

    public static RamBarTask instance() {
        if (instance == null) {
            instance = new RamBarTask();
        }
        return instance;
    }

    // Shares the TPS bar's overlay so the two bars always render with the same notches.
    @Override
    protected ServerBossEvent createBossBar() {
        return new ServerBossEvent(net.minecraft.network.chat.Component.empty(), getBossBarColor(), MohistConfig.tpsbarOverlay);
    }

    @Override
    protected void updateBossBar(ServerBossEvent bossbar, ServerPlayer player) {
        bossbar.setProgress(this.percent);
        bossbar.setColor(getBossBarColor());
        bossbar.setName(PaperAdventure.asVanilla(MINI_MESSAGE.deserialize(MohistConfig.rambarTitle,
                Placeholder.component("allocated", format(this.allocated)),
                Placeholder.component("used", format(this.used)),
                Placeholder.component("xmx", format(this.xmx)),
                Placeholder.component("xms", format(this.xms)),
                Placeholder.unparsed("percent", ((int) (this.percent * 100)) + "%")
        )));
    }

    @Override
    protected void sample() {
        MemoryUsage heap = ManagementFactory.getMemoryMXBean().getHeapMemoryUsage();
        this.allocated = heap.getCommitted();
        this.used = heap.getUsed();
        // getMax() is -1 when no -Xmx limit is defined; committed memory is the
        // closest meaningful ceiling then.
        this.xmx = heap.getMax() > 0 ? heap.getMax() : heap.getCommitted();
        this.xms = heap.getInit();
        this.percent = Math.max(Math.min((float) this.used / this.xmx, 1.0F), 0.0F);
    }

    @Override
    protected int tickInterval() {
        return MohistConfig.rambarTickInterval;
    }

    private BossEvent.BossBarColor getBossBarColor() {
        if (this.percent < 0.5F) {
            return MohistConfig.rambarColorGood;
        } else if (this.percent < 0.75F) {
            return MohistConfig.rambarColorMedium;
        } else {
            return MohistConfig.rambarColorLow;
        }
    }

    private Component format(long v) {
        String color;
        if (this.percent < 0.60F) {
            color = MohistConfig.rambarTextColorGood;
        } else if (this.percent < 0.85F) {
            color = MohistConfig.rambarTextColorMedium;
        } else {
            color = MohistConfig.rambarTextColorLow;
        }
        String value;
        if (v < 1024) {
            value = v + "B";
        } else {
            int z = (63 - Long.numberOfLeadingZeros(v)) / 10;
            value = String.format("%.1f%s", (double) v / (1L << (z * 10)), "BKMGTPE".charAt(z));
        }
        return MINI_MESSAGE.deserialize(color, Placeholder.unparsed("text", value));
    }
}
