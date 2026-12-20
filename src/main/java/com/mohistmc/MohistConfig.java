package com.mohistmc;

import com.google.common.base.Throwables;
import com.mohistmc.api.ServerAPI;
import com.mohistmc.api.color.ColorsAPI;
import com.mohistmc.bossbar.BossBarCommand;
import com.mohistmc.bossbar.RamBarTask;
import com.mohistmc.bossbar.TPSBarTask;
import com.mohistmc.commands.BackupWorldCommand;
import com.mohistmc.commands.BansCommand;
import com.mohistmc.commands.DumpCommand;
import com.mohistmc.commands.GetPluginListCommand;
import com.mohistmc.commands.ItemsCommand;
import com.mohistmc.commands.MohistCommand;
import com.mohistmc.commands.PermissionCommand;
import com.mohistmc.commands.PingCommand;
import com.mohistmc.commands.PluginCommand;
import com.mohistmc.commands.ShowsCommand;
import com.mohistmc.feature.InfinitePower;
import com.mohistmc.plugins.MohistPlugin;
import com.mohistmc.util.YamlUtils;
import java.io.File;
import java.io.IOException;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.logging.Level;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.BossEvent;
import org.bukkit.Bukkit;
import org.bukkit.command.Command;
import org.bukkit.configuration.InvalidConfigurationException;
import org.bukkit.configuration.file.YamlConfiguration;

public class MohistConfig {

    private static final List<String> HEADER = Arrays.asList("""
            This is the main configuration file for Mohist.
            As you can see, there's tons to configure. Some options may impact gameplay, so use
            with caution, and make sure you know what each option does before configuring.
            For a reference for any variable inside this file, check out the Mohist wiki at
            https://wiki.mohistmc.com/

            If you need help with the configuration or have any questions related to Spigot,
            join us at the Discord or drop by our forums and leave a post.

            Discord: https://discord.gg/mohistmc
            Forums: https://mohistmc.com/
            Forums (CN): https://mohistmc.cn/
            
            """.split("\\n"));
    /*========================================================================*/
    public static YamlConfiguration config;
    static int version;
    static Map<String, Command> commands;
    private static File CONFIG_FILE;

    public static File mohistyml = new File("mohist-config", "mohist.yml");
    public static YamlConfiguration yml = YamlConfiguration.loadConfiguration(mohistyml);

    public static void init(File configFile) {
        CONFIG_FILE = configFile;
        config = new YamlConfiguration();
        try {
            config.load(CONFIG_FILE);
        } catch (IOException | InvalidConfigurationException ex) {
            Bukkit.getLogger().log(Level.SEVERE, "Could not load mohist.yml, please correct your syntax errors", ex);
            Throwables.throwIfUnchecked(ex);
        }

        config.options().setHeader(HEADER);
        config.options().copyDefaults(true);

        commands = new HashMap<>();
        commands.put("mohist", new MohistCommand("mohist"));
        commands.put("getpluginlist", new GetPluginListCommand("getpluginlist"));
        commands.put("dump", new DumpCommand("dump"));
        commands.put("plugin", new PluginCommand("plugin"));
        commands.put("backupworld", new BackupWorldCommand("backupworld"));
        commands.put("items", new ItemsCommand("items"));
        commands.put("permission", new PermissionCommand("permission"));
        commands.put("bans", new BansCommand("bans"));
        commands.put("shows", new ShowsCommand("shows"));
        commands.put("ping", new PingCommand("ping"));
        commands.put("tpsbar", new BossBarCommand("tpsbar", "Toggles a boss bar showing TPS, MSPT and ping", TPSBarTask.instance(), () -> tpsbarCommandOutput));
        commands.put("rambar", new BossBarCommand("rambar", "Toggles a boss bar showing memory usage", RamBarTask.instance(), () -> rambarCommandOutput));

        MohistPlugin.registerCommands(commands);

        version = getInt("config-version", 1);
        set("config-version", 1);
        readConfig();

        try {
            Class.forName("org.sqlite.JDBC");
            Class.forName("com.mysql.cj.jdbc.Driver");
        } catch (Throwable t) {
            throw new RuntimeException("Error initializing Mohist", t);
        }
    }

    public static void save() {
        YamlUtils.save(mohistyml, yml);
    }

