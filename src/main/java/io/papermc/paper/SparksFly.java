package io.papermc.paper;

import com.mohistmc.MohistConfig;
import java.io.File;
import java.io.IOException;
import java.lang.invoke.MethodHandle;
import java.lang.invoke.MethodHandles;
import java.lang.invoke.MethodType;
import java.lang.reflect.Proxy;
import java.net.URL;
import java.net.URLClassLoader;
import java.nio.file.Files;
import java.util.Collection;
import java.util.List;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.logging.Level;
import java.util.logging.Logger;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.TextColor;
import net.minecraftforge.fml.ModList;
import org.bukkit.Server;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.plugin.Plugin;

/**
 * Runs the spark profiler bundled with the server, as Paper does.
 * <p>
 * The profiler is Paper's {@code spark-paper} module. The launcher extracts it
 * to {@code libraries/com/mohistmc/builtin/spark-paper.jar} and it is loaded in
 * its own class loader on top of the server's, so it sees the Bukkit API.
 * spark-paper is compiled for Java 21 while the server is compiled for Java 17,
 * so its API is reached through method handles rather than linked directly,
 * and the profiler stays off on older runtimes.
 * <p>
 * Configured by {@code spark.enabled} and {@code spark.enable-immediately} in
 * mohist.yml. Starting the server with {@code -Dpaper.preferSparkPlugin=true}
 * loads the spark plugin instead. The launcher's {@code AutoDeleteMods} moves the
 * spark mod out of the mods folder before mods load; if one is loaded anyway, it
 * takes precedence.
 */
// It's like electricity.
public final class SparksFly {
    public static final String ID = "spark";
    public static final String COMMAND_NAME = "spark";

    private static final String PREFER_SPARK_PLUGIN_PROPERTY = "paper.preferSparkPlugin";
    private static final String JAR_PATH = "com/mohistmc/builtin/spark-paper.jar";
    private static final int REQUIRED_JAVA_VERSION = 21;

    private static final int SPARK_YELLOW = 0xffc93a;

    private final Logger logger;
    private final Module spark;
    private final ConcurrentLinkedQueue<Runnable> mainThreadTaskQueue;
    private final ExecutorService asyncExecutor;

    private boolean enabled;
    private boolean disabledInConfigurationWarningLogged;

    public SparksFly(final Server server) {
        this.mainThreadTaskQueue = new ConcurrentLinkedQueue<>();
        this.logger = Logger.getLogger(ID);
        final AtomicInteger threadId = new AtomicInteger();
        this.asyncExecutor = Executors.newCachedThreadPool(runnable -> {
            final Thread thread = new Thread(runnable, "spark-async-" + threadId.incrementAndGet());
            thread.setDaemon(true);
            return thread;
        });
        this.spark = this.loadModule(server);
    }

    private Module loadModule(final Server server) {
        if (Runtime.version().feature() < REQUIRED_JAVA_VERSION) {
            this.logger.log(Level.WARNING, "The bundled spark profiler requires Java " + REQUIRED_JAVA_VERSION + " or newer and will not be enabled (running Java " + Runtime.version().feature() + ").");
            return null;
        }
        if (ModList.get() != null && ModList.get().isLoaded(ID)) {
            this.logger.log(Level.INFO, "The spark mod is installed, so the bundled spark profiler will not be enabled.");
            return null;
        }
        final File jar = new File(librariesDir(), JAR_PATH);
        if (!jar.isFile()) {
            this.logger.log(Level.WARNING, "The bundled spark profiler is missing (" + jar.getPath() + ") and will not be enabled.");
            return null;
        }
        this.logger.log(Level.INFO, "This server bundles the spark profiler. For more information please visit https://docs.papermc.io/paper/profiling");
        try {
            return new Module(jar, server, this.logger, this::executeAsync, this.mainThreadTaskQueue::offer, SparksFly::lookupClass);
        } catch (final Throwable t) {
            this.logger.log(Level.SEVERE, "Failed to load the bundled spark profiler", t);
            return null;
        }
    }

    private static File librariesDir() {
        final File cache = new File("libraries/com/mohistmc/cache", "libPath.txt");
        if (cache.isFile()) {
            try {
                return new File(Files.readString(cache.toPath()).trim());
            } catch (final IOException ignored) {
                // Fall back to the default libraries folder.
            }
        }
        return new File("libraries");
    }

    private void executeAsync(final Runnable runnable) {
        this.asyncExecutor.execute(this.catching(runnable, "asynchronous"));
    }

    private Runnable catching(final Runnable runnable, final String type) {
        return () -> {
            try {
                runnable.run();
            } catch (final Throwable t) {
                SparksFly.this.logger.log(Level.SEVERE, "An exception was encountered while executing a " + type + " spark task", t);
            }
        };
    }

