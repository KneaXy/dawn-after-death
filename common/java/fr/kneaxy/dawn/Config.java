package fr.kneaxy.dawn;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.nio.file.attribute.FileTime;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.world.Difficulty;

/**
 * The config file, read and written here so that Forge and Fabric use the same file. Files made by the 1.16.5 version
 * can be reused. Everything runs on the server thread.
 */
final class Config {
    enum PeaceMode { WORLD, LOCAL }

    /** One setting. Its type is the type of its default value: Boolean, Integer, an enum, or a list of texts. */
    static final class Value<T> {
        private final T initial;
        private final int min;
        private final int max;
        private final String comment;
        private T value;

        private Value(T initial, int min, int max, String comment) {
            this.value = this.initial = initial;
            this.min = min;
            this.max = max;
            this.comment = comment;
        }

        T get() {
            return value;
        }
    }

    /** Settings by name. A null value starts a section of the file. */
    private static final Map<String, Value<?>> VALUES = new LinkedHashMap<>();

    static final Value<Boolean> ENABLED = add("enabled", true,
        "Turns the whole mod on or off.");

    static { VALUES.put("[time]", null); }
    static final Value<Boolean> CHANGE_TIME = add("changeTime", true,
        "Changes the time of day after a player dies.");
    static final Value<Integer> TIME_OF_DAY = add("timeOfDay", 0, 0, 23999,
        "Time to set, within the current day. 0 = dawn, 6000 = noon, 12000 = sunset, 18000 = midnight.\n"
            + "If the player dies earlier in the day than this, time moves forward.");

    static { VALUES.put("[weather]", null); }
    static final Value<Boolean> CLEAR_RAIN = add("clearRain", true,
        "Stops the rain after a player dies. Without rain, a thunderstorm is not active either.");
    static final Value<Boolean> CLEAR_THUNDER = add("clearThunder", true,
        "Stops the thunder after a player dies. If clearRain is false, the rain continues.");

    static { VALUES.put("[difficulty]", null); }
    static final Value<Boolean> CHANGE_DIFFICULTY = add("changeDifficulty", true,
        "Gives a short time of peace after a player dies. See peaceMode.");
    static final Value<Difficulty> TEMPORARY_DIFFICULTY = add("temporaryDifficulty", Difficulty.PEACEFUL,
        "WORLD mode only: PEACEFUL, EASY or NORMAL. It is never raised: nothing changes if the world is already as easy.\n"
            + "Only PEACEFUL removes monsters.");
    static final Value<Integer> SECONDS = add("seconds", 3, 1, 3600,
        "How long it lasts, in seconds. Counted from the death in WORLD mode, from the respawn in LOCAL mode.");
    static final Value<PeaceMode> PEACE_MODE = add("peaceMode", PeaceMode.WORLD,
        "WORLD: lowers the difficulty of the whole world, for everyone.\n"
            + "LOCAL: keeps the difficulty, and removes monsters only around the place where the player respawns.\n"
            + "LOCAL never removes bosses, named monsters, tamed creatures or monsters that cannot despawn.");
    static final Value<Integer> LOCAL_RADIUS = add("localRadius", 48, 1, 128,
        "LOCAL mode only. Distance around the respawn place, in blocks.");
    static final Value<List<String>> NEVER_REMOVE = add("neverRemove", List.of(),
        "LOCAL mode only. Monsters that are never removed, written as \"mod:monster\". * replaces any text.\n"
            + "Example: [\"minecraft:enderman\", \"somemod:*\"]");

    static { VALUES.put("[commands]", null); }
    static final Value<List<String>> ON_DEATH = add("onDeath", List.of(),
        "Commands to run when a player dies, in order, with full server permissions.\n"
            + "@s is the player, and ~ ~ ~ is where they died.\n"
            + "Example: [\"title @a actionbar {\\\"selector\\\":\\\"@s\\\"}\", \"function mypack:death\"]");
    static final Value<List<String>> ON_RESPAWN = add("onRespawn", List.of(),
        "Commands to run when the player respawns. ~ ~ ~ is where they respawn.\n"
            + "Example: [\"effect give @s minecraft:resistance 10 1\"]");

    private static Path file;
    /** Date of the file when it was last read or written. */
    private static FileTime read;

    private Config() {}

    private static <T> Value<T> add(String name, T initial, String comment) {
        return add(name, initial, 0, 0, comment);
    }

    private static <T> Value<T> add(String name, T initial, int min, int max, String comment) {
        Value<T> value = new Value<>(initial, min, max, comment);
        VALUES.put(name, value);
        return value;
    }

    /** Called when a world starts. */
    static void start(Path directory) {
        file = directory.resolve("dawn-after-death.toml");
        read = null;
        reset();
        if (Files.exists(file)) reload();
        else create();
    }

    private static void reset() {
        for (Value<?> value : VALUES.values()) if (value != null) reset(value);
    }

    private static <T> void reset(Value<T> value) {
        value.value = value.initial;
    }

    /** Reads the file again if it changed. Missing or wrong settings use their default value, as after a restart. */
    static void reload() {
        try {
            if (!Files.exists(file)) return;
            FileTime date = Files.getLastModifiedTime(file);
            if (date.equals(read)) return;
            String text = new String(Files.readAllBytes(file), StandardCharsets.UTF_8);
            if (text.trim().isEmpty()) return; // an editor may be writing it
            read = date;
            reset();
            StringBuilder pending = new StringBuilder();
            for (String line : text.split("\\R")) {
                pending.append(clean(line)).append(' ');
                // A list can be written on several lines.
                if (open(pending)) continue;
                apply(pending.toString().trim());
                pending.setLength(0);
            }
            if (!pending.toString().trim().isEmpty()) apply(pending.toString().trim());
        } catch (IOException error) {
            Dawn.LOG.error("[Dawn After Death] Could not read the config file", error);
        }
    }