    /**
     * Sets {@code custom.infinite_power}, applies it at once and writes it to the settings file, so it survives a
     * restart and a {@code /mohist reload}.
     *
     * @return whether the file was written
     */
    public static boolean setInfinitePower(boolean enabled) {
        custom_infinite_power = enabled;
        InfinitePower.enabled = enabled;
        config.set("custom.infinite_power", enabled);
        // yml is a second view of the same file that save() writes back, so it must not hold the old value.
        yml.set("custom.infinite_power", enabled);
        try {
            config.save(CONFIG_FILE);
            return true;
        } catch (IOException ex) {
            Bukkit.getLogger().log(Level.SEVERE, "Could not save " + CONFIG_FILE, ex);
            return false;
        }
    }

    public static void registerCommands() {
        for (Map.Entry<String, Command> entry : commands.entrySet()) {
            MinecraftServer.getServer().server.getCommandMap().register(entry.getKey(), "Mohist", entry.getValue());
        }
    }

    static void readConfig() {
        for (Method method : MohistConfig.class.getDeclaredMethods()) {
            if (Modifier.isPrivate(method.getModifiers())) {
                if (method.getParameterTypes().length == 0 && method.getReturnType() == Void.TYPE) {
                    try {
                        method.setAccessible(true);
                        method.invoke(null);
                    } catch (InvocationTargetException ex) {
                        Throwables.throwIfUnchecked(ex.getCause());
                    } catch (Exception ex) {
                        Bukkit.getLogger().log(Level.SEVERE, "Error invoking " + method, ex);
                    }
                }
            }
        }

        try {
            config.save(CONFIG_FILE);
        } catch (IOException ex) {
            Bukkit.getLogger().log(Level.SEVERE, "Could not save " + CONFIG_FILE, ex);
        }
    }

    private static void set(String path, Object val) {
        config.set(path, val);
    }

    private static boolean getBoolean(String path, boolean def) {
        config.addDefault(path, def);
        return config.getBoolean(path, config.getBoolean(path));
    }

    private static int getInt(String path, int def) {
        config.addDefault(path, def);
        return config.getInt(path, config.getInt(path));
    }

    private static <T> List<String> getStringList(String path, T def) {
        config.addDefault(path, def);
        return config.getStringList(path);
    }

    private static String getString(String path, String def) {
        config.addDefault(path, def);
        return config.getString(path, config.getString(path));
    }

