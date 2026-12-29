package rabidrat.cb.blocks;

import rabidrat.cb.util.ChatUtil;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import org.jspecify.annotations.Nullable;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ThreadLocalRandom;

/**
 * WorldEdit-style region tools for cosmetic blocks, ported from cosmetic-blocks (cosmetic/WorldEditMode.kt): a
 * selection between two corners (World Edit mode: left click sets Pos1, right click Pos2), and fill, replace and remove
 * over it, a flood fill from a block (Fill Mode), and one step of undo. Blocks can be a weighted mix
 * ({@code stone:3 andesite:1}). Copy and paste are cb's own addition: copy takes what the selection looks like
 * (cosmetic blocks, else the real ones) relative to where you stand, paste puts it down as cosmetic blocks relative to
 * where you stand then. All of it only changes what is drawn; nothing is sent.
 */
public final class WorldEditMode {
    private WorldEditMode() {}

    /**
     * The largest selection fill, replace, copy or paste touches at once. Every position costs a map entry and an undo
     * entry, so an accidental huge selection would otherwise freeze the client or run it out of memory.
     */
    private static final long MAX_REGION_BLOCKS = 1_000_000L;

    private static boolean active;
    private static @Nullable BlockPos pos1;
    private static @Nullable BlockPos pos2;

    /** Before the last bulk edit, by key: the entry there then, or null for none. */
    private static @Nullable Map<String, String> undoSnapshot;
    private static @Nullable String undoDimension;
    private static RoomStore.@Nullable ActiveRoom undoRoom;

    /** A copied block: where it is from the copy's origin, and its entry (no phantom mark). */
    private record Copied(int dx, int dy, int dz, String entry) {}

    private static List<Copied> clipboard = List.of();

    public static boolean active() {
        return active;
    }

    /** Turning it off clears the selection too, so its box goes with it. */
    public static void toggle() {
        active = !active;
        if (!active) forgetSelection();
        ChatUtil.send(active ? "world edit mode on" : "world edit mode off");
    }

    /** Off, with no selection: the feature turned off, or another world. */
    static void stop() {
        active = false;
        forgetSelection();
    }

    private static void forgetSelection() {
        pos1 = null;
        pos2 = null;
    }

    static @Nullable BlockPos pos1() {
        return pos1;
    }

    static @Nullable BlockPos pos2() {
        return pos2;
    }

    static void setPos1(BlockPos pos) {
        pos1 = pos;
        ChatUtil.send("pos1 set to " + pos.getX() + ", " + pos.getY() + ", " + pos.getZ());
    }

    static void setPos2(BlockPos pos) {
        pos2 = pos;
        ChatUtil.send("pos2 set to " + pos.getX() + ", " + pos.getY() + ", " + pos.getZ());
    }

    static void clearSelection() {
        pos1 = null;
        pos2 = null;
        ChatUtil.send("selection cleared");
    }

    static String selectionInfo() {
        BlockPos p1 = pos1, p2 = pos2;
        if (p1 == null && p2 == null) return "no selection set";
        if (p1 == null) return "pos1 not set (pos2: " + p2.getX() + ", " + p2.getY() + ", " + p2.getZ() + ")";
        if (p2 == null) return "pos2 not set (pos1: " + p1.getX() + ", " + p1.getY() + ", " + p1.getZ() + ")";
        long sx = Math.abs(p1.getX() - p2.getX()) + 1L, sy = Math.abs(p1.getY() - p2.getY()) + 1L, sz = Math.abs(p1.getZ() - p2.getZ()) + 1L;
        return sx + "x" + sy + "x" + sz + " (" + sx * sy * sz + ") | p1: " + p1.getX() + "," + p1.getY() + "," + p1.getZ()
            + " | p2: " + p2.getX() + "," + p2.getY() + "," + p2.getZ();
    }

    // ==================== Weighted blocks ====================

    /** One block of a weighted mix. */
    record Weighted(BlockState state, int weight) {}

