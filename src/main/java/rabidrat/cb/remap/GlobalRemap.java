package rabidrat.cb.remap;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParseException;
import com.google.gson.JsonParser;
import rabidrat.cb.Cb;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import rabidrat.cb.util.SafeFiles;
import rabidrat.cb.util.Worlds;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.Property;
import org.jspecify.annotations.Nullable;

import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Global by-block-type remaps, ported from cosmetic-blocks (cosmetic/GlobalRemap.kt): every block of a source type is
 * drawn as a target block, or as one of several weighted targets picked per position, everywhere. Only the client's
 * picture changes; the world, collisions and everything sent to the server are untouched.
 *
 * <p>The editor (main thread) changes {@link #remaps}; {@link #rebuild} resolves them into an immutable lookup that
 * the chunk builders read from their worker threads through {@link #remapFor}, then has every section rebuilt.
 * Stored, exported and imported as cosmetic-blocks' JSON, so its exports and presets paste straight in:
 * {@code {"minecraft:stone": [{"id": "minecraft:blackstone", "weight": 3}, ...]}}.
 */
public final class GlobalRemap {
    private GlobalRemap() {}

    /** One weighted target of a remap, as stored. */
    public record Target(String id, int weight) {}

    /** The most a target's weight goes to. */
    public static final int MAX_WEIGHT = 999;

    private static final Path FILE = Cb.FOLDER.resolve("global_remaps.json");
    /** In a backup's name, to the millisecond: no backup is ever written over another. */
    private static final DateTimeFormatter STAMP = DateTimeFormatter.ofPattern("yyyy-MM-dd_HH-mm-ss-SSS");
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();

    /** Source block id to its targets, in the order they were added. Main thread only. */
    private static final Map<String, List<Target>> remaps = new LinkedHashMap<>();

    /**
     * A source's resolved targets: {@code states[i]} is picked for a position whose hash falls under
     * {@code cumWeights[i]}. {@code copyProperties[i]}: the target named no properties, so it takes the source's
     * shared ones (facing, axis, half...) and a rotated log stays rotated.
     */
    private record Resolved(BlockState[] states, int[] cumWeights, boolean[] copyProperties, int total) {}

    // Read by the chunk builders' worker threads: replaced whole, never changed in place.
    private static volatile Map<Block, Resolved> resolved = Map.of();
    private static volatile boolean active;
    private static volatile boolean keepShape;

    private static boolean rerenderPending;
    private static @Nullable List<String> allBlockIds;

    public static void register() {
        RemapShapes.init();
        load();
        RemapProfiles.load();
        // Edits rebuild at once; the sections are redrawn once per tick at most, however many edits came in it.
        ClientTickEvents.END_CLIENT_TICK.register(mc -> {
            if (!rerenderPending) return;
            rerenderPending = false;
            if (mc.level != null) mc.levelExtractor.allChanged();
        });
        Worlds.onChange(RemapShapes::clear);
    }

    // ==================== Lookups (any thread) ====================

    /** Whether the module is on and has at least one remap. */
    public static boolean active() {
        return active;
    }

    /** Whether remapped stairs, slabs, fences, walls and end portals (and their frames) keep their shape. */
    public static boolean keepShape() {
        return active && keepShape;
    }

    /**
     * What a block of {@code original}'s type at {@code (x, y, z)} is drawn as, or null when it isn't remapped. The
     * pick among weighted targets hashes the position, so it is stable from frame to frame. Thread-safe.
     */
    public static @Nullable BlockState remapFor(@Nullable BlockState original, int x, int y, int z) {
        if (!active || original == null || original.isAir()) return null;
        Resolved r = resolved.get(original.getBlock());
        if (r == null) return null;
        int index = 0;
        if (r.states.length > 1) {
            int hash = Math.floorMod((x * 73856093) ^ (y * 19349663) ^ (z * 83492791), r.total);
            while (index < r.cumWeights.length - 1 && hash >= r.cumWeights[index]) index++;
        }
        BlockState target = r.states[index];
        return r.copyProperties[index] ? copySharedProperties(original, target) : target;
    }

    /** {@link #remapFor} for block sounds and particles: what the block looks like, not what it is. */
    public static BlockState effectState(BlockPos pos, BlockState original) {
        BlockState remapped = remapFor(original, pos.getX(), pos.getY(), pos.getZ());
        return remapped != null ? remapped : original;
    }

    /** {@code to} with every property it shares with {@code from} set to {@code from}'s value. */
    static BlockState copySharedProperties(BlockState from, BlockState to) {
        BlockState result = to;
        for (Property<?> property : from.getProperties()) {
            if (result.hasProperty(property)) result = copy(from, result, property);
        }
        return result;
    }

    private static <T extends Comparable<T>> BlockState copy(BlockState from, BlockState to, Property<T> property) {
        return to.setValue(property, from.getValue(property));
    }

    // ==================== Resolution ====================

    /** Resolves {@link #remaps} into the lookup the renderers read and has every section redrawn. Main thread. */
    public static void rebuild() {
        Map<Block, Resolved> map = new HashMap<>();
        for (Map.Entry<String, List<Target>> entry : remaps.entrySet()) {
            BlockState source = resolveState(entry.getKey());
            if (source == null || source.isAir()) continue;
            List<BlockState> states = new ArrayList<>();
            List<Integer> cumulative = new ArrayList<>();
            List<Boolean> copy = new ArrayList<>();
            int running = 0;
            for (Target target : entry.getValue()) {
                BlockState state = resolveState(target.id());
                if (state == null || target.weight() <= 0) continue;
                running += target.weight();
                states.add(state);
                cumulative.add(running);
                copy.add(target.id().indexOf('[') < 0);
            }
            if (states.isEmpty()) continue;
            int[] cum = new int[cumulative.size()];
            boolean[] copies = new boolean[copy.size()];
            for (int i = 0; i < cum.length; i++) {
                cum[i] = cumulative.get(i);
                copies[i] = copy.get(i);
            }
            map.put(source.getBlock(), new Resolved(states.toArray(BlockState[]::new), cum, copies, running));
        }
        resolved = Map.copyOf(map);
        keepShape = BlockRemapsSettings.INSTANCE.keepShape.get();
        active = BlockRemapsSettings.INSTANCE.isEnabled() && !map.isEmpty();
        // Shapes recorded for the old set are stale; the redraw records the new set's.
        RemapShapes.clear();
        rerenderPending = true;
    }

    /**
     * A block id, or {@code id[property=value,...]}, as a state: the block's default state with the named properties
     * set. Null when the block doesn't exist.
     */
    public static @Nullable BlockState resolveState(String text) {
        try {
            String cleaned = normalizeId(text);
            int bracket = cleaned.indexOf('[');
            Identifier id = Identifier.tryParse(bracket < 0 ? cleaned : cleaned.substring(0, bracket));
            if (id == null) return null;
            Block block = BuiltInRegistries.BLOCK.getOptional(id).orElse(null);
            if (block == null) return null;
            BlockState state = block.defaultBlockState();
            if (bracket < 0) return state;
            String properties = cleaned.substring(bracket + 1, cleaned.endsWith("]") ? cleaned.length() - 1 : cleaned.length());
            for (String pair : properties.split(",")) {
                int eq = pair.indexOf('=');
                if (eq < 0) continue;
                Property<?> property = block.getStateDefinition().getProperty(pair.substring(0, eq).trim());
                if (property != null) state = withValue(state, property, pair.substring(eq + 1).trim());
            }
            return state;
        } catch (RuntimeException e) {
            return null;
        }
    }

    private static <T extends Comparable<T>> BlockState withValue(BlockState state, Property<T> property, String value) {
        return property.getValue(value).map(v -> state.setValue(property, v)).orElse(state);
    }

    /** Lower case, trimmed, {@code minecraft:} added when no namespace is given. */
    public static String normalizeId(String input) {
        String cleaned = input.trim().toLowerCase(Locale.ROOT).replace(' ', '_');
        int bracket = cleaned.indexOf('[');
        String head = bracket < 0 ? cleaned : cleaned.substring(0, bracket);
        return head.contains(":") ? cleaned : "minecraft:" + cleaned;
    }

    /** Every block id in the registry, sorted. Main thread. */
    public static List<String> allBlockIds() {
        if (allBlockIds == null) {
            List<String> ids = new ArrayList<>();
            for (Identifier id : BuiltInRegistries.BLOCK.keySet()) {
                if (!id.getPath().equals("air") && !id.getPath().endsWith("_air")) ids.add(id.toString());
            }
            ids.sort(null);
            allBlockIds = List.copyOf(ids);
        }
        return allBlockIds;
    }

    // ==================== Editor (main thread) ====================

    public static List<String> sources() {
        return List.copyOf(remaps.keySet());
    }

    public static List<Target> targetsOf(String source) {
        List<Target> targets = remaps.get(normalizeId(source));
        return targets == null ? List.of() : List.copyOf(targets);
    }

    /** Adds {@code target} to {@code source}'s targets, or raises its weight by one if it is there already. */
    public static void addTarget(String source, String target) {
        String src = normalizeId(source);
        String tgt = normalizeId(target);
        List<Target> list = remaps.computeIfAbsent(src, k -> new ArrayList<>());
        for (int i = 0; i < list.size(); i++) {
            if (list.get(i).id().equals(tgt)) {
                list.set(i, new Target(tgt, Math.min(list.get(i).weight() + 1, MAX_WEIGHT)));
                changed();
                return;
            }
        }
        list.add(new Target(tgt, 1));
        changed();
    }

    public static void setWeight(String source, int index, int weight) {
        List<Target> list = remaps.get(normalizeId(source));
        if (list == null || index < 0 || index >= list.size()) return;
        int clamped = Math.clamp(weight, 1, MAX_WEIGHT);
        if (list.get(index).weight() == clamped) return;
        list.set(index, new Target(list.get(index).id(), clamped));
        changed();
    }

    public static void removeTarget(String source, int index) {
        String key = normalizeId(source);
        List<Target> list = remaps.get(key);
        if (list == null || index < 0 || index >= list.size()) return;
        list.remove(index);
        if (list.isEmpty()) remaps.remove(key);
        changed();
    }

    public static void removeSource(String source) {
        if (remaps.remove(normalizeId(source)) != null) changed();
    }

    /** Removes every remap, keeping the old set in a backup file. */
    public static void clear() {
        if (remaps.isEmpty()) return;
        backup(toJson());
        remaps.clear();
        changed();
    }

    private static void changed() {
        rebuild();
        save();
    }

    // ==================== Profiles ====================

    /** The remaps in use, as stored: a fresh copy for {@link RemapProfiles} to put aside. */
    static JsonObject snapshot() {
        return toJson();
    }

    /**
     * Puts {@code json} (stored remaps, or null for none) in use in place of the remaps there now, which are not kept:
     * {@link RemapProfiles} has put them aside first.
     */
    static void replaceAll(@Nullable JsonElement json) {
        Map<String, List<Target>> parsed = json == null ? null : parse(json);
        remaps.clear();
        if (parsed != null) remaps.putAll(parsed);
        changed();
    }

    // ==================== Export / import ====================

    public static String exportJson() {
        return GSON.toJson(toJson());
    }

    /**
     * Puts the remaps in {@code json} in use, in a new profile when the active one has any, so an import replaces
     * nothing. Returns how many sources were read, or -1 when {@code json} has no remaps; then nothing changes.
     */
    public static int importJson(String json) {
        Map<String, List<Target>> parsed;
        try {
            parsed = parse(JsonParser.parseString(json));
        } catch (RuntimeException e) {
            return -1;
        }
        if (parsed == null || parsed.isEmpty()) return -1;
        if (!remaps.isEmpty()) RemapProfiles.store().create();
        remaps.putAll(parsed);
        changed();
        return parsed.size();
    }

    /**
     * The remaps in an export, dropping malformed entries (no id, a weight of 0 or less), or null when it isn't an
     * object of arrays at all.
     */
    private static @Nullable Map<String, List<Target>> parse(JsonElement root) {
        if (!root.isJsonObject()) return null;
        Map<String, List<Target>> out = new LinkedHashMap<>();
        for (Map.Entry<String, JsonElement> entry : root.getAsJsonObject().entrySet()) {
            if (entry.getKey().isBlank() || !entry.getValue().isJsonArray()) continue;
            List<Target> targets = new ArrayList<>();
            for (JsonElement element : entry.getValue().getAsJsonArray()) {
                if (!element.isJsonObject()) continue;
                JsonObject object = element.getAsJsonObject();
                JsonElement id = object.get("id");
                if (id == null || !id.isJsonPrimitive() || id.getAsString().isBlank()) continue;
                JsonElement weight = object.get("weight");
                int w = weight != null && weight.isJsonPrimitive() && weight.getAsJsonPrimitive().isNumber() ? weight.getAsInt() : 1;
                if (w <= 0) continue;
                targets.add(new Target(normalizeId(id.getAsString()), Math.min(w, MAX_WEIGHT)));
            }
            if (!targets.isEmpty()) out.put(normalizeId(entry.getKey()), targets);
        }
        return out;
    }

    private static JsonObject toJson() {
        JsonObject root = new JsonObject();
        for (Map.Entry<String, List<Target>> entry : remaps.entrySet()) {
            JsonArray targets = new JsonArray();
            for (Target target : entry.getValue()) {
                JsonObject object = new JsonObject();
                object.addProperty("id", target.id());
                object.addProperty("weight", target.weight());
                targets.add(object);
            }
            root.add(entry.getKey(), targets);
        }
        return root;
    }

    // ==================== Persistence ====================

    private static void load() {
        remaps.clear();
        try {
            if (Files.exists(FILE)) {
                Map<String, List<Target>> parsed = parse(JsonParser.parseString(Files.readString(FILE)));
                if (parsed == null) throw new JsonParseException("Not an object of remaps");
                remaps.putAll(parsed);
            }
        } catch (Exception e) {
            SafeFiles.keepBroken(FILE, e);
        }
        rebuild();
    }

    private static void save() {
        SafeFiles.write(FILE, exportJson());
    }

    /** Keeps remaps that are about to go for good in a file of their own, which Import takes back. */
    static void backup(@Nullable JsonElement json) {
        if (json == null || !json.isJsonObject() || json.getAsJsonObject().isEmpty()) return;
        SafeFiles.write(FILE.resolveSibling("global_remaps.backup-" + LocalDateTime.now().format(STAMP) + ".json"), GSON.toJson(json));
    }

}
