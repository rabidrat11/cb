package rabidrat.cb.blocks;

import com.google.gson.JsonElement;
import com.google.gson.JsonParser;
import com.google.gson.stream.JsonWriter;
import rabidrat.cb.Cb;
import net.fabricmc.loader.api.FabricLoader;
import org.jspecify.annotations.Nullable;

import java.io.IOException;
import java.io.OutputStream;
import java.io.Writer;
import java.nio.charset.StandardCharsets;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.DirectoryStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

/**
 * Where cosmetic blocks live on disk and how, ported from cosmetic-blocks (NestedStringMapFile.kt, AtomicFiles.kt,
 * ConfigBackup.kt). The files are cosmetic-blocks' own formats, under {@code config/cb/}:
 * <ul>
 *   <li>{@code configs/<name>.json}: a saved layout, dimension to {@code "x,y,z"} to entry (cosmetic-blocks'
 *       {@code config/cb/cb/<name>.json});</li>
 *   <li>{@code rooms.json}: room name to relative {@code "x,y,z"} to entry ({@code config/cb/cb_rooms.json});</li>
 *   <li>{@code favorites.txt}: one block id a line ({@code config/cb/cb_favorites.txt});</li>
 *   <li>{@code backups/}: zips of the configs folder.</li>
 * </ul>
 * Every write goes through a {@code .tmp} file that replaces the old one in one move, so a crash mid-write never
 * leaves half a file; a read falls back to a {@code .tmp} left behind.
 */
public final class CosmeticFiles {
    private CosmeticFiles() {}

    static final Path CONFIGS = Cb.FOLDER.resolve("configs");
    static final Path ROOMS = Cb.FOLDER.resolve("rooms.json");
    static final Path FAVORITES = Cb.FOLDER.resolve("favorites.txt");
    private static final Path BACKUPS = Cb.FOLDER.resolve("backups");
    /** cosmetic-blocks' own folder in this game directory, the source of {@link #importFromCb}. */
    private static final Path CB_DIR = FabricLoader.getInstance().getConfigDir().resolve("cb");

    private static final String FORBIDDEN_NAME_CHARS = "/\\:<>\"|?*";

    /** Whether {@code name} can be a config's file name: not blank, no path separators or characters Windows forbids. */
    public static boolean isValidName(String name) {
        if (name.isBlank() || !name.equals(name.trim())) return false;
        for (char c : name.toCharArray()) {
            if (c < 32 || FORBIDDEN_NAME_CHARS.indexOf(c) >= 0) return false;
        }
        return true;
    }

    /** Config {@code name}'s file; a name that could leave the folder falls back to {@code default}. */
    static Path configFile(String name) {
        return CONFIGS.resolve((isValidName(name) ? name : "default") + ".json");
    }

    static List<String> configNames() {
        List<String> names = new ArrayList<>();
        if (Files.isDirectory(CONFIGS)) {
            try (DirectoryStream<Path> files = Files.newDirectoryStream(CONFIGS, "*.json")) {
                for (Path file : files) {
                    String name = file.getFileName().toString();
                    names.add(name.substring(0, name.length() - ".json".length()));
                }
            } catch (IOException e) {
                Cb.LOGGER.warn("Could not list cosmetic configs", e);
            }
        }
        if (!names.contains("default")) names.add("default");
        names.sort(null);
        return names;
    }

    // ==================== Nested string maps ====================

    /** Streams {@code data} to {@code file} through a temporary file. Throws on failure; the old file is then untouched. */
    static void writeNested(Path file, Map<String, Map<String, String>> data) throws IOException {
        write(file, writer -> {
            JsonWriter json = new JsonWriter(writer);
            // Indented, so the file stays editable by hand, as cosmetic-blocks wrote it.
            json.setIndent("  ");
            json.beginObject();
            for (Map.Entry<String, Map<String, String>> outer : data.entrySet()) {
                json.name(outer.getKey()).beginObject();
                for (Map.Entry<String, String> inner : outer.getValue().entrySet()) json.name(inner.getKey()).value(inner.getValue());
                json.endObject();
            }
            json.endObject();
            json.flush();
        });
    }

    /**
     * {@code file}, or the {@code .tmp} an interrupted write left, as a map; null when neither holds one. A partly
     * broken file is refused whole, never half loaded.
     */
    static @Nullable Map<String, Map<String, String>> readNested(Path file) {
        Map<String, Map<String, String>> main = readOne(file);
        return main != null ? main : readOne(temp(file));
    }