    // A mistyped value falls back to the default instead of failing startup.
    private static <E extends Enum<E>> E getEnum(String path, E def) {
        String value = getString(path, def.name());
        try {
            return Enum.valueOf(def.getDeclaringClass(), value.trim().toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException e) {
            Bukkit.getLogger().warning("Invalid value '" + value + "' for " + path + " in mohist.yml, using " + def.name());
            return def;
        }
    }

    private static double getDouble(String path, double def) {
        config.addDefault(path, def);
        return config.getDouble(path, config.getDouble(path));
    }

    public static String mohist_lang() {
        return yml.getString("mohist.lang", Locale.getDefault().toString());
    }
    public static String motd() {
        return ColorsAPI.of(MohistConfig.motdFirstLine) + "\n" + ColorsAPI.of(MohistConfig.motdSecondLine);
    }

    public static boolean isProxyOnlineMode() {
        return org.bukkit.Bukkit.getOnlineMode()  || (velocity_enabled && velocity_onlineMode);
    }

    public static boolean show_logo;
    public static String mohist_lang;
    public static boolean check_update;
    public static int maximumRepairCost;
    public static boolean enchantment_fix;
    public static int max_enchantment_level;

    public static boolean player_modlist_blacklist_enable;
    public static List<String> player_modlist_blacklist;

    public static boolean server_modlist_whitelist_enable;
    public static String server_modlist_whitelist;
    public static int maxBees;
    public static boolean bookAnimationTick;
    public static boolean networkmanager_debug;
    public static List<String> networkmanager_intercept;
    public static boolean keepinventory_global;
    public static boolean keepinventory_inventory;
    public static boolean keepinventory_permission_enable;
    public static String keepinventory_inventory_permission;
    public static boolean keepinventory_exp;
    public static String keepinventory_exp_permission;

    // Thread Priority
    public static int server_thread;

    public static boolean clear_item;
    public static boolean clear_enable;
    public static List<String> clear_item_whitelist;
    public static String clear_item_msg;
    public static String clear_countdown_msg;
    public static int clear_time;

    public static boolean clear_noitem;
    public static List<String> clear_noitem_whitelist;
    public static String clear_noitem_msg;

    // Ban
    public static boolean ban_item_enable;
    public static List<String> ban_item_materials;
    public static boolean ban_entity_enable;
    public static List<String> ban_entity_types;

    public static boolean ban_enchantment_enable;
    public static List<String> ban_enchantment_list;

    public static boolean motdEnable;
    public static String motdFirstLine;
    public static String motdSecondLine;
    public static String pingCommandOutput;

    // Ban events
    public static boolean doFireTick;
    public static boolean explosion;

    public static boolean worldmanage;

    public static boolean bukkitpermissionshandler;
    public static boolean velocity_enabled;
    public static boolean velocity_onlineMode;
    public static String velocity_secret;
    // Accept the HAProxy PROXY protocol (v1/v2) header from a proxy in front of the server.
    // Every connection must then start with that header, so only enable it behind such a proxy.
    public static boolean proxy_protocol;

    public static boolean recipe_warn;

    public static boolean tpa_enable;
    public static boolean tpa_permissions_enable;
    public static boolean back_enable;
    public static boolean back_permissions_enable;
    public static boolean permissions_debug_enable;
    public static boolean permissions_debug_console;
    public static boolean permissions_send_player;

    public static boolean watchdog_spigot;
    public static boolean watchdog_mohist;
    public static boolean async_save_world;

    //Messaes
    public static String message_require_forge;

    public static String server_mod_name;

    public static boolean deepseek_enable;
    public static String deepseek_apikey;
    public static String deepseek_model;
    public static String deepseek_system;
    public static String deepseek_command;
    public static String deepseek_chatfromat;

    public static boolean custom_no_villager;
    public static boolean custom_entity_tp_end;
    public static boolean custom_entity_tp_nether;
    public static boolean custom_raid_no_emerald;
    public static int custom_lava_speed_normal;
    public static int custom_lava_speed_nether;
    public static boolean custom_infinite_power;
    public static String ping_status_version;

    public static boolean spark_enabled;
    public static boolean spark_enable_immediately;

    public static String tpsbarCommandOutput;
    public static String tpsbarTitle;
    public static BossEvent.BossBarOverlay tpsbarOverlay;
    public static TPSBarTask.FillMode tpsbarFillMode;
    public static BossEvent.BossBarColor tpsbarColorGood;
    public static BossEvent.BossBarColor tpsbarColorMedium;
    public static BossEvent.BossBarColor tpsbarColorLow;
    public static String tpsbarTextColorGood;
    public static String tpsbarTextColorMedium;
    public static String tpsbarTextColorLow;
    public static int tpsbarTickInterval;

    public static String rambarCommandOutput;
    public static String rambarTitle;
    public static BossEvent.BossBarColor rambarColorGood;
    public static BossEvent.BossBarColor rambarColorMedium;
    public static BossEvent.BossBarColor rambarColorLow;
    public static String rambarTextColorGood;
    public static String rambarTextColorMedium;
    public static String rambarTextColorLow;
    public static int rambarTickInterval;

    // Keys and defaults match Purpur's purpur.yml so its settings can be copied over.
    private static void bossbars() {
        tpsbarCommandOutput = getString("settings.messages.tpsbar-command-output", "<green>Tpsbar toggled <onoff> for <target>");
        tpsbarTitle = getString("settings.command.tpsbar.title", "<gray>TPS<yellow>:</yellow> <tps> MSPT<yellow>:</yellow> <mspt> Ping<yellow>:</yellow> <ping>ms");
        tpsbarOverlay = getEnum("settings.command.tpsbar.overlay", BossEvent.BossBarOverlay.NOTCHED_20);
        tpsbarFillMode = getEnum("settings.command.tpsbar.fill-mode", TPSBarTask.FillMode.MSPT);
        tpsbarColorGood = getEnum("settings.command.tpsbar.progress-color.good", BossEvent.BossBarColor.GREEN);
        tpsbarColorMedium = getEnum("settings.command.tpsbar.progress-color.medium", BossEvent.BossBarColor.YELLOW);
        tpsbarColorLow = getEnum("settings.command.tpsbar.progress-color.low", BossEvent.BossBarColor.RED);
        tpsbarTextColorGood = getString("settings.command.tpsbar.text-color.good", "<gradient:#55ff55:#00aa00><text></gradient>");
        tpsbarTextColorMedium = getString("settings.command.tpsbar.text-color.medium", "<gradient:#ffff55:#ffaa00><text></gradient>");
        tpsbarTextColorLow = getString("settings.command.tpsbar.text-color.low", "<gradient:#ff5555:#aa0000><text></gradient>");
        tpsbarTickInterval = Math.max(1, getInt("settings.command.tpsbar.tick-interval", 20));

        rambarCommandOutput = getString("settings.messages.rambar-command-output", "<green>Rambar toggled <onoff> for <target>");
        rambarTitle = getString("settings.command.rambar.title", "<gray>Ram<yellow>:</yellow> <used>/<xmx> (<percent>)");
        rambarColorGood = getEnum("settings.command.rambar.progress-color.good", BossEvent.BossBarColor.GREEN);
        rambarColorMedium = getEnum("settings.command.rambar.progress-color.medium", BossEvent.BossBarColor.YELLOW);
        rambarColorLow = getEnum("settings.command.rambar.progress-color.low", BossEvent.BossBarColor.RED);
        rambarTextColorGood = getString("settings.command.rambar.text-color.good", "<gradient:#55ff55:#00aa00><text></gradient>");
        rambarTextColorMedium = getString("settings.command.rambar.text-color.medium", "<gradient:#ffff55:#ffaa00><text></gradient>");
        rambarTextColorLow = getString("settings.command.rambar.text-color.low", "<gradient:#ff5555:#aa0000><text></gradient>");
        rambarTickInterval = Math.max(1, getInt("settings.command.rambar.tick-interval", 20));
    }

    private static void spark() {
        spark_enabled = getBoolean("spark.enabled", true);
        spark_enable_immediately = getBoolean("spark.enable-immediately", false);
    }

    private static void mohist() {
        show_logo = getBoolean("mohist.show_logo", true);
        mohist_lang = getString("mohist.lang", Locale.getDefault().toString());
        check_update = getBoolean("mohist.check_update", true);
        ping_status_version = getString("mohist.ping_status_version", "mohist 1.20.1");
        watchdog_spigot = getBoolean("mohist.watchdog_spigot", true);
        watchdog_mohist = getBoolean("mohist.watchdog_mohist", false);
        maximumRepairCost = getInt("anvilfix.maximumrepaircost", 40);
        enchantment_fix = getBoolean("anvilfix.enchantment_fix", false);
        max_enchantment_level = getInt("anvilfix.max_enchantment_level", 32767);
        player_modlist_blacklist_enable = getBoolean("player_modlist_blacklist.enable", false);
        player_modlist_blacklist = getStringList("player_modlist_blacklist.list", new ArrayList<>());
        server_modlist_whitelist_enable = getBoolean("server_modlist_whitelist.enable", false);
        server_modlist_whitelist = getString("server_modlist_whitelist.list", ServerAPI.modlists_All.toString().replace(", mohist", ""));
        maxBees = getInt("custom.max-bees-in-hive", 3);
        bookAnimationTick = getBoolean("enchantment-table-book-animation-tick", false);
        networkmanager_debug = getBoolean("networkmanager.debug", false);
        networkmanager_intercept = getStringList("networkmanager.intercept", new ArrayList<>());
        keepinventory_global = getBoolean("keepinventory.global.enable", false);
        keepinventory_inventory = getBoolean("keepinventory.global.inventory", true);
        keepinventory_permission_enable = getBoolean("keepinventory.permission.enable", false);
        keepinventory_inventory_permission = getString("keepinventory.permission.inventory", "mohist.keepinventory.inventory");
        keepinventory_exp = getBoolean("keepinventory.global.exp", true);
        keepinventory_exp_permission = getString("keepinventory.permission.exp", "mohist.keepinventory.exp");
        server_thread = getInt("threadpriority.server_thread", 8);

        clear_enable = getBoolean("entity.clear.enable", false);
        clear_time = getInt("entity.clear.time", 1800);
        clear_countdown_msg = getString("entity.clear.countdown.msg", "§8[§3Server§8] §7Items will be cleared in §e%seconds% §7seconds§8!");

        clear_item = getBoolean("entity.clear.item.enable", false);
        clear_item_whitelist = getStringList("entity.clear.item.whitelist", new ArrayList<>());
        clear_item_msg = getString("entity.clear.item.msg", "§8[§3Server§8] §7Cleaned up §a%size% §7dropped items§8.");

        clear_noitem = getBoolean("entity.clear.noitem.enable", false);
        clear_noitem_whitelist = getStringList("entity.clear.noitem.whitelist", new ArrayList<>());
        clear_noitem_msg = getString("entity.clear.noitem.msg", "§8[§3Server§8] §7Cleaned up §a%size% §7mobs§8.");

        ban_item_enable = getBoolean("ban.item.enable" , false);
        ban_item_materials = getStringList("ban.item.list", new ArrayList<>());
        ban_entity_enable = getBoolean("ban.entity.enable", false);
        ban_entity_types = getStringList("ban.entity.list", new ArrayList<>());
        ban_enchantment_enable = getBoolean("ban.enchantment.enable", false);
        ban_enchantment_list = getStringList("ban.enchantment.list", new ArrayList<>());
        motdEnable = getBoolean("motd.enable", false);
        motdFirstLine = getString("motd.firstline", "<RAINBOW1>A Minecraft Server</RAINBOW>");
        motdSecondLine = getString("motd.secondline", "");

        pingCommandOutput = getString("settings.messages.ping-command-output", "§b%s§7's ping is §a%sms");

        doFireTick = getBoolean("events.fire_tick", false);
        explosion = getBoolean("events.explosion", false);
        bukkitpermissionshandler = getBoolean("forge.bukkitpermissionshandler", true);
        worldmanage = getBoolean("worldmanage", true);
        velocity_enabled = getBoolean("velocity.enabled", false);
        velocity_onlineMode = getBoolean("velocity.onlineMode", false);
        velocity_secret = getString("velocity.secret", "");
        proxy_protocol = getBoolean("proxies.proxy-protocol", false);

        recipe_warn = getBoolean("recipe.warn", false);
        tpa_enable = getBoolean("tpa.enable", false);
        tpa_permissions_enable = getBoolean("tpa.permissions", true);
        back_enable = getBoolean("back.enable", false);
        back_permissions_enable = getBoolean("back.permissions", true);

        permissions_debug_enable = getBoolean("permissions.debug.enable", false);
        permissions_debug_console = getBoolean("permissions.debug.console", false);
        permissions_send_player = getBoolean("permissions.debug.player", false);
        async_save_world = getBoolean("world.async_save", false);

        message_require_forge = getString("message.require_forge", "§cThis server has mods that require §eForge §cto be installed on the client§8. §7Contact your server admin for more details§8.");
        server_mod_name = getString("server_mod_name", "mohist");

        deepseek_enable = getBoolean("deepseek.enable", false);
        deepseek_apikey = getString("deepseek.apikey", "mohist");
        deepseek_model = getString("deepseek.model", "deepseek-chat");
        deepseek_system = getString("deepseek.system", "你的名字叫小小墨，年龄18岁，是个可爱的女孩子!");
        deepseek_command = getString("deepseek.command", "ai");
        deepseek_chatfromat = getString("deepseek.chatfromat", "<小小墨> %s");

        custom_no_villager = getBoolean("custom.no_villager", false);
        custom_entity_tp_end = getBoolean("custom.entity_tp_end", true);
        custom_entity_tp_nether = getBoolean("custom.entity_tp_nether", true);
        custom_raid_no_emerald = getBoolean("custom.raid_no_emerald", false);
        custom_lava_speed_normal = getInt("custom.lava_speed.normal", 30);
        custom_lava_speed_nether = getInt("custom.lava_speed.nether", 10);
        custom_infinite_power = getBoolean("custom.infinite_power", false);
        InfinitePower.enabled = custom_infinite_power;

        getBoolean("keepinventory.world.inventory", false);
        getBoolean("keepinventory.world.exp", false);
    }
}