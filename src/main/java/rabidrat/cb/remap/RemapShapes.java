package rabidrat.cb.remap;

import rabidrat.cb.blocks.CosmeticBlocks;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.world.level.EmptyBlockGetter;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.CrossCollisionBlock;
import net.minecraft.world.level.block.EndPortalBlock;
import net.minecraft.world.level.block.EndPortalFrameBlock;
import net.minecraft.world.level.block.FenceGateBlock;
import net.minecraft.world.level.block.SlabBlock;
import net.minecraft.world.level.block.StairBlock;
import net.minecraft.world.level.block.WallBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.level.block.state.properties.EnumProperty;
import net.minecraft.world.level.block.state.properties.WallSide;
import org.jspecify.annotations.Nullable;

import java.util.HashMap;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * What a remapped block is drawn with when it is a different kind of block than its source, ported from
 * cosmetic-blocks (BlockStateCodec.applyOriginalShape, CosmeticBlocks.updateConnections, the retexture caches of
 * ReplacementCache). With Keep Block Shape on, a stair, slab, fence, wall, pane or end portal frame remapped to a
 * plain block keeps its geometry: the target's own stair or slab when it has one, otherwise the source's model drawn
 * with the target's texture by {@link RemapModelWrapper}. An end portal has no model, only a flat black sheet, so the
 * target is pressed flat to where that was. Without it, the target is drawn as it is.
 *
 * <p>Called by the chunk builders from their worker threads; the caches are concurrent maps, keyed by packed
 * position, which a section rebuild overwrites for every remapped block it reads.
 */
public final class RemapShapes {
    private RemapShapes() {}

    /** Opaque targets: the position reports the source's state (its shape), drawn with this state's texture. */
    private static final Map<Long, BlockState> retexture = new ConcurrentHashMap<>();
    /** See-through targets: the position reports the target's state, drawn in this source state's shape. */
    private static final Map<Long, BlockState> originalShape = new ConcurrentHashMap<>();

    private static volatile Map<Block, Block> stairOf = Map.of();
    private static volatile Map<Block, Block> slabOf = Map.of();

    private static final ThreadLocal<Boolean> connecting = ThreadLocal.withInitial(() -> false);

    /** Neighbour lookup for {@link #connect}. */
    @FunctionalInterface
    public interface Neighbours {
        @Nullable BlockState get(int x, int y, int z);
    }

    /**
     * What an end portal keeping its shape is reported as. Nothing of the portal's own is drawn, and like the portal, a
     * rail hides no face of the blocks around it. Rails are never remapped to a shape, so one with a texture recorded is
     * always such a sheet.
     */
    private static final BlockState SHEET = Blocks.RAIL.defaultBlockState();

    private enum Family { STAIR, SLAB, CONNECTING, PORTAL, NONE }

    /** Maps each base block to its stair and slab (stone to stone_stairs, oak_planks to oak_stairs, ...). */
    static void init() {
        Map<Block, Block> stairs = new HashMap<>();
        Map<Block, Block> slabs = new HashMap<>();
        for (Identifier key : BuiltInRegistries.BLOCK.keySet()) {
            Block block = BuiltInRegistries.BLOCK.getValue(key);
            String path = key.getPath();
            if (block instanceof StairBlock && path.endsWith("_stairs")) {
                Block base = baseOf(key.getNamespace(), path.substring(0, path.length() - "_stairs".length()));
                if (base != null) stairs.put(base, block);
            } else if (block instanceof SlabBlock && path.endsWith("_slab")) {
                Block base = baseOf(key.getNamespace(), path.substring(0, path.length() - "_slab".length()));
                if (base != null) slabs.put(base, block);
            }
        }
        stairOf = Map.copyOf(stairs);
        slabOf = Map.copyOf(slabs);
    }

    private static @Nullable Block baseOf(String namespace, String name) {
        for (String candidate : new String[] {name, name + "s", name + "_planks", name + "_block"}) {
            Identifier id = Identifier.tryBuild(namespace, candidate);
            if (id != null && BuiltInRegistries.BLOCK.containsKey(id)) return BuiltInRegistries.BLOCK.getValue(id);
        }
        return null;
    }

    static void clear() {
        retexture.clear();
        originalShape.clear();
    }

    private static Family family(Block block) {
        if (block instanceof StairBlock) return Family.STAIR;
        if (block instanceof SlabBlock) return Family.SLAB;
        if (block instanceof CrossCollisionBlock || block instanceof WallBlock) return Family.CONNECTING;
        if (block instanceof EndPortalBlock || block instanceof EndPortalFrameBlock) return Family.PORTAL;
        return Family.NONE;
    }

    /**
     * The state the renderer should see at a remapped position: {@code replacement}, or with Keep Block Shape, the
     * target's stair or slab, or {@code original} itself (its shape) when the target is opaque and has none. Records
     * how the model wrapper must draw it.
     */
    public static BlockState apply(BlockState original, BlockState replacement, int x, int y, int z) {
        return apply(original, replacement, x, y, z, GlobalRemap.keepShape(), false);
    }

