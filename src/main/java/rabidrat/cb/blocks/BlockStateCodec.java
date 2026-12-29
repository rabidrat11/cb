package rabidrat.cb.blocks;

import rabidrat.cb.dungeon.Room;
import rabidrat.cb.remap.GlobalRemap;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.Property;
import net.minecraft.world.phys.BlockHitResult;
import org.jspecify.annotations.Nullable;

import java.util.StringJoiner;

/**
 * Block states as cosmetic-blocks stores them, ported from cosmetic-blocks (cosmetic/BlockStateCodec.kt): an id with
 * its properties ({@code minecraft:oak_stairs[facing=east,half=bottom,...]}), turned to and from a dungeon room's
 * north-facing frame for room-relative storage, and the state a real placement would give.
 */
final class BlockStateCodec {
    private BlockStateCodec() {}

    /** Lower case, {@code minecraft:} added when no namespace is given. */
    static String normalizeId(String input) {
        return GlobalRemap.normalizeId(input);
    }

    /** A stored state ({@code !} phantom mark allowed) as a state, or null when the block doesn't exist. */
    static @Nullable BlockState resolve(String text) {
        return GlobalRemap.resolveState(text.startsWith("!") ? text.substring(1) : text);
    }

    /** The state whose model a {@code |shape=} entry is drawn in. */
    static @Nullable BlockState shapeState(String shape) {
        return switch (shape) {
            case "fence" -> Blocks.OAK_FENCE.defaultBlockState();
            case "wall" -> Blocks.COBBLESTONE_WALL.defaultBlockState();
            case "pane" -> Blocks.GLASS_PANE.defaultBlockState();
            default -> null;
        };
    }

    static String serialize(BlockState state) {
        String id = BuiltInRegistries.BLOCK.getKey(state.getBlock()).toString();
        if (state.getProperties().isEmpty()) return id;
        StringJoiner properties = new StringJoiner(",", "[", "]");
        for (Property<?> property : state.getProperties()) properties.add(property.getName() + "=" + valueName(state, property));
        return id + properties;
    }

    private static <T extends Comparable<T>> String valueName(BlockState state, Property<T> property) {
        return property.getName(state.getValue(property));
    }

    /**
     * The state {@code blockId} would be placed in against {@code hit} by the player (stairs facing away, logs along
     * the face, slabs top or bottom), or null when it has no item or can't be placed there. Nothing is placed or sent.
     */
    static @Nullable BlockState placementState(String blockId, BlockHitResult hit) {
        LocalPlayer player = Minecraft.getInstance().player;
        BlockState base = resolve(normalizeId(blockId));
        if (player == null || base == null) return null;
        Block block = base.getBlock();
        try {
            return block.getStateForPlacement(new BlockPlaceContext(player, InteractionHand.MAIN_HAND, new ItemStack(block.asItem()), hit));
        } catch (RuntimeException e) {
            return null;
        }
    }

    // ==================== Room rotation ====================

    /** A world-facing stored state turned into the room's north-facing frame ({@code facing} and {@code axis}). */
    static String rotateToNorth(String stateText, Room.Rotation rotation) {
        if (rotation == Room.Rotation.SOUTH) return stateText;
        int bracket = stateText.indexOf('[');
        if (bracket < 0 || !stateText.endsWith("]")) return stateText;
        StringJoiner properties = new StringJoiner(",", "[", "]");
        for (String pair : stateText.substring(bracket + 1, stateText.length() - 1).split(",")) {
            int eq = pair.indexOf('=');
            if (eq < 0) {
                properties.add(pair);
                continue;
            }
            String name = pair.substring(0, eq);
            String value = pair.substring(eq + 1);
            if (name.equals("facing")) {
                Direction dir = Direction.byName(value);
                if (dir != null && dir.getAxis().isHorizontal()) value = rotate(dir, rotation, true).getSerializedName();
            } else if (name.equals("axis") && (value.equals("x") || value.equals("z"))) {
                value = swapsAxes(rotation) ? (value.equals("x") ? "z" : "x") : value;
            }
            properties.add(name + "=" + value);
        }
        return stateText.substring(0, bracket) + properties;
    }

    /** A state stored in a room's north-facing frame turned back to how the room lies in the world. */
    static BlockState rotateFromNorth(BlockState state, Room.Rotation rotation) {
        if (rotation == Room.Rotation.SOUTH) return state;
        BlockState result = state;
        for (Property<?> property : state.getProperties()) {
            Object value = state.getValue(property);
            Object turned = null;
            if (property.getName().equals("facing") && value instanceof Direction dir && dir.getAxis().isHorizontal()) {
                turned = rotate(dir, rotation, false);
            } else if (property.getName().equals("axis") && value instanceof Direction.Axis axis && axis != Direction.Axis.Y && swapsAxes(rotation)) {
                turned = axis == Direction.Axis.X ? Direction.Axis.Z : Direction.Axis.X;
            }
            if (turned != null && property.getPossibleValues().contains(turned)) result = setRaw(result, property, turned);
        }
        return result;
    }

    @SuppressWarnings("unchecked")
    private static <T extends Comparable<T>> BlockState setRaw(BlockState state, Property<T> property, Object value) {
        return state.setValue(property, (T) value);
    }

    /** A quarter turn east or west swaps the x and z axes; north and south only reverse them. */
    private static boolean swapsAxes(Room.Rotation rotation) {
        return rotation == Room.Rotation.WEST || rotation == Room.Rotation.EAST;
    }

    private static Direction rotate(Direction dir, Room.Rotation rotation, boolean toNorth) {
        BlockPos step = new BlockPos(dir.getStepX(), 0, dir.getStepZ());
        BlockPos turned = toNorth ? Room.toNorth(step, rotation) : Room.fromNorth(step, rotation);
        return Direction.getNearest(turned.getX(), 0, turned.getZ(), dir);
    }
}