    /** {@code stone:3 andesite minecraft:cobblestone:2} as a mix; null when a block doesn't exist or a weight is 0. */
    static @Nullable List<Weighted> parseWeighted(String input) {
        List<Weighted> out = new ArrayList<>();
        for (String token : input.trim().split("\\s+")) {
            if (token.isEmpty()) continue;
            int colon = token.lastIndexOf(':');
            String id = token;
            int weight = 1;
            if (colon > 0) {
                try {
                    weight = Integer.parseInt(token.substring(colon + 1));
                    id = token.substring(0, colon);
                } catch (NumberFormatException ignored) {
                    // Not a weight: the colon is the namespace's.
                }
                if (weight <= 0) return null;
            }
            BlockState state = BlockStateCodec.resolve(BlockStateCodec.normalizeId(id));
            if (state == null) return null;
            out.add(new Weighted(state, weight));
        }
        return out.isEmpty() ? null : out;
    }

    private static BlockState pick(List<Weighted> blocks) {
        if (blocks.size() == 1) return blocks.getFirst().state();
        int total = 0;
        for (Weighted block : blocks) total += block.weight();
        int roll = ThreadLocalRandom.current().nextInt(total);
        for (Weighted block : blocks) {
            roll -= block.weight();
            if (roll < 0) return block.state();
        }
        return blocks.getLast().state();
    }

    private static String describe(List<Weighted> blocks) {
        return blocks.size() == 1 ? BuiltInRegistries.BLOCK.getKey(blocks.getFirst().state().getBlock()).getPath() : blocks.size() + " block types";
    }

    // ==================== Region operations ====================

    /** The selection's corners (min x, y, z then max), or null with the reason in {@code error}. */
    private record Box(int minX, int minY, int minZ, int maxX, int maxY, int maxZ) {
        long volume() {
            return (maxX - minX + 1L) * (maxY - minY + 1L) * (maxZ - minZ + 1L);
        }

        String size() {
            return (maxX - minX + 1) + "x" + (maxY - minY + 1) + "x" + (maxZ - minZ + 1);
        }
    }

    private static @Nullable Box selection() {
        BlockPos p1 = pos1, p2 = pos2;
        if (p1 == null || p2 == null) return null;
        return new Box(Math.min(p1.getX(), p2.getX()), Math.min(p1.getY(), p2.getY()), Math.min(p1.getZ(), p2.getZ()),
            Math.max(p1.getX(), p2.getX()), Math.max(p1.getY(), p2.getY()), Math.max(p1.getZ(), p2.getZ()));
    }

    private static @Nullable String selectionError() {
        if (pos1 == null) return "pos1 not set";
        if (pos2 == null) return "pos2 not set";
        if (ReplacementStore.dimension() == null) return "not in a world";
        Box box = selection();
        if (box != null && box.volume() > MAX_REGION_BLOCKS) return "the selection is " + box.volume() + " blocks; the limit is " + MAX_REGION_BLOCKS;
        return null;
    }

    private static void rememberUndo(Map<String, String> snapshot, @Nullable String dimension, RoomStore.@Nullable ActiveRoom room) {
        undoSnapshot = snapshot;
        undoDimension = dimension;
        undoRoom = room;
    }

    /** The block an entry draws with (phantom mark and shape left out). */
    private static @Nullable Block storedBlock(String raw) {
        String clean = raw.startsWith("!") ? raw.substring(1) : raw;
        int shapeAt = clean.indexOf("|shape=");
        BlockState state = BlockStateCodec.resolve(shapeAt < 0 ? clean : clean.substring(0, shapeAt));
        return state == null ? null : state.getBlock();
    }

