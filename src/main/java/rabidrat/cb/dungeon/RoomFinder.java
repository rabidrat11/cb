package rabidrat.cb.dungeon;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.status.ChunkStatus;
import org.jspecify.annotations.Nullable;
import rabidrat.cb.dungeon.Room.Rotation;
import rabidrat.cb.dungeon.Room.Tile;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/**
 * Which dungeon room is where, read from the blocks the client has loaded. The dungeon is a 6 by 6 map of 32 block
 * tiles; the column of blocks in the middle of a tile tells which room it belongs to, however the room is turned.
 * Tiles of the same room next to each other are put together, and the room is placed by the arrangement of its tiles
 * or, when it has one tile, by the blue terracotta block in one of its corners.
 *
 * <p>How rooms are recognised and placed is from dtMap's scanner and Odin's (BSD-3-Clause, see THIRD-PARTY.md). It
 * only reads the client's own world. Main thread only.
 */
final class RoomFinder {
    private RoomFinder() {}

    static final int TILE = 32;
    private static final int TILES = 6;
    /** The middle of the map's first tile. */
    private static final int FIRST = -185;
    /** The signature of a tile with nothing in it. */
    private static final int EMPTY = 48696;

    /** By tile, {@code x * 6 + z}. */
    private static final @Nullable Room[] map = new Room[TILES * TILES];
    private static final List<Room> rooms = new ArrayList<>();

    static void reset() {
        Arrays.fill(map, null);
        rooms.clear();
    }

    /** The placed room at {@code pos}, or null. */
    static @Nullable Room at(BlockPos pos) {
        int x = Math.floorDiv(pos.getX() - FIRST + TILE / 2, TILE);
        int z = Math.floorDiv(pos.getZ() - FIRST + TILE / 2, TILE);
        if (x < 0 || z < 0 || x >= TILES || z >= TILES) return null;
        Room room = map[x * TILES + z];
        return room == null || room.corner() == null || pos.getY() > room.height ? null : room;
    }

    /** Looks at the tiles not known yet, and places the rooms that can be. */
    static void scan(Level level) {
        for (int x = 0; x < TILES; x++) {
            for (int z = 0; z < TILES; z++) {
                if (map[x * TILES + z] == null) map[x * TILES + z] = find(level, new Tile(FIRST + x * TILE, FIRST + z * TILE));
            }
        }
        for (Room room : rooms) {
            if (room.corner() == null) place(level, room);
        }
    }

    /** The room {@code tile} belongs to, with the tile added to it; null when it isn't loaded or isn't a known room. */
    private static @Nullable Room find(Level level, Tile tile) {
        ChunkAccess chunk = level.getChunkSource().getChunk(tile.x() >> 4, tile.z() >> 4, ChunkStatus.FULL, false);
        if (chunk == null) return null;
        int top = top(chunk, tile);
        int core = core(chunk, tile, top);
        RoomLayout layout = core == EMPTY ? null : RoomLayout.of(core);
        if (layout == null) return null;

        Room room = null;
        for (Room other : List.copyOf(rooms)) {
            if (other.layout != layout || !other.hasSpaceForAnotherTile() || !other.touches(tile)) continue;
            if (room == null) room = other;
            else merge(room, other);
        }
        if (room == null) {
            room = new Room(layout, top);
            rooms.add(room);
        }
        room.tiles.add(tile);
        room.height = Math.max(room.height, top);
        return room;
    }

    /** A tile between two parts of one room: the second part's tiles become the first's. */
    private static void merge(Room room, Room part) {
        room.tiles.addAll(part.tiles);
        room.height = Math.max(room.height, part.height);
        rooms.remove(part);
        for (int i = 0; i < map.length; i++) {
            if (map[i] == part) map[i] = room;
        }
    }

    // ==================== Recognising ====================

    private static Block block(ChunkAccess chunk, Tile tile, int y) {
        return chunk.getBlockState(new BlockPos(tile.x() & 15, y, tile.z() & 15)).getBlock();
    }

