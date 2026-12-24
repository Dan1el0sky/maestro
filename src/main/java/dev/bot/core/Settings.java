package dev.bot.core;

import java.io.IOException;
import java.io.Reader;
import java.io.Writer;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.TreeSet;
import java.util.Set;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Properties;

/** The options behind @settings, saved to a small file so they survive closing the game. */
public final class Settings {
    /** Every setting with the values it accepts. The first value is the default. */
    public static final Map<String, List<String>> OPTIONS = options();

    private static Map<String, List<String>> options() {
        Map<String, List<String>> options = new LinkedHashMap<>();
        // follow: faces where it walks and looks at the blocks it works on; blocks: only the latter
        options.put("camera", List.of("follow", "blocks", "free"));
        // whether to take back its own crafting table or furnace every time, or only when going far
        options.put("grab", List.of("always", "far"));
        // what to throw away of the things it picks up; see @throwlist
        options.put("throw", List.of("smart", "all", "custom", "off"));
        return options;
    }

    private final Path file;
    private final Properties values = new Properties();

    public Settings(Path file) {
        this.file = file;
        if (Files.exists(file)) {
            try (Reader in = Files.newBufferedReader(file)) {
                values.load(in);
            } catch (IOException | IllegalArgumentException e) {
                values.clear(); // a damaged file means starting from the defaults
            }
        }
    }

    public String get(String name) {
        List<String> allowed = OPTIONS.get(name);
        String value = values.getProperty(name);
        return value != null && allowed.contains(value) ? value : allowed.get(0);
    }

    /** @return false if there is no such setting or it does not take that value */
    public boolean set(String name, String value) throws IOException {
        if (!OPTIONS.containsKey(name) || !OPTIONS.get(name).contains(value)) {
            return false;
        }
        values.setProperty(name, value);
        save();
        return true;
    }

    /** The items named with @throwlist. */
    public Set<String> throwList() {
        Set<String> list = new TreeSet<>(Arrays.asList(values.getProperty("throwlist", "").split(",")));
        list.remove("");
        return list;
    }

    public void setThrowList(Set<String> list) throws IOException {
        values.setProperty("throwlist", String.join(",", list));
        save();
    }

    private void save() throws IOException {
        Files.createDirectories(file.toAbsolutePath().getParent());
        try (Writer out = Files.newBufferedWriter(file)) {
            values.store(out, "Changed with @settings and @throwlist");
        }
    }
}
