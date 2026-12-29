package rabidrat.cb.blocks;

import rabidrat.cb.dungeon.Dungeon;
import rabidrat.cb.dungeon.Room;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.state.BlockState;
import org.jspecify.annotations.Nullable;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Cosmetic blocks kept per dungeon room, ported from cosmetic-blocks (cosmetic/RoomStore.kt). Inside a room cb's
 * dungeon scan has placed (its name, clay block and rotation known), blocks are stored relative to the room's clay
 * block in the room's north-facing frame, so the same room draws them again in every run, however it is turned. The
 * relative positions are worked out exactly as cosmetic-blocks' own room scanner did (both are Odin's), so its
 * {@code cb_rooms.json} reads as it is.
 *
 * <p>Only the room the player is in is ever in {@link ReplacementCache}; its positions are tracked so they can be taken
 * out again when the player moves on. Main thread only.
 */
final class RoomStore {
    private RoomStore() {}

    /** A placed room as storage sees it: stored by name, relative to its clay block (y ignored), turned by its rotation. */
    record ActiveRoom(String name, BlockPos corner, Room.Rotation rotation) {}

    /** Room name to relative "x,y,z" to stored entry, in north-facing frame. */
    static final Map<String, Map<String, String>> roomBlocks = new LinkedHashMap<>();

    /** One stored room entry, parsed once, so entering a room only turns and caches. */
    private record Resolved(BlockPos relative, BlockState state, boolean phantom, @Nullable BlockState texture) {}

    private static final Map<String, List<Resolved>> resolved = new HashMap<>();
    /** The positions in {@link ReplacementCache} that came from the cached room. */
    private static final Set<Long> cachedKeys = ConcurrentHashMap.newKeySet();
    private static @Nullable String cachedRoom;
    /**
     * The room last scanned. As in cosmetic-blocks it stays while the player walks out into a corridor, until another
     * room is found, the dungeon is left or Room Scanning is turned off.
     */
    private static @Nullable ActiveRoom scanned;

    /** The room edits are stored in, or null for absolute world positions. */
    static @Nullable ActiveRoom current() {
        return CosmeticBlocksSettings.INSTANCE.roomScanning.get() && CosmeticBlocks.inDungeon() ? scanned : null;
    }

    static @Nullable ActiveRoom scanned() {
        return scanned;
    }

    /** Per tick in a dungeon: follows the room the player stands in. */
    static void tick() {
        Room room = Dungeon.currentRoom();
        BlockPos corner = room == null ? null : room.corner();
        if (corner == null) return;
        ActiveRoom now = new ActiveRoom(room.name(), corner, room.rotation());
        if (now.equals(scanned)) return;
        scanned = now;
        onRoomChanged(now);
    }

    /** Forgets the scanned room and takes its blocks out of the caches (dungeon left, scanning off, world left). */
    static void unload() {
        scanned = null;
        if (!cachedKeys.isEmpty() || cachedRoom != null) evictCachedRoom();
    }

    // ==================== Storage ====================

    static void load(Map<String, Map<String, String>> data) {
        roomBlocks.clear();
        roomBlocks.putAll(data);
        resolveAll();
    }

    static Map<String, Map<String, String>> snapshot() {
        Map<String, Map<String, String>> copy = new LinkedHashMap<>();
        for (Map.Entry<String, Map<String, String>> room : roomBlocks.entrySet()) copy.put(room.getKey(), new LinkedHashMap<>(room.getValue()));
        return copy;
    }

    static void resolveAll() {
        resolved.clear();
        for (String name : roomBlocks.keySet()) resolveRoom(name);
    }

