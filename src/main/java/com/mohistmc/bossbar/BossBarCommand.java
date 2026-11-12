package com.mohistmc.bossbar;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.function.Supplier;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.minimessage.MiniMessage;
import net.kyori.adventure.text.minimessage.tag.resolver.Placeholder;
import net.minecraft.server.level.ServerPlayer;
import org.bukkit.Bukkit;
import org.bukkit.ChatColor;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.craftbukkit.v1_20_R1.entity.CraftPlayer;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Player;
import org.jetbrains.annotations.NotNull;

/**
 * {@code /tpsbar (<targets>)} and {@code /rambar (<targets>)}, ported from
 * Purpur. Toggles the bar for the sender, or for each player matched by a name
 * or selector, which needs the {@code .other} permission.
 */
public class BossBarCommand extends Command {

    private final BossBarTask task;
    private final Supplier<String> output;
    private final String otherPermission;

    public BossBarCommand(String name, String description, BossBarTask task, Supplier<String> output) {
        super(name);
        this.task = task;
        this.output = output;
        this.description = description;
        this.usageMessage = "/" + name + " (<targets>)";
        this.setPermission("bukkit.command." + name);
        this.otherPermission = "bukkit.command." + name + ".other";
    }

    @Override
    public boolean execute(@NotNull CommandSender sender, @NotNull String currentAlias, String[] args) {
        if (!testPermission(sender)) {
            return true;
        }

        Set<Player> targets = new LinkedHashSet<>();
        if (args.length == 0) {
            if (!(sender instanceof Player player)) {
                sender.sendMessage(ChatColor.RED + "Usage: " + usageMessage.replace("<command>", currentAlias));
                return true;
            }
            targets.add(player);
        } else {
            if (!sender.hasPermission(otherPermission)) {
                sender.sendMessage(ChatColor.RED + "You do not have permission to toggle the " + getName() + " for other players.");
                return true;
            }
            for (String arg : args) {
                try {
                    for (Entity entity : Bukkit.selectEntities(sender, arg)) {
                        if (entity instanceof Player player) {
                            targets.add(player);
                        }
                    }
                } catch (IllegalArgumentException e) {
                    sender.sendMessage(ChatColor.RED + "Invalid player or selector: " + arg);
                    return true;
                }
            }
            if (targets.isEmpty()) {
                sender.sendMessage(ChatColor.RED + "No player was found");
                return true;
            }
        }

        for (Player target : targets) {
            ServerPlayer handle = ((CraftPlayer) target).getHandle();
            boolean enabled = task.togglePlayer(handle);
            sendResult(sender, target.getName(), enabled);
        }
        return true;
    }

    private void sendResult(CommandSender sender, String target, boolean enabled) {
        NamedTextColor color = enabled ? NamedTextColor.GREEN : NamedTextColor.RED;
        // Players render the client's own translated "ON"/"OFF"; the console
        // has no client language, so it gets plain text.
        Component onoff = sender instanceof Player
                ? Component.translatable(enabled ? "options.on" : "options.off").color(color)
                : Component.text(enabled ? "on" : "off").color(color);
        Component message = MiniMessage.miniMessage().deserialize(output.get(),
                Placeholder.component("onoff", onoff),
                Placeholder.unparsed("target", target));
        if (sender instanceof CraftPlayer player) {
            player.getHandle().sendSystemMessage(com.mohistmc.paper.adventure.PaperAdventure.asVanilla(message));
        } else {
            sender.sendMessage(message);
        }
    }

    @Override
    public @NotNull List<String> tabComplete(@NotNull CommandSender sender, @NotNull String alias, String[] args) {
        List<String> list = new ArrayList<>();
        if (args.length >= 1 && sender.hasPermission(otherPermission)) {
            String prefix = args[args.length - 1].toLowerCase();
            for (Player player : Bukkit.getOnlinePlayers()) {
                if (player.getName().toLowerCase().startsWith(prefix)) {
                    list.add(player.getName());
                }
            }
        }
        return list;
    }
}