    private static int top(ChunkAccess chunk, Tile tile) {
        for (int y = 160; y >= 11; y--) {
            if (block(chunk, tile, y) != Blocks.AIR) return y;
        }
        return 0;
    }

    /**
     * The signature of the column in the middle of a tile: the first letter of every block from the top down, hashed.
     * The room list was made with exactly this, odd as the padding under bedrock is, so it can't be changed.
     */
    private static int core(ChunkAccess chunk, Tile tile, int top) {
        StringBuilder letters = new StringBuilder(150);
        int from = Math.clamp(top, 11, 140);
        letters.append(140 - from);
        int bedrock = 0;
        for (int y = from; y >= 12; y--) {
            Block block = block(chunk, tile, y);
            if (bedrock >= 2 && block == Blocks.AIR) letters.append("a".repeat(y - 11));
            if (block == Blocks.BEDROCK) {
                bedrock++;
            } else {
                bedrock = 0;
                if (block == Blocks.CHEST || block == Blocks.TRAPPED_CHEST) continue;
            }
            letters.append(Character.toLowerCase(BuiltInRegistries.BLOCK.getKey(block).getPath().charAt(0)));
        }
        return letters.toString().hashCode();
    }

    // ==================== Placing ====================

    private static void place(Level level, Room room) {
        if (room.layout.tileCount() > 1 && room.tiles.size() == room.layout.tileCount()) {
            placeByTiles(room);
            return;
        }
        if (room.name().equals("Fairy")) {
            // The one room without a marker block. It looks the same from every side.
            Tile tile = room.tiles.getFirst();
            room.place(tile.x() - 15, tile.z() - 15, Rotation.SOUTH);
            return;
        }
        // A 1x4 has corners inside other rooms' tiles until all of it is known.
        if (room.layout.shape().equals("1x4")) return;
        for (Rotation rotation : Rotation.values()) {
            for (Tile tile : room.tiles) {
                BlockPos corner = new BlockPos(tile.x() + rotation.markerX, room.height, tile.z() + rotation.markerZ);
                if (!isMarker(level, corner) || room.tiles.size() > 1 && !standsFree(level, corner)) continue;
                room.place(corner.getX(), corner.getZ(), rotation);
                return;
            }
        }
    }

    private static boolean isMarker(Level level, BlockPos pos) {
        return level.getBlockState(pos).is(Blocks.DYED_TERRACOTTA.blue());
    }

    private static boolean standsFree(Level level, BlockPos pos) {
        for (Direction side : Direction.Plane.HORIZONTAL) {
            BlockPos beside = pos.relative(side);
            if (!level.getBlockState(beside).is(Blocks.AIR) && !isMarker(level, beside)) return false;
        }
        return true;
    }

    /** A room of several tiles, all known: which way it lies says how it is turned. */
    private static void placeByTiles(Room room) {
        int minX = Integer.MAX_VALUE, maxX = Integer.MIN_VALUE, minZ = Integer.MAX_VALUE, maxZ = Integer.MIN_VALUE;
        for (Tile tile : room.tiles) {
            minX = Math.min(minX, tile.x());
            maxX = Math.max(maxX, tile.x());
            minZ = Math.min(minZ, tile.z());
            maxZ = Math.max(maxZ, tile.z());
        }
        if (room.layout.isL()) {
            // Three tiles of a square: the missing one tells the turn.
            if (!room.tiles.contains(new Tile(minX, minZ))) room.place(minX - 15, maxZ + 15, Rotation.EAST);
            else if (!room.tiles.contains(new Tile(maxX, minZ))) room.place(minX - 15, minZ - 15, Rotation.SOUTH);
            else if (!room.tiles.contains(new Tile(minX, maxZ))) room.place(maxX + 15, maxZ + 15, Rotation.NORTH);
            else room.place(maxX + 15, minZ - 15, Rotation.WEST);
        } else if (minX == maxX) {
            room.place(minX + 15, minZ - 15, Rotation.WEST);
        } else {
            room.place(minX - 15, minZ - 15, Rotation.SOUTH);
        }
    }
}