    private static Class<?> lookupClass(final String className) throws ClassNotFoundException {
        try {
            return Class.forName(className);
        } catch (final ClassNotFoundException e) {
            for (final Plugin plugin : org.bukkit.Bukkit.getPluginManager().getPlugins()) {
                try {
                    return Class.forName(className, false, plugin.getClass().getClassLoader());
                } catch (final ClassNotFoundException exception) {
                    e.addSuppressed(exception);
                }
            }
            throw e;
        }
    }

    public void executeMainThreadTasks() {
        Runnable task;
        while ((task = this.mainThreadTaskQueue.poll()) != null) {
            this.catching(task, "synchronous").run();
        }
    }

    public void enableEarlyIfRequested() {
        if (!isPluginPreferred() && shouldEnableImmediately()) {
            this.enable();
        }
    }

    public void enableBeforePlugins() {
        if (!isPluginPreferred()) {
            this.enable();
        }
    }

    public void enableAfterPlugins(final Server server) {
        final boolean isPluginPreferred = isPluginPreferred();
        final boolean isPluginEnabled = isPluginEnabled(server);
        if (!isPluginPreferred || !isPluginEnabled) {
            if (isPluginPreferred && !this.enabled) {
                this.logger.log(Level.INFO, "The spark plugin has been preferred but was not loaded. The bundled spark profiler will enabled instead.");
            }
            this.enable();
        }
    }

    private void enable() {
        if (!this.enabled && this.spark != null) {
            if (MohistConfig.spark_enabled) {
                try {
                    this.spark.enable();
                    this.enabled = true;
                } catch (final Throwable t) {
                    this.logger.log(Level.SEVERE, "Failed to enable the bundled spark profiler", t);
                }
            } else {
                if (!this.disabledInConfigurationWarningLogged) {
                    this.logger.log(Level.INFO, "The spark profiler will not be enabled because it is currently disabled in the configuration.");
                    this.disabledInConfigurationWarningLogged = true;
                }
            }
        }
    }

    public void disable() {
        if (this.enabled) {
            this.enabled = false;
            this.spark.disable();
        }
    }

    public void registerCommandBeforePlugins(final Server server) {
        if (!isPluginPreferred()) {
            this.registerCommand(server);
        }
    }

    public void registerCommandAfterPlugins(final Server server) {
        if ((!isPluginPreferred() || !isPluginEnabled(server)) && server.getCommandMap().getCommand(COMMAND_NAME) == null) {
            this.registerCommand(server);
        }
    }

    private void registerCommand(final Server server) {
        if (this.spark != null) {
            server.getCommandMap().register(COMMAND_NAME, "paper", new CommandImpl(COMMAND_NAME, this.spark.getPermissions()));
        }
    }

    public void tickStart() {
        if (this.enabled) {
            this.spark.onServerTickStart();
        }
    }

    public void tickEnd(final double duration) {
        if (this.enabled) {
            this.spark.onServerTickEnd(duration);
        }
    }

    void executeCommand(final CommandSender sender, final String[] args) {
        this.spark.executeCommand(sender, args);
    }

    List<String> tabComplete(final CommandSender sender, final String[] args) {
        return this.spark.tabComplete(sender, args);
    }

    public static boolean isPluginPreferred() {
        return Boolean.getBoolean(PREFER_SPARK_PLUGIN_PROPERTY);
    }

    private static boolean isPluginEnabled(final Server server) {
        return server.getPluginManager().isPluginEnabled(ID);
    }

    private static boolean shouldEnableImmediately() {
        return MohistConfig.spark_enable_immediately;
    }

    public final class CommandImpl extends Command {
        CommandImpl(final String name, final Collection<String> permissions) {
            super(name);
            this.setPermission(String.join(";", permissions));
        }

        @Override
        public boolean execute(final CommandSender sender, final String commandLabel, final String[] args) {
            if (SparksFly.this.enabled) {
                SparksFly.this.executeCommand(sender, args);
            } else {
                sender.sendMessage(Component.text("The spark profiler is currently disabled.", TextColor.color(SPARK_YELLOW)));
            }
            return true;
        }

        @Override
        public List<String> tabComplete(final CommandSender sender, final String alias, final String[] args) throws IllegalArgumentException {
            if (SparksFly.this.enabled) {
                return SparksFly.this.tabComplete(sender, args);
            }
            return List.of();
        }
    }

    @FunctionalInterface
    private interface ClassLookup {
        Class<?> lookup(String className) throws Exception;
    }

    @FunctionalInterface
    private interface TaskSink {
        void accept(Runnable runnable);
    }

    /**
     * {@code me.lucko.spark.paper.api.PaperSparkModule}, reached through method
     * handles because its classes target a newer Java version than this server.
     */
    private static final class Module {
        private final Object instance;
        private final MethodHandle enable;
        private final MethodHandle disable;
        private final MethodHandle executeCommand;
        private final MethodHandle tabComplete;
        private final MethodHandle getPermissions;
        private final MethodHandle onServerTickStart;
        private final MethodHandle onServerTickEnd;