    /**
     * {@link #apply} for a cosmetic block (Cosmetic Blocks), whose own setting decides {@code keepShape}. With
     * {@code copySameFamily}, a stair over a stair (a slab over a slab, ...) takes the real one's facing and half, as
     * cosmetic-blocks drew them.
     */
    public static BlockState apply(BlockState original, BlockState replacement, int x, int y, int z, boolean keepShape, boolean copySameFamily) {
        long packed = BlockPos.asLong(x, y, z);
        Family family = family(original.getBlock());
        if (family != Family.NONE && family(replacement.getBlock()) == family) {
            forget(packed);
            return copySameFamily ? GlobalRemap.copySharedProperties(original, replacement) : replacement;
        }
        if (family == Family.NONE || !keepShape) {
            forget(packed);
            return replacement;
        }
        if (RemapBlockEntities.hasOwnLook(replacement)) {
            forget(packed);
            return replacement;
        }
        if (original.getBlock() instanceof EndPortalBlock) {
            // A flower or a fluid isn't a block that can be pressed flat.
            if (!replacement.getFluidState().isEmpty() || !isFullBlock(replacement)) {
                forget(packed);
                return replacement;
            }
            originalShape.remove(packed);
            retexture.put(packed, replacement);
            return SHEET;
        }
        Block variant = family == Family.STAIR ? stairOf.get(replacement.getBlock())
            : family == Family.SLAB ? slabOf.get(replacement.getBlock()) : null;
        if (variant != null) {
            forget(packed);
            return GlobalRemap.copySharedProperties(original, variant.defaultBlockState());
        }
        if (!replacement.canOcclude()) {
            // See-through (glass): report the glass, so neighbours don't cull against a full block, drawn stair-shaped.
            retexture.remove(packed);
            originalShape.put(packed, original);
            return replacement;
        }
        // Opaque: report the source (its shape is right for culling), drawn with the target's texture.
        originalShape.remove(packed);
        retexture.put(packed, replacement);
        return original;
    }

    /** Forgets how a position was drawn (its cosmetic block changed). */
    public static void forget(long packed) {
        if (retexture.isEmpty() && originalShape.isEmpty()) return;
        retexture.remove(packed);
        originalShape.remove(packed);
    }

    /**
     * Whether block models are wrapped by {@link RemapModelWrapper}: Keep Block Shape for remaps, or Cosmetic Blocks
     * keeping block sizes or drawing a block's texture on a fence, wall or pane shape.
     */
    public static boolean shaping() {
        return GlobalRemap.keepShape() || CosmeticBlocks.wrapsModels();
    }

    /** The texture drawn onto the shape reported at this position (a remap's or a cosmetic block's), if any. */
    public static @Nullable BlockState retextureAt(int x, int y, int z) {
        BlockState shaped = CosmeticBlocks.shapedTextureAt(x, y, z);
        if (shaped != null) return shaped;
        if (!shaping() || retexture.isEmpty()) return null;
        return retexture.get(BlockPos.asLong(x, y, z));
    }

    static boolean isFullBlock(BlockState state) {
        return Block.isShapeFullBlock(state.getShape(EmptyBlockGetter.INSTANCE, BlockPos.ZERO));
    }

    /** Whether a position reported as {@code state} is an end portal keeping its shape ({@link #SHEET}). */
    static boolean isSheet(BlockState state, BlockPos pos) {
        return state.is(SHEET.getBlock()) && retextureAt(pos.getX(), pos.getY(), pos.getZ()) != null;
    }

    /** The source state whose shape a see-through remap is drawn in at this position, if any. */
    public static @Nullable BlockState originalShapeAt(int x, int y, int z) {
        if (!shaping() || originalShape.isEmpty()) return null;
        return originalShape.get(BlockPos.asLong(x, y, z));
    }

    /**
     * A plain block remapped to a fence, pane, bars or wall has no connections of its own to copy: joins it to the
     * neighbours a fence would join, read through {@code neighbours} (which see remaps too). A neighbour's own
     * lookup doesn't connect again, so a run of them doesn't recurse.
     */
    public static BlockState connect(BlockState original, BlockState state, int x, int y, int z, Neighbours neighbours) {
        if (family(original.getBlock()) == Family.CONNECTING) return state;
        return joinNeighbours(state, x, y, z, neighbours);
    }

    /**
     * A fence, pane, bars or wall joined to the neighbours a fence would join, whatever its own connections were. For
     * cosmetic blocks, whose neighbours may be cosmetic too, and real fences next to them.
     */
    public static BlockState joinNeighbours(BlockState state, int x, int y, int z, Neighbours neighbours) {
        Block block = state.getBlock();
        if (!(block instanceof CrossCollisionBlock || block instanceof WallBlock)) return state;
        if (connecting.get()) return state;
        connecting.set(true);
        try {
            BlockState result = state;
            for (Direction dir : Direction.Plane.HORIZONTAL) {
                BlockState neighbour = neighbours.get(x + dir.getStepX(), y, z + dir.getStepZ());
                boolean joins = neighbour != null && !neighbour.isAir() && (neighbour.getBlock() instanceof CrossCollisionBlock
                    || neighbour.getBlock() instanceof WallBlock || neighbour.getBlock() instanceof FenceGateBlock || neighbour.canOcclude());
                if (block instanceof WallBlock) {
                    EnumProperty<WallSide> side = WallBlock.PROPERTY_BY_DIRECTION.get(dir);
                    if (side != null) result = result.setValue(side, joins ? WallSide.LOW : WallSide.NONE);
                } else if (result.getBlock().getStateDefinition().getProperty(dir.getSerializedName()) instanceof BooleanProperty side) {
                    result = result.setValue(side, joins);
                }
            }
            return block instanceof WallBlock ? result.setValue(WallBlock.UP, true) : result;
        } finally {
            connecting.set(false);
        }
    }
}