    /** Parses a room's stored entries once, after it is loaded or edited. */
    static void resolveRoom(String name) {
        Map<String, String> raw = roomBlocks.get(name);
        if (raw == null || raw.isEmpty()) {
            resolved.remove(name);
            return;
        }
        List<Resolved> list = new ArrayList<>(raw.size());
        for (Map.Entry<String, String> entry : raw.entrySet()) {
            int[] xyz = ReplacementStore.parseKey(entry.getKey());
            if (xyz == null) continue;
            BlockPos relative = new BlockPos(xyz[0], xyz[1], xyz[2]);
            String value = entry.getValue();
            boolean phantom = value.startsWith("!");
            String clean = phantom ? value.substring(1) : value;
            int shapeAt = clean.indexOf("|shape=");
            if (shapeAt >= 0) {
                BlockState shape = BlockStateCodec.shapeState(clean.substring(shapeAt + "|shape=".length()));
                BlockState texture = BlockStateCodec.resolve(clean.substring(0, shapeAt));
                if (shape != null && texture != null) list.add(new Resolved(relative, shape, phantom, texture));
            } else {
                BlockState state = BlockStateCodec.resolve(clean);
                if (state != null) list.add(new Resolved(relative, state, phantom, null));
            }
        }
        resolved.put(name, list);
    }

    // ==================== The cached room ====================

    /** Takes the cached room's entries out, puts back any absolute entry they covered, and returns the sections to redraw. */
    private static Set<Long> evictCachedEntries() {
        Set<Long> sections = new HashSet<>();
        for (long key : cachedKeys) {
            int x = BlockPos.getX(key), y = BlockPos.getY(key), z = BlockPos.getZ(key);
            sections.add(DirtySections.sectionKey(x, y, z));
            ReplacementStore.restoreFromStore(x, y, z);
        }
        cachedKeys.clear();
        return sections;
    }

    static void evictCachedRoom() {
        DirtySections.queue(evictCachedEntries());
        cachedRoom = null;
    }

    /** After {@link ReplacementCache#rebuild}: puts the current room's blocks back. */
    static void refreshCachedRoom() {
        onRoomChanged(current());
    }

    /**
     * The player entered another room: the old room's blocks leave the caches at once (so none is drawn where it
     * doesn't belong), the new room's go in, turned to the room, and their sections are queued to be redrawn.
     */
    static void onRoomChanged(@Nullable ActiveRoom room) {
        Set<Long> sections = evictCachedEntries();
        if (room != null && current() != null) {
            List<Resolved> entries = resolved.get(room.name());
            if (entries != null) {
                for (Resolved entry : entries) {
                    BlockPos world = toWorld(entry.relative(), room);
                    long packed = world.asLong();
                    if (entry.texture() != null) {
                        ReplacementCache.applyShaped(packed, entry.state(), BlockStateCodec.rotateFromNorth(entry.texture(), room.rotation()), entry.phantom());
                    } else {
                        ReplacementCache.applyState(world.getX(), world.getY(), world.getZ(),
                            BlockStateCodec.rotateFromNorth(entry.state(), room.rotation()), entry.phantom());
                    }
                    cachedKeys.add(packed);
                    sections.add(DirtySections.sectionKey(world.getX(), world.getY(), world.getZ()));
                }
            }
            cachedRoom = room.name();
        } else {
            cachedRoom = null;
        }
        DirtySections.queue(sections);
    }

    private static BlockPos toWorld(BlockPos relative, ActiveRoom room) {
        return Room.fromNorth(relative, room.rotation()).offset(room.corner());
    }

    private static String relativeKey(BlockPos pos, ActiveRoom room) {
        BlockPos relative = Room.toNorth(pos.subtract(room.corner()), room.rotation());
        return ReplacementStore.key(relative.getX(), relative.getY(), relative.getZ());
    }

    // ==================== Edits ====================

    static void set(BlockPos pos, String blockId, boolean phantom, ActiveRoom room) {
        setRaw(pos, blockId, phantom, room);
        resolveRoom(room.name());
        CosmeticSaves.scheduleRoomSave();
    }