        Module(final File jar, final Server server, final Logger logger, final TaskSink async, final TaskSink sync, final ClassLookup classLookup) throws Throwable {
            final ClassLoader loader = new URLClassLoader("spark", new URL[]{jar.toURI().toURL()}, SparksFly.class.getClassLoader());
            final Class<?> moduleClass = Class.forName("me.lucko.spark.paper.api.PaperSparkModule", true, loader);
            final Class<?> compatibilityClass = Class.forName("me.lucko.spark.paper.api.Compatibility", true, loader);
            final Class<?> schedulerClass = Class.forName("me.lucko.spark.paper.api.PaperScheduler", true, loader);
            final Class<?> classLookupClass = Class.forName("me.lucko.spark.paper.api.PaperClassLookup", true, loader);

            final Object compatibility = compatibilityClass.getField("VERSION_1_0").get(null);
            final Object scheduler = Proxy.newProxyInstance(loader, new Class<?>[]{schedulerClass}, (proxy, method, args) -> switch (method.getName()) {
                case "executeAsync" -> {
                    async.accept((Runnable) args[0]);
                    yield null;
                }
                case "executeSync" -> {
                    sync.accept((Runnable) args[0]);
                    yield null;
                }
                default -> objectMethod(proxy, method.getName(), args);
            });
            final Object lookup = Proxy.newProxyInstance(loader, new Class<?>[]{classLookupClass}, (proxy, method, args) ->
                    "lookup".equals(method.getName()) ? classLookup.lookup((String) args[0]) : objectMethod(proxy, method.getName(), args));

            final MethodHandles.Lookup handles = MethodHandles.publicLookup();
            this.instance = handles.findStatic(moduleClass, "create", MethodType.methodType(moduleClass, compatibilityClass, Server.class, Logger.class, schedulerClass, classLookupClass))
                    .invoke(compatibility, server, logger, scheduler, lookup);
            this.enable = virtual(handles, moduleClass, "enable", MethodType.methodType(void.class));
            this.disable = virtual(handles, moduleClass, "disable", MethodType.methodType(void.class));
            this.executeCommand = virtual(handles, moduleClass, "executeCommand", MethodType.methodType(void.class, CommandSender.class, String[].class));
            this.tabComplete = virtual(handles, moduleClass, "tabComplete", MethodType.methodType(List.class, CommandSender.class, String[].class));
            this.getPermissions = virtual(handles, moduleClass, "getPermissions", MethodType.methodType(Collection.class));
            this.onServerTickStart = virtual(handles, moduleClass, "onServerTickStart", MethodType.methodType(void.class));
            this.onServerTickEnd = virtual(handles, moduleClass, "onServerTickEnd", MethodType.methodType(void.class, double.class));
        }

        private MethodHandle virtual(final MethodHandles.Lookup handles, final Class<?> owner, final String name, final MethodType type) throws ReflectiveOperationException {
            return handles.findVirtual(owner, name, type).bindTo(this.instance);
        }

        private static Object objectMethod(final Object proxy, final String name, final Object[] args) {
            return switch (name) {
                case "hashCode" -> System.identityHashCode(proxy);
                case "equals" -> proxy == args[0];
                case "toString" -> "SparksFly$" + Integer.toHexString(System.identityHashCode(proxy));
                default -> throw new UnsupportedOperationException(name);
            };
        }

        void enable() {
            invoke(this.enable);
        }

        void disable() {
            invoke(this.disable);
        }

        void executeCommand(final CommandSender sender, final String[] args) {
            try {
                this.executeCommand.invoke(sender, args);
            } catch (final Throwable t) {
                throw rethrow(t);
            }
        }

        @SuppressWarnings("unchecked")
        List<String> tabComplete(final CommandSender sender, final String[] args) {
            try {
                return (List<String>) this.tabComplete.invoke(sender, args);
            } catch (final Throwable t) {
                throw rethrow(t);
            }
        }

        @SuppressWarnings("unchecked")
        Collection<String> getPermissions() {
            try {
                return (Collection<String>) this.getPermissions.invoke();
            } catch (final Throwable t) {
                throw rethrow(t);
            }
        }

        void onServerTickStart() {
            invoke(this.onServerTickStart);
        }

        void onServerTickEnd(final double duration) {
            try {
                this.onServerTickEnd.invoke(duration);
            } catch (final Throwable t) {
                throw rethrow(t);
            }
        }

        private static void invoke(final MethodHandle handle) {
            try {
                handle.invoke();
            } catch (final Throwable t) {
                throw rethrow(t);
            }
        }

        private static RuntimeException rethrow(final Throwable t) {
            if (t instanceof RuntimeException runtime) return runtime;
            if (t instanceof Error error) throw error;
            return new RuntimeException(t);
        }
    }
}