    static String fill(String specs) {
        String error = selectionError();
        if (error != null) return error;
        List<Weighted> blocks = parseWeighted(specs);
        if (blocks == null) return "not a block list: " + specs;
        Box box = selection();
        String dim = ReplacementStore.dimension();
        ClientLevel level = Minecraft.getInstance().level;
        Map<String, String> map = ReplacementStore.dimensionMap(dim);
        Map<String, String> snapshot = new HashMap<>();
        int count = 0;
        for (int x = box.minX(); x <= box.maxX(); x++) {
            for (int y = box.minY(); y <= box.maxY(); y++) {
                for (int z = box.minZ(); z <= box.maxZ(); z++) {
                    String key = ReplacementStore.key(x, y, z);
                    snapshot.put(key, map.get(key));
                    boolean air = level == null || level.getBlockState(new BlockPos(x, y, z)).isAir();
                    String serialized = BlockStateCodec.serialize(pick(blocks));
                    String raw = air ? "!" + serialized : serialized;
                    map.put(key, raw);
                    ReplacementCache.applyEntry(x, y, z, raw);
                    count++;
                }
            }
        }
        rememberUndo(snapshot, dim, null);
        DirtySections.markBox(box.minX(), box.minY(), box.minZ(), box.maxX(), box.maxY(), box.maxZ());
        CosmeticSaves.scheduleSave();
        return "filled " + count + " blocks (" + box.size() + ") with " + describe(blocks);
    }

    /** Every block of {@code from} in the selection (cosmetic, or real where there is none) drawn as {@code toSpecs}. */
    static String replace(String from, String toSpecs) {
        String error = selectionError();
        if (error != null) return error;
        ClientLevel level = Minecraft.getInstance().level;
        if (level == null) return "not in a world";
        BlockState fromState = BlockStateCodec.resolve(BlockStateCodec.normalizeId(from));
        if (fromState == null) return "unknown block: " + from;
        List<Weighted> to = parseWeighted(toSpecs);
        if (to == null) return "not a block list: " + toSpecs;
        Box box = selection();
        String dim = ReplacementStore.dimension();
        Map<String, String> map = ReplacementStore.dimensionMap(dim);
        Map<String, String> snapshot = new HashMap<>();
        Block fromBlock = fromState.getBlock();
        int count = 0;
        for (int x = box.minX(); x <= box.maxX(); x++) {
            for (int y = box.minY(); y <= box.maxY(); y++) {
                for (int z = box.minZ(); z <= box.maxZ(); z++) {
                    String key = ReplacementStore.key(x, y, z);
                    String existing = map.get(key);
                    Block there = existing != null ? storedBlock(existing) : level.getBlockState(new BlockPos(x, y, z)).getBlock();
                    if (there != fromBlock) continue;
                    snapshot.put(key, existing);
                    String serialized = BlockStateCodec.serialize(pick(to));
                    String raw = existing != null && existing.startsWith("!") ? "!" + serialized : serialized;
                    map.put(key, raw);
                    ReplacementCache.applyEntry(x, y, z, raw);
                    count++;
                }
            }
        }
        if (count > 0) {
            rememberUndo(snapshot, dim, null);
            DirtySections.markBox(box.minX(), box.minY(), box.minZ(), box.maxX(), box.maxY(), box.maxZ());
            CosmeticSaves.scheduleSave();
        }
        return "replaced " + count + " '" + EditMode.shortName(BlockStateCodec.normalizeId(from)) + "' blocks";
    }