    /**
     * One room write without the re-parse and save, for bulk edits that do both once at the end. {@code blockId} faces
     * the world; it is stored turned to the room's north.
     */
    static void setRaw(BlockPos pos, String blockId, boolean phantom, ActiveRoom room) {
        String shape = EditMode.currentShape() == null ? "" : "|shape=" + EditMode.currentShape();
        String prefix = phantom ? "!" : "";
        roomBlocks.computeIfAbsent(room.name(), k -> new LinkedHashMap<>())
            .put(relativeKey(pos, room), prefix + BlockStateCodec.rotateToNorth(blockId, room.rotation()) + shape);
        ReplacementCache.applyEntry(pos.getX(), pos.getY(), pos.getZ(), prefix + blockId + shape);
        cachedKeys.add(pos.asLong());
        DirtySections.markDirty(pos);
    }

    static void setState(BlockPos pos, BlockState state, boolean phantom, ActiveRoom room) {
        String stored = BlockStateCodec.rotateToNorth(BlockStateCodec.serialize(state), room.rotation());
        roomBlocks.computeIfAbsent(room.name(), k -> new LinkedHashMap<>()).put(relativeKey(pos, room), phantom ? "!" + stored : stored);
        ReplacementCache.applyState(pos.getX(), pos.getY(), pos.getZ(), state, phantom);
        cachedKeys.add(pos.asLong());
        DirtySections.markDirty(pos);
        resolveRoom(room.name());
        CosmeticSaves.scheduleRoomSave();
    }

    static boolean remove(BlockPos pos, ActiveRoom room) {
        Map<String, String> map = roomBlocks.get(room.name());
        if (map == null || map.remove(relativeKey(pos, room)) == null) return false;
        if (map.isEmpty()) roomBlocks.remove(room.name());
        cachedKeys.remove(pos.asLong());
        ReplacementStore.restoreFromStore(pos.getX(), pos.getY(), pos.getZ());
        DirtySections.markDirtyNow(pos);
        resolveRoom(room.name());
        CosmeticSaves.scheduleRoomSave();
        return true;
    }

    /** The stored entry at a world position of {@code room}, or null. */
    static @Nullable String rawAt(BlockPos pos, ActiveRoom room) {
        Map<String, String> map = roomBlocks.get(room.name());
        return map == null ? null : map.get(relativeKey(pos, room));
    }

    static String relativeKeyOf(BlockPos pos, ActiveRoom room) {
        return relativeKey(pos, room);
    }

    /** Undoes a bulk edit in a room: {@code snapshot} is relative key to the entry before (null: there was none). */
    static void restore(Map<String, String> snapshot, ActiveRoom room) {
        Map<String, String> map = roomBlocks.computeIfAbsent(room.name(), k -> new LinkedHashMap<>());
        for (Map.Entry<String, String> entry : snapshot.entrySet()) {
            if (entry.getValue() == null) map.remove(entry.getKey());
            else map.put(entry.getKey(), entry.getValue());
        }
        if (map.isEmpty()) roomBlocks.remove(room.name());
        resolveRoom(room.name());
        ActiveRoom now = current();
        if (now != null && now.name().equals(room.name())) onRoomChanged(now);
        CosmeticSaves.scheduleRoomSave();
    }

    static int clearRoom(String name) {
        Map<String, String> map = roomBlocks.remove(name);
        if (map == null) return 0;
        resolved.remove(name);
        // The player is still in the (now empty) room: re-sync rather than evict, so it stays tracked.
        if (name.equals(cachedRoom)) onRoomChanged(current());
        CosmeticSaves.saveRoomsNow();
        return map.size();
    }

    static int clearAllRooms() {
        int count = 0;
        for (Map<String, String> map : roomBlocks.values()) count += map.size();
        roomBlocks.clear();
        resolved.clear();
        onRoomChanged(current());
        CosmeticSaves.saveRoomsNow();
        return count;
    }

    static List<String> roomNames() {
        return roomBlocks.keySet().stream().sorted().toList();
    }

    static int blockCount(String name) {
        Map<String, String> map = roomBlocks.get(name);
        return map == null ? 0 : map.size();
    }
}