    private static @Nullable Map<String, Map<String, String>> readOne(Path file) {
        if (!Files.exists(file)) return null;
        try {
            String text = Files.readString(file, StandardCharsets.UTF_8);
            if (text.isBlank()) return null;
            Map<String, Map<String, String>> out = new LinkedHashMap<>();
            for (Map.Entry<String, JsonElement> outer : JsonParser.parseString(text).getAsJsonObject().entrySet()) {
                Map<String, String> map = new LinkedHashMap<>();
                for (Map.Entry<String, JsonElement> inner : outer.getValue().getAsJsonObject().entrySet()) map.put(inner.getKey(), inner.getValue().getAsString());
                out.put(outer.getKey(), map);
            }
            return out;
        } catch (IOException | RuntimeException e) {
            Cb.LOGGER.warn("Could not read cosmetic blocks from {}", file, e);
            return null;
        }
    }

    static void writeText(Path file, String text) throws IOException {
        write(file, writer -> writer.write(text));
    }

    static List<String> readLines(Path file) {
        if (!Files.exists(file)) return List.of();
        try {
            return Files.readAllLines(file, StandardCharsets.UTF_8).stream().map(String::trim).filter(line -> !line.isEmpty()).toList();
        } catch (IOException e) {
            Cb.LOGGER.warn("Could not read {}", file, e);
            return List.of();
        }
    }

    @FunctionalInterface
    private interface Body {
        void write(Writer writer) throws IOException;
    }

    private static Path temp(Path file) {
        return file.resolveSibling(file.getFileName() + ".tmp");
    }

    private static void write(Path file, Body body) throws IOException {
        Files.createDirectories(file.getParent());
        Path temp = temp(file);
        try (Writer writer = Files.newBufferedWriter(temp, StandardCharsets.UTF_8)) {
            body.write(writer);
        }
        try {
            Files.move(temp, file, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
        } catch (AtomicMoveNotSupportedException e) {
            Files.move(temp, file, StandardCopyOption.REPLACE_EXISTING);
        }
    }

    // ==================== Backup and import ====================

    /** Zips every config into {@code backups/}; returns what happened, for chat. */
    public static String backup() {
        List<String> names = configNames().stream().filter(name -> Files.exists(configFile(name))).toList();
        if (names.isEmpty()) return "no configs to back up";
        String stamp = LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyy-MM-dd_HH-mm-ss"));
        Path zip = BACKUPS.resolve("cosmetic_backup_" + stamp + ".zip");
        try {
            Files.createDirectories(BACKUPS);
            try (OutputStream out = Files.newOutputStream(zip); ZipOutputStream zos = new ZipOutputStream(out)) {
                for (String name : names) {
                    zos.putNextEntry(new ZipEntry(name + ".json"));
                    Files.copy(configFile(name), zos);
                    zos.closeEntry();
                }
            }
            return "backup saved: " + zip.getFileName() + " (" + names.size() + " configs)";
        } catch (IOException e) {
            Cb.LOGGER.warn("Cosmetic backup failed", e);
            return "backup failed: " + e.getMessage();
        }
    }

    /** What {@link #importFromCb} found and took. */
    record Imported(int configs, int skippedConfigs, int rooms, int favorites) {}

    /**
     * Copies cosmetic-blocks' saves from this game directory's {@code config/cb/}: every config not already here by
     * that name (its old single {@code cfme.json} as {@code default} if there is none), the rooms cb has no
     * blocks for yet, and the favourites it lacks. cosmetic-blocks' files are only read. Null when there are none.
     */
    static @Nullable Imported importFromCb(Map<String, Map<String, String>> rooms, List<String> favorites) throws IOException {
        if (!Files.isDirectory(CB_DIR)) return null;
        int configs = 0, skipped = 0, roomCount = 0, favoriteCount = 0;
        Files.createDirectories(CONFIGS);
        Path cbConfigs = CB_DIR.resolve("cb");
        if (Files.isDirectory(cbConfigs)) {
            try (DirectoryStream<Path> files = Files.newDirectoryStream(cbConfigs, "*.json")) {
                for (Path file : files) {
                    Path target = CONFIGS.resolve(file.getFileName().toString());
                    if (Files.exists(target)) {
                        skipped++;
                        continue;
                    }
                    if (readNested(file) == null) continue;
                    Files.copy(file, target);
                    configs++;
                }
            }
        }
        Path oldSingle = CB_DIR.resolve("cfme.json");
        if (Files.exists(oldSingle) && !Files.exists(configFile("default")) && readNested(oldSingle) != null) {
            Files.copy(oldSingle, configFile("default"));
            configs++;
        }
        Map<String, Map<String, String>> cbRooms = readNested(CB_DIR.resolve("cb_rooms.json"));
        if (cbRooms != null) {
            for (Map.Entry<String, Map<String, String>> room : cbRooms.entrySet()) {
                if (rooms.containsKey(room.getKey())) continue;
                rooms.put(room.getKey(), room.getValue());
                roomCount++;
            }
        }
        for (String id : readLines(CB_DIR.resolve("cb_favorites.txt"))) {
            if (favorites.contains(id)) continue;
            favorites.add(id);
            favoriteCount++;
        }
        return new Imported(configs, skipped, roomCount, favoriteCount);
    }
}