    /** Takes away every cosmetic block in the selection, or only those of {@code filter}. */
    static String remove(@Nullable String filter) {
        if (pos1 == null) return "pos1 not set";
        if (pos2 == null) return "pos2 not set";
        String dim = ReplacementStore.dimension();
        Map<String, String> map = dim == null ? null : ReplacementStore.replacements.get(dim);
        if (map == null) return "no cosmetic blocks in this dimension";
        Block filterBlock = null;
        if (filter != null) {
            BlockState state = BlockStateCodec.resolve(BlockStateCodec.normalizeId(filter));
            if (state == null) return "unknown block: " + filter;
            filterBlock = state.getBlock();
        }
        Box box = selection();
        // Walks the stored entries, not the volume, so any selection size stays cheap.
        Map<String, String> snapshot = new HashMap<>();
        int minX = Integer.MAX_VALUE, minY = Integer.MAX_VALUE, minZ = Integer.MAX_VALUE;
        int maxX = Integer.MIN_VALUE, maxY = Integer.MIN_VALUE, maxZ = Integer.MIN_VALUE;
        Iterator<Map.Entry<String, String>> entries = map.entrySet().iterator();
        while (entries.hasNext()) {
            Map.Entry<String, String> entry = entries.next();
            int[] xyz = ReplacementStore.parseKey(entry.getKey());
            if (xyz == null) continue;
            int x = xyz[0], y = xyz[1], z = xyz[2];
            if (x < box.minX() || x > box.maxX() || y < box.minY() || y > box.maxY() || z < box.minZ() || z > box.maxZ()) continue;
            if (filterBlock != null && storedBlock(entry.getValue()) != filterBlock) continue;
            snapshot.put(entry.getKey(), entry.getValue());
            entries.remove();
            ReplacementCache.clear(x, y, z);
            minX = Math.min(minX, x); minY = Math.min(minY, y); minZ = Math.min(minZ, z);
            maxX = Math.max(maxX, x); maxY = Math.max(maxY, y); maxZ = Math.max(maxZ, z);
        }
        if (!snapshot.isEmpty()) {
            if (map.isEmpty()) ReplacementStore.replacements.remove(dim);
            rememberUndo(snapshot, dim, null);
            DirtySections.markBox(minX, minY, minZ, maxX, maxY, maxZ);
            CosmeticSaves.scheduleSave();
        }
        return "removed " + snapshot.size() + " cosmetic " + (filter == null ? "blocks" : "'" + EditMode.shortName(BlockStateCodec.normalizeId(filter)) + "' blocks")
            + " in the selection";
    }

    /**
     * Copies what the selection looks like, relative to the block you stand on: each cosmetic block as stored (shape
     * included), else the real block. Air is left out, so a paste never blanks anything.
     */
    static String copy() {
        String error = selectionError();
        if (error != null) return error;
        Minecraft mc = Minecraft.getInstance();
        LocalPlayer player = mc.player;
        ClientLevel level = mc.level;
        if (player == null || level == null) return "not in a world";
        Box box = selection();
        BlockPos origin = player.blockPosition();
        Map<String, String> stored = ReplacementStore.currentDimensionEntries();
        List<Copied> copied = new ArrayList<>();
        for (int x = box.minX(); x <= box.maxX(); x++) {
            for (int y = box.minY(); y <= box.maxY(); y++) {
                for (int z = box.minZ(); z <= box.maxZ(); z++) {
                    String entry = visibleEntry(x, y, z, stored, level);
                    if (entry != null) copied.add(new Copied(x - origin.getX(), y - origin.getY(), z - origin.getZ(), entry));
                }
            }
        }
        clipboard = List.copyOf(copied);
        return "copied " + copied.size() + " blocks (" + box.size() + ")";
    }

    /** What is drawn at a position as an entry without its phantom mark, or null for air. */
    private static @Nullable String visibleEntry(int x, int y, int z, @Nullable Map<String, String> stored, ClientLevel level) {
        String raw = stored == null ? null : stored.get(ReplacementStore.key(x, y, z));
        if (raw != null) return raw.startsWith("!") ? raw.substring(1) : raw;
        BlockState world = level.getBlockState(new BlockPos(x, y, z));
        BlockState cosmetic = ReplacementCache.replacementAt(x, y, z, world.isAir());
        if (cosmetic != null) return BlockStateCodec.serialize(cosmetic);
        return world.isAir() ? null : BlockStateCodec.serialize(world);
    }

