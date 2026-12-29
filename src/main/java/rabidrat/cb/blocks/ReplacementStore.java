package rabidrat.cb.blocks;

import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.state.BlockState;
import org.jspecify.annotations.Nullable;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * The stored cosmetic blocks of the active config, and the set, remove, clear and list edits, ported from
 * cosmetic-blocks (cosmetic/ReplacementStore.kt). Stored as cosmetic-blocks stores them: dimension id
 * ({@code minecraft:overworld}) to {@code "x,y,z"} to entry. Inside a scanned dungeon room every edit goes to
 * {@link RoomStore} instead. Main thread only.
 */
public final class ReplacementStore {
    private ReplacementStore() {}

    static final Map<String, Map<String, String>> replacements = new LinkedHashMap<>();

    static String key(int x, int y, int z) {
        return x + "," + y + "," + z;
    }

    /** {@code "x,y,z"} as three numbers, or null when it isn't one. */
    static int @Nullable [] parseKey(String key) {
        String[] parts = key.split(",");
        if (parts.length != 3) return null;
        try {
            return new int[] {Integer.parseInt(parts[0].trim()), Integer.parseInt(parts[1].trim()), Integer.parseInt(parts[2].trim())};
        } catch (NumberFormatException e) {
            return null;
        }
    }

    /** The world's dimension id, the outer key of the store, or null without a world. */
    static @Nullable String dimension() {
        ClientLevel level = Minecraft.getInstance().level;
        return level == null ? null : level.dimension().identifier().toString();
    }

    static @Nullable Map<String, String> currentDimensionEntries() {
        String dim = dimension();
        return dim == null ? null : replacements.get(dim);
    }

    static Map<String, String> dimensionMap(String dim) {
        return replacements.computeIfAbsent(dim, k -> new LinkedHashMap<>());
    }

    /** Stores {@code blockId} (an id, with properties or not) at {@code pos}, with the brush's shape if it has one. */
    static void set(BlockPos pos, String blockId, boolean phantom) {
        RoomStore.ActiveRoom room = RoomStore.current();
        String normalized = BlockStateCodec.normalizeId(blockId);
        if (room != null) {
            RoomStore.set(pos, normalized, phantom, room);
            return;
        }
        String dim = dimension();
        if (dim == null) return;
        String stored = EditMode.currentShape() == null ? normalized : normalized + "|shape=" + EditMode.currentShape();
        String raw = phantom ? "!" + stored : stored;
        dimensionMap(dim).put(key(pos.getX(), pos.getY(), pos.getZ()), raw);
        ReplacementCache.applyEntry(pos.getX(), pos.getY(), pos.getZ(), raw);
        DirtySections.markDirty(pos);
        CosmeticSaves.scheduleSave();
    }

    /** Stores an exact state at {@code pos} (a placement's facing and half, a picked block's every property). */
    static void setState(BlockPos pos, BlockState state, boolean phantom) {
        RoomStore.ActiveRoom room = RoomStore.current();
        if (room != null) {
            RoomStore.setState(pos, state, phantom, room);
            return;
        }
        String dim = dimension();
        if (dim == null) return;
        String serialized = BlockStateCodec.serialize(state);
        dimensionMap(dim).put(key(pos.getX(), pos.getY(), pos.getZ()), phantom ? "!" + serialized : serialized);
        ReplacementCache.applyState(pos.getX(), pos.getY(), pos.getZ(), state, phantom);
        DirtySections.markDirty(pos);
        CosmeticSaves.scheduleSave();
    }

    static boolean remove(BlockPos pos) {
        RoomStore.ActiveRoom room = RoomStore.current();
        if (room != null) return RoomStore.remove(pos, room);
        String dim = dimension();
        Map<String, String> map = dim == null ? null : replacements.get(dim);
        if (map == null || map.remove(key(pos.getX(), pos.getY(), pos.getZ())) == null) return false;
        if (map.isEmpty()) replacements.remove(dim);
        ReplacementCache.clear(pos.getX(), pos.getY(), pos.getZ());
        DirtySections.markDirtyNow(pos);
        CosmeticSaves.scheduleSave();
        return true;
    }

    /** Clears the current dimension (or, in a dungeon room, the room); returns how many entries went. */
    static int clearDimension() {
        RoomStore.ActiveRoom room = RoomStore.current();
        if (room != null) return RoomStore.clearRoom(room.name());
        String dim = dimension();
        Map<String, String> map = dim == null ? null : replacements.remove(dim);
        if (map == null) return 0;
        markEntriesDirty(map);
        // Rebuilt, not wiped: the current room's blocks are not part of this map.
        ReplacementCache.rebuild();
        CosmeticSaves.save();
        return map.size();
    }

    static int clearAll() {
        int count = 0;
        for (Map<String, String> map : replacements.values()) {
            count += map.size();
            markEntriesDirty(map);
        }
        replacements.clear();
        ReplacementCache.rebuild();
        CosmeticSaves.save();
        return count;
    }

    private static void markEntriesDirty(Map<String, String> map) {
        for (String key : map.keySet()) {
            int[] xyz = parseKey(key);
            if (xyz != null) DirtySections.markDirty(new BlockPos(xyz[0], xyz[1], xyz[2]));
        }
    }

    static List<String> list() {
        RoomStore.ActiveRoom room = RoomStore.current();
        List<String> out = new ArrayList<>();
        if (room != null) {
            Map<String, String> map = RoomStore.roomBlocks.get(room.name());
            if (map != null) map.forEach((pos, block) -> out.add("[" + room.name() + "] " + pos + " -> " + shortName(block)));
            return out;
        }
        Map<String, String> map = currentDimensionEntries();
        if (map != null) map.forEach((pos, block) -> out.add(pos + " -> " + shortName(block)));
        return out;
    }

    private static String shortName(String raw) {
        String clean = raw.startsWith("!") ? raw.substring(1) : raw;
        return clean.startsWith("minecraft:") ? clean.substring("minecraft:".length()) : clean;
    }

    public static int count() {
        RoomStore.ActiveRoom room = RoomStore.current();
        if (room != null) return RoomStore.blockCount(room.name());
        Map<String, String> map = currentDimensionEntries();
        return map == null ? 0 : map.size();
    }

    /** Puts a position back as the absolute store has it (a room entry over it was taken out). */
    static void restoreFromStore(int x, int y, int z) {
        Map<String, String> map = currentDimensionEntries();
        String raw = map == null ? null : map.get(key(x, y, z));
        if (raw != null) ReplacementCache.applyEntry(x, y, z, raw);
        else ReplacementCache.clear(x, y, z);
    }

    static Map<String, Map<String, String>> snapshot() {
        Map<String, Map<String, String>> copy = new LinkedHashMap<>();
        for (Map.Entry<String, Map<String, String>> dim : replacements.entrySet()) copy.put(dim.getKey(), new LinkedHashMap<>(dim.getValue()));
        return copy;
    }
}
