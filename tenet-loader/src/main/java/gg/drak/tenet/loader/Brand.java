package gg.drak.tenet.loader;

/**
 * Everything that names the server this loader runs: its API project, links, banner,
 * file names and tips. This loader is a copy of the FastPaper loader
 * (DragonFixes/FastPaper, {@code fastpaper-loader/}) that differs mainly in this class,
 * so product details belong here rather than in the logic, and fixes port across by
 * copying the other files.
 */
final class Brand {

    private Brand() {
    }

    /** Server name in user-facing text. */
    static final String NAME = "Tenet";
    /** api.drak.gg project id of the server builds; also the cache folder name. */
    static final String PROJECT = "tenet";
    /** File name of the loader jar itself, used in advice printed to the owner. */
    static final String LOADER_JAR = "tenetloader.jar";
    /** The loader's settings file in the server folder. */
    static final String CONFIG_FILE = "tenet-loader.properties";
    /** Manifest attribute holding the Minecraft version the loader asks for by default. */
    static final String MC_VERSION_ATTRIBUTE = "Tenet-Minecraft-Version";
    /** System property telling the server which loader version started it. */
    static final String LOADER_VERSION_PROPERTY = "tenet.loader.version";

    static final String GITHUB = "https://github.com/DragonFixes/MohistPerformanceFork";
    static final String ISSUES = GITHUB + "/issues";
    static final String DISCORD = "https://drak.gg/discord/streamline";

    /** Shown after the name and Minecraft version in the banner. */
    static final String TAGLINE = "Forge mods and Bukkit plugins on one server";

    /** Oldest Java release the server runs on; the loader checks it before downloading. */
    static final int REQUIRED_JAVA = 17;
    /** Example Minecraft version in the comment of the {@code minecraft-version} setting. */
    static final String MC_VERSION_EXAMPLE = "1.20.1";

    /** Whether the server loads mods, which adds a Mods row to the report. */
    static final boolean LOADS_MODS = true;
    /** Default of the {@code simd} setting: Tenet has no Vector API code, so the module stays off. */
    static final String SIMD_DEFAULT = "false";
    /** Example given in the comment of the {@code jvm-args} setting. */
    static final String JVM_ARGS_EXAMPLE = "-Dfile.encoding=UTF-8";

    static final String[] LOGO = {
        " _____                _   ",
        "|_   _|__ _ __   ___| |_ ",
        "  | |/ _ \\ '_ \\ / _ \\ __|",
        "  | |  __/ | | |  __/ |_ ",
        "  |_|\\___|_| |_|\\___|\\__|",
    };

    static final String[] TIPS = {
        "Tenet settings live in mohist-config/mohist.yml.",
        "Mods go in mods/, Bukkit and Spigot plugins in plugins/. Both run side by side.",
        "A mod crashing on startup? Report it with the crash report: " + ISSUES,
        "Lagging? On Java 21 or newer, run /spark profiler. Spark ships inside Tenet.",
        "Watch TPS and memory in a boss bar with /tpsbar and /rambar.",
        "Stay on one build: set build=<number> in " + CONFIG_FILE + ".",
        "Add JVM flags with jvm-args= in " + CONFIG_FILE + ", or before -jar.",
        "Questions or a bug? The Discord is the fastest way to get help: " + DISCORD,
        "Prefer low GC pauses over throughput? Try flags=zgc in " + CONFIG_FILE + ".",
        "Turn on restart-on-crash=true to bring the server back after a crash.",
        "Star Tenet on GitHub to follow new builds: " + GITHUB,
    };
}