    /** Puts the copied blocks down as cosmetic blocks, relative to the block you stand on now. One step of undo. */
    static String paste() {
        if (clipboard.isEmpty()) return "nothing copied: select a region and /cb copy";
        Minecraft mc = Minecraft.getInstance();
        LocalPlayer player = mc.player;
        ClientLevel level = mc.level;
        String dim = ReplacementStore.dimension();
        if (player == null || level == null || dim == null) return "not in a world";
        BlockPos origin = player.blockPosition();
        Map<String, String> map = ReplacementStore.dimensionMap(dim);
        Map<String, String> snapshot = new HashMap<>();
        int minX = Integer.MAX_VALUE, minY = Integer.MAX_VALUE, minZ = Integer.MAX_VALUE;
        int maxX = Integer.MIN_VALUE, maxY = Integer.MIN_VALUE, maxZ = Integer.MIN_VALUE;
        for (Copied block : clipboard) {
            int x = origin.getX() + block.dx(), y = origin.getY() + block.dy(), z = origin.getZ() + block.dz();
            String key = ReplacementStore.key(x, y, z);
            if (!snapshot.containsKey(key)) snapshot.put(key, map.get(key));
            String raw = level.getBlockState(new BlockPos(x, y, z)).isAir() ? "!" + block.entry() : block.entry();
            map.put(key, raw);
            ReplacementCache.applyEntry(x, y, z, raw);
            minX = Math.min(minX, x); minY = Math.min(minY, y); minZ = Math.min(minZ, z);
            maxX = Math.max(maxX, x); maxY = Math.max(maxY, y); maxZ = Math.max(maxZ, z);
        }
        rememberUndo(snapshot, dim, null);
        DirtySections.markBox(minX, minY, minZ, maxX, maxY, maxZ);
        CosmeticSaves.scheduleSave();
        return "pasted " + clipboard.size() + " blocks";
    }

    // ==================== Flood fill ====================

    /**
     * Every block joined to {@code start} through faces that is the same real block type, drawn as {@code specs}, up
     * to Fill Mode Limit blocks. Cosmetic blocks never change the real ones, so the fill follows the world. In a
     * scanned dungeon room it is stored relative to the room. One step of undo for the whole fill.
     */
    static String floodFill(BlockPos start, String specs) {
        ClientLevel level = Minecraft.getInstance().level;
        if (level == null) return "not in a world";
        List<Weighted> blocks = parseWeighted(specs);
        if (blocks == null) return "not a block list: " + specs;
        if (level.getBlockState(start).isAir()) return "look at a solid block to fill";
        RoomStore.ActiveRoom room = RoomStore.current();
        String dim = ReplacementStore.dimension();
        if (room == null && dim == null) return "not in a world";
        Block match = level.getBlockState(start).getBlock();
        int limit = CosmeticBlocksSettings.INSTANCE.fillModeLimit.asInt();
        Map<String, String> map = room == null ? ReplacementStore.dimensionMap(dim) : null;
        Map<String, String> snapshot = new HashMap<>();
        Set<Long> visited = new HashSet<>();
        ArrayDeque<BlockPos> queue = new ArrayDeque<>();
        queue.add(start);
        visited.add(start.asLong());
        int count = 0;
        boolean hitLimit = false;
        int minX = Integer.MAX_VALUE, minY = Integer.MAX_VALUE, minZ = Integer.MAX_VALUE;
        int maxX = Integer.MIN_VALUE, maxY = Integer.MIN_VALUE, maxZ = Integer.MIN_VALUE;
        while (!queue.isEmpty()) {
            BlockPos pos = queue.removeFirst();
            if (level.getBlockState(pos).getBlock() != match) continue;
            if (count >= limit) {
                hitLimit = true;
                break;
            }
            String serialized = BlockStateCodec.serialize(pick(blocks));
            if (room != null) {
                String relative = RoomStore.relativeKeyOf(pos, room);
                if (!snapshot.containsKey(relative)) snapshot.put(relative, RoomStore.rawAt(pos, room));
                RoomStore.setRaw(pos, serialized, false, room);
            } else {
                String key = ReplacementStore.key(pos.getX(), pos.getY(), pos.getZ());
                if (!snapshot.containsKey(key)) snapshot.put(key, map.get(key));
                map.put(key, serialized);
                ReplacementCache.applyEntry(pos.getX(), pos.getY(), pos.getZ(), serialized);
                minX = Math.min(minX, pos.getX()); minY = Math.min(minY, pos.getY()); minZ = Math.min(minZ, pos.getZ());
                maxX = Math.max(maxX, pos.getX()); maxY = Math.max(maxY, pos.getY()); maxZ = Math.max(maxZ, pos.getZ());
            }
            count++;
            for (Direction dir : Direction.values()) {
                BlockPos next = pos.relative(dir);
                if (visited.add(next.asLong())) queue.add(next);
            }
        }
        if (count > 0) {
            if (room != null) {
                RoomStore.resolveRoom(room.name());
                CosmeticSaves.scheduleRoomSave();
                rememberUndo(snapshot, null, room);
            } else {
                rememberUndo(snapshot, dim, null);
                DirtySections.markBox(minX, minY, minZ, maxX, maxY, maxZ);
                CosmeticSaves.scheduleSave();
            }
        }
        String name = BuiltInRegistries.BLOCK.getKey(match).getPath();
        return "filled " + count + " '" + name + "' blocks" + (room != null ? " (room-relative)" : "") + (hitLimit ? " (limit " + limit + " reached)" : "");
    }

