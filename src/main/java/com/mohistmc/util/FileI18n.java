package com.mohistmc.util;

import com.mohistmc.MohistMC;
import com.mohistmc.i18n.i18n;
import java.io.IOException;
import java.io.InputStream;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.HashMap;
import java.util.Map;
import java.util.Properties;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import net.kyori.adventure.text.minimessage.MiniMessage;
import net.kyori.adventure.text.serializer.legacy.LegacyComponentSerializer;

/**
 * Messages read from {@code locale.properties} in the server folder, used when
 * {@code mohist.lang} is set to {@code file}.
 * <p>
 * The file is created from the bundled English messages the first time it is
 * missing. Keys absent from it fall back to the bundled English text, so the
 * file only needs the keys an owner wants to change. Values may use
 * MiniMessage tags ({@code <aqua>}, {@code <#55ffff>}, {@code <gradient:...>}),
 * {@code &} codes ({@code &b}, {@code &#55ffff}) and {@code §} codes, in any
 * mix; everything is turned into {@code §} codes, since callers send the
 * result as a plain string.
 */
public class FileI18n extends i18n {

    public static final String MODE = "file";
    public static final Path FILE = Paths.get("locale.properties");

    private static final String BUNDLED = "lang/message.properties";
    private static final Pattern AMP_HEX = Pattern.compile("&#([0-9a-fA-F]{6})");
    private static final Pattern AMP_CODE = Pattern.compile("&([0-9a-fA-Fk-oK-OrRxX])");
    private static final Pattern MINI_TAG = Pattern.compile("<[a-zA-Z#/!][^<>]*>");
    private static final LegacyComponentSerializer LEGACY = LegacyComponentSerializer.builder()
            .character(LegacyComponentSerializer.SECTION_CHAR)
            .hexColors()
            .useUnusualXRepeatedCharacterHexFormat()
            .build();

    private final Map<String, String> messages;

    public FileI18n(ClassLoader classLoader) {
        super(classLoader, "en_US");
        this.messages = load(classLoader);
    }

    public static boolean isFileMode(String lang) {
        return MODE.equalsIgnoreCase(lang);
    }

    @Override
    public String as(String key) {
        String value = messages.get(key);
        return value != null ? value : super.as(key);
    }

    private static Map<String, String> load(ClassLoader classLoader) {
        Map<String, String> result = new HashMap<>();
        try {
            if (Files.notExists(FILE)) {
                try (InputStream in = classLoader.getResourceAsStream(BUNDLED)) {
                    if (in != null) {
                        // Written with & codes, which are easier to type than §.
                        String defaults = new String(in.readAllBytes(), StandardCharsets.UTF_8).replace('§', '&');
                        Files.writeString(FILE, defaults, StandardCharsets.UTF_8);
                        MohistMC.LOGGER.info("Created {} from the default English messages.", FILE.toAbsolutePath());
                    }
                }
            }
            if (Files.exists(FILE)) {
                Properties properties = new Properties();
                try (Reader reader = Files.newBufferedReader(FILE, StandardCharsets.UTF_8)) {
                    properties.load(reader);
                }
                for (String key : properties.stringPropertyNames()) {
                    result.put(key, colorize(properties.getProperty(key)));
                }
            }
        } catch (IOException | RuntimeException e) {
            MohistMC.LOGGER.error("Could not read {}; using the default English messages.", FILE.toAbsolutePath(), e);
        }
        return result;
    }

    /**
     * Turns {@code &} codes and MiniMessage tags into {@code §} codes.
     */
    public static String colorize(String text) {
        if (text == null || text.isEmpty()) {
            return text;
        }
        if (MINI_TAG.matcher(text).find()) {
            // MiniMessage rejects input holding legacy codes, so they become
            // the equivalent tags before parsing.
            return LEGACY.serialize(MiniMessage.miniMessage().deserialize(legacyToTags(text)));
        }
        String out = replaceAll(AMP_HEX, text, m -> {
            StringBuilder code = new StringBuilder("§x");
            for (char c : m.group(1).toCharArray()) {
                code.append('§').append(Character.toLowerCase(c));
            }
            return code.toString();
        });
        return AMP_CODE.matcher(out).replaceAll("§$1");
    }

    private static final Pattern LEGACY_HEX = Pattern.compile("[&§][xX]((?:[&§][0-9a-fA-F]){6})");
    private static final Pattern LEGACY_CODE = Pattern.compile("[&§]([0-9a-fA-Fk-oK-OrR])");
    private static final Map<Character, String> LEGACY_TAGS = Map.ofEntries(
            Map.entry('0', "black"), Map.entry('1', "dark_blue"), Map.entry('2', "dark_green"),
            Map.entry('3', "dark_aqua"), Map.entry('4', "dark_red"), Map.entry('5', "dark_purple"),
            Map.entry('6', "gold"), Map.entry('7', "gray"), Map.entry('8', "dark_gray"),
            Map.entry('9', "blue"), Map.entry('a', "green"), Map.entry('b', "aqua"),
            Map.entry('c', "red"), Map.entry('d', "light_purple"), Map.entry('e', "yellow"),
            Map.entry('f', "white"), Map.entry('k', "obfuscated"), Map.entry('l', "bold"),
            Map.entry('m', "strikethrough"), Map.entry('n', "underlined"), Map.entry('o', "italic"),
            Map.entry('r', "reset"));

    private static String legacyToTags(String text) {
        String out = replaceAll(AMP_HEX, text, m -> "<#" + m.group(1) + ">");
        out = replaceAll(LEGACY_HEX, out, m -> "<#" + m.group(1).replaceAll("[&§]", "") + ">");
        return replaceAll(LEGACY_CODE, out, m -> "<" + LEGACY_TAGS.get(Character.toLowerCase(m.group(1).charAt(0))) + ">");
    }

    private static String replaceAll(Pattern pattern, String text, java.util.function.Function<Matcher, String> replacer) {
        Matcher m = pattern.matcher(text);
        StringBuilder sb = new StringBuilder();
        while (m.find()) {
            m.appendReplacement(sb, Matcher.quoteReplacement(replacer.apply(m)));
        }
        m.appendTail(sb);
        return sb.toString();
    }
}