    /** Removes the comment at the end of a line, but not a # inside a text. */
    private static String clean(String line) {
        char quote = 0;
        for (int i = 0; i < line.length(); i++) {
            char c = line.charAt(i);
            if (quote == '"' && c == '\\') i++;
            else if (quote != 0) quote = c == quote ? 0 : quote;
            else if (c == '"' || c == '\'') quote = c;
            else if (c == '#') return line.substring(0, i);
        }
        return line;
    }

    /** True if this is a setting with a list that is not closed yet. */
    private static boolean open(CharSequence line) {
        String text = line.toString();
        int equals = text.indexOf('=');
        if (equals < 0 || !text.substring(equals + 1).trim().startsWith("[")) return false;
        char quote = 0;
        for (int i = equals; i < text.length(); i++) {
            char c = text.charAt(i);
            if (quote == '"' && c == '\\') i++;
            else if (quote != 0) quote = c == quote ? 0 : quote;
            else if (c == '"' || c == '\'') quote = c;
            else if (c == ']') return false;
        }
        return true;
    }

    private static void apply(String line) {
        int equals = line.indexOf('=');
        if (equals < 0) return;
        Value<?> value = VALUES.get(line.substring(0, equals).trim());
        if (value == null) return;
        try {
            set(value, line.substring(equals + 1).trim());
        } catch (IllegalArgumentException error) {
            Dawn.LOG.warn("[Dawn After Death] Wrong setting in the config file, default value used: {}", line);
        }
    }

    @SuppressWarnings("unchecked")
    private static <T> void set(Value<T> value, String text) {
        value.value = (T) parse(value, text);
    }

    private static Object parse(Value<?> value, String text) {
        Object initial = value.initial;
        if (initial instanceof Boolean) {
            if (!text.equals("true") && !text.equals("false")) throw new IllegalArgumentException(text);
            return text.equals("true");
        }
        if (initial instanceof Integer) {
            int number = Integer.parseInt(text);
            if (number < value.min || number > value.max) throw new IllegalArgumentException(text);
            return number;
        }
        if (initial instanceof Difficulty) {
            Difficulty difficulty = Difficulty.valueOf(single(text));
            if (difficulty == Difficulty.HARD) throw new IllegalArgumentException(text);
            return difficulty;
        }
        if (initial instanceof PeaceMode) return PeaceMode.valueOf(single(text));
        if (!text.startsWith("[") || !text.endsWith("]")) throw new IllegalArgumentException(text);
        return texts(text.substring(1, text.length() - 1));
    }

    private static String single(String text) {
        List<String> texts = texts(text);
        if (texts.size() != 1) throw new IllegalArgumentException(text);
        return texts.get(0).toUpperCase(java.util.Locale.ROOT);
    }

    /** Reads "texts", 'texts' separated by commas. */
    private static List<String> texts(String line) {
        List<String> texts = new ArrayList<>();
        boolean separated = true;
        for (int i = 0; i < line.length(); i++) {
            char quote = line.charAt(i);
            if (Character.isWhitespace(quote)) continue;
            if (quote == ',' && !separated) {
                separated = true;
                continue;
            }
            if (quote != '"' && quote != '\'' || !separated) throw new IllegalArgumentException(line);
            separated = false;
            StringBuilder text = new StringBuilder();
            while (true) {
                if (++i >= line.length()) throw new IllegalArgumentException(line);
                char c = line.charAt(i);
                if (c == quote) break;
                if (c == '\\' && quote == '"') {
                    if (++i >= line.length()) throw new IllegalArgumentException(line);
                    c = line.charAt(i);
                    if (c == 'n') c = '\n';
                    else if (c == 't') c = '\t';
                    else if (c != '"' && c != '\\') throw new IllegalArgumentException(line);
                }
                text.append(c);
            }
            if (!text.toString().trim().isEmpty()) texts.add(text.toString());
        }
        return List.copyOf(texts);
    }

    /** Writes a new file with the default values. An existing file is never changed. */
    private static void create() {
        StringBuilder text = new StringBuilder("# Changes are used a few seconds after the file is saved.\n\n");
        VALUES.forEach((name, value) -> {
            if (value == null) {
                text.append(name).append("\n\n");
                return;
            }
            text.append("# ").append(value.comment.replace("\n", "\n# ")).append('\n');
            if (value.initial instanceof Integer) {
                text.append("# From ").append(value.min).append(" to ").append(value.max).append('\n');
            }
            text.append(name).append(" = ")
                .append(value.initial instanceof Enum<?> e ? '"' + e.name() + '"' : value.initial.toString())
                .append("\n\n");
        });
        try {
            Files.createDirectories(file.getParent());
            Path temporary = file.resolveSibling("dawn-after-death.tmp");
            Files.write(temporary, text.toString().getBytes(StandardCharsets.UTF_8));
            Files.move(temporary, file, StandardCopyOption.REPLACE_EXISTING);
            read = Files.getLastModifiedTime(file);
        } catch (IOException error) {
            Dawn.LOG.error("[Dawn After Death] Could not create the config file", error);
        }
    }
}