    static String undo() {
        Map<String, String> snapshot = undoSnapshot;
        if (snapshot == null) return "nothing to undo";
        RoomStore.ActiveRoom room = undoRoom;
        undoSnapshot = null;
        undoRoom = null;
        if (room != null) {
            RoomStore.restore(snapshot, room);
            return "undone: " + snapshot.size() + " blocks restored";
        }
        String dim = undoDimension;
        if (dim == null) return "nothing to undo";
        boolean here = dim.equals(ReplacementStore.dimension());
        Map<String, String> map = ReplacementStore.dimensionMap(dim);
        int minX = Integer.MAX_VALUE, minY = Integer.MAX_VALUE, minZ = Integer.MAX_VALUE;
        int maxX = Integer.MIN_VALUE, maxY = Integer.MIN_VALUE, maxZ = Integer.MIN_VALUE;
        for (Map.Entry<String, String> entry : snapshot.entrySet()) {
            int[] xyz = ReplacementStore.parseKey(entry.getKey());
            if (xyz == null) continue;
            if (entry.getValue() == null) map.remove(entry.getKey());
            else map.put(entry.getKey(), entry.getValue());
            if (here) {
                if (entry.getValue() == null) ReplacementCache.clear(xyz[0], xyz[1], xyz[2]);
                else ReplacementCache.applyEntry(xyz[0], xyz[1], xyz[2], entry.getValue());
            }
            minX = Math.min(minX, xyz[0]); minY = Math.min(minY, xyz[1]); minZ = Math.min(minZ, xyz[2]);
            maxX = Math.max(maxX, xyz[0]); maxY = Math.max(maxY, xyz[1]); maxZ = Math.max(maxZ, xyz[2]);
        }
        if (map.isEmpty()) ReplacementStore.replacements.remove(dim);
        if (!snapshot.isEmpty()) {
            if (here) DirtySections.markBox(minX, minY, minZ, maxX, maxY, maxZ);
            CosmeticSaves.scheduleSave();
        }
        undoDimension = null;
        return "undone: " + snapshot.size() + " blocks restored";
    }

    // ==================== Clicks ====================

    /** Left click in World Edit mode: Pos1 at the block looked at. */
    static void onLeftClick() {
        BlockPos pos = lookedAt();
        if (pos != null) setPos1(pos);
    }

    /** Right click: Pos2, and a fill with the brush when WE Fill on Click is on. */
    static void onRightClick() {
        BlockPos pos = lookedAt();
        if (pos == null) return;
        setPos2(pos);
        if (CosmeticBlocksSettings.INSTANCE.fillOnClick.get() && pos1 != null) ChatUtil.send(fill(EditMode.brush()));
    }

    private static @Nullable BlockPos lookedAt() {
        Minecraft mc = Minecraft.getInstance();
        return mc.hitResult instanceof BlockHitResult hit && hit.getType() == HitResult.Type.BLOCK ? hit.getBlockPos() : null;
    }
}
