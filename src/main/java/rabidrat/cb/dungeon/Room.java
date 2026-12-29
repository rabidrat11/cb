package rabidrat.cb.dungeon;

import net.minecraft.core.BlockPos;
import org.jspecify.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;

/**
 * A dungeon room in the current run: which of the map's 32 block tiles it covers and, once {@link RoomFinder} has
 * placed it, the corner it is measured from and which way it is turned.
 *
 * <p>A position relative to {@link #corner}, turned to north, is the same block of the same room in every run, which is
 * what cosmetic blocks are stored by. The turning is Odin's (BSD-3-Clause, see THIRD-PARTY.md), and
 * so are the names of the four directions, which don't match the compass: positions saved by other mods that use it fit.
 */
public final class Room {
    final RoomLayout layout;
    final List<Tile> tiles = new ArrayList<>();
    /** The highest block of its tiles' middle columns: the height its marker block stands at. */
    int height;
    private @Nullable BlockPos corner;
    private Rotation rotation = Rotation.SOUTH;

    Room(RoomLayout layout, int height) {
        this.layout = layout;
        this.height = height;
    }

    /** One tile of the 6 by 6 map, by the world position of its middle. */
    record Tile(int x, int z) {
        boolean touches(Tile other) {
            return x == other.x && Math.abs(z - other.z) == RoomFinder.TILE || z == other.z && Math.abs(x - other.x) == RoomFinder.TILE;
        }
    }

    /** Which way a room is turned, and where its marker block is from the middle of a one-tile room. */
    public enum Rotation {
        NORTH(15, 15), SOUTH(-15, -15), WEST(15, -15), EAST(-15, 15);

        final int markerX;
        final int markerZ;

        Rotation(int markerX, int markerZ) {
            this.markerX = markerX;
            this.markerZ = markerZ;
        }
    }

    public String name() {
        return layout.name();
    }

    /** Where its positions are measured from, at height 0; null until it is placed. */
    public @Nullable BlockPos corner() {
        return corner;
    }

    public Rotation rotation() {
        return rotation;
    }

    void place(int x, int z, Rotation rotation) {
        this.corner = new BlockPos(x, 0, z);
        this.rotation = rotation;
    }

    boolean hasSpaceForAnotherTile() {
        return layout.tileCount() == 0 || tiles.size() < layout.tileCount();
    }

    boolean touches(Tile tile) {
        return tiles.stream().anyMatch(tile::touches);
    }

    /** A position relative to the corner of a room turned {@code rotation}, as it is in the room turned to north. */
    public static BlockPos toNorth(BlockPos pos, Rotation rotation) {
        return switch (rotation) {
            case NORTH -> new BlockPos(-pos.getX(), pos.getY(), -pos.getZ());
            case WEST -> new BlockPos(pos.getZ(), pos.getY(), -pos.getX());
            case SOUTH -> pos;
            case EAST -> new BlockPos(-pos.getZ(), pos.getY(), pos.getX());
        };
    }

    /** The other way round: a position in the room turned to north, as it is in the room turned {@code rotation}. */
    public static BlockPos fromNorth(BlockPos pos, Rotation rotation) {
        return switch (rotation) {
            case NORTH -> new BlockPos(-pos.getX(), pos.getY(), -pos.getZ());
            case WEST -> new BlockPos(-pos.getZ(), pos.getY(), pos.getX());
            case SOUTH -> pos;
            case EAST -> new BlockPos(pos.getZ(), pos.getY(), -pos.getX());
        };
    }
}
