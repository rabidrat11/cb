package rabidrat.cb.remap;

import rabidrat.cb.blocks.CosmeticBlocks;
import rabidrat.cb.blocks.CosmeticLight;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.state.BlockEntityRenderState;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.component.DataComponentPatch;
import net.minecraft.util.LightCoordsUtil;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.LightLayer;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.entity.BannerBlockEntity;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.ShulkerBoxBlockEntity;
import net.minecraft.world.level.block.entity.TheEndGatewayBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import org.jspecify.annotations.Nullable;

import java.util.function.Supplier;

/**
 * Remaps to and from blocks the game draws through a block entity: chests, signs, heads, banners, shulker boxes, end
 * portals and gateways. The chunk builder only bakes block models; for these it lists the block entity it finds at the
 * position, and the block entity's renderer draws it every frame.
 *
 * <p>So where a block is drawn as one of these and the world has no such block entity, the chunk builder is given a
 * stand-in made here ({@link #at}). It is never put in the world: it isn't ticked, holds nothing and can't be opened.
 * A real block entity still fits when both blocks use the same type (an oak sign drawn as a spruce sign); it keeps its
 * text, skin and lid, and is only shown the other block's state while it is drawn ({@link #extract}). It only draws:
 * nothing is sent.
 */
public final class RemapBlockEntities {
    private RemapBlockEntities() {}

    /** On every block entity ({@code RemapBlockEntityMixin}): the light a stand-in is drawn with, -1 on the world's own. */
    public interface StandIn {
        int cbLight();

        void cbLight(int light);
    }

    /** Ticks after which a gateway no longer shoots the beam of a newly made one. */
    private static final int GATEWAY_BEAM_TICKS = 200;

    private static final Direction[] DIRECTIONS = Direction.values();

    /** Whether a block has a look of its own (a chest, a sign, a portal), so its texture on a stair's shape says nothing. */
    static boolean hasOwnLook(BlockState state) {
        return state.hasBlockEntity() && (state.getRenderShape() == RenderShape.INVISIBLE || !RemapShapes.isFullBlock(state));
    }

    /**
     * The block entity a chunk builder finds at a position where the world has {@code real} (or none): {@code real}
     * when it fits the block drawn there, otherwise a stand-in for that block, or null when it needs none. Any thread.
     */
    public static @Nullable BlockEntity at(CosmeticLight.View view, @Nullable BlockEntity real, int x, int y, int z) {
        if (!CosmeticBlocks.redrawing()) return real;
        BlockState drawn = view.cbDrawnState(x, y, z);
        BlockState world = view.cbRealState(x, y, z);
        if (drawn == world) return real;
        // A banner and a shulker box take their colour when they are made, so another colour needs another one.
        boolean fixedColor = real instanceof BannerBlockEntity || real instanceof ShulkerBoxBlockEntity;
        if (real != null && real.getType().isValid(drawn) && !(fixedColor && drawn.getBlock() != world.getBlock())) return real;
        if (!(drawn.getBlock() instanceof EntityBlock block) || enclosed(view, drawn, x, y, z)) return null;
        ClientLevel level = Minecraft.getInstance().level;
        BlockEntity standIn = level == null ? null : block.newBlockEntity(new BlockPos(x, y, z), drawn);
        if (standIn == null) return null;
        // The ones drawn from any distance (beacon beams, structure block boxes) only show what a real one is doing.
        BlockEntityRenderer<?, ?> renderer = Minecraft.getInstance().getBlockEntityRenderDispatcher().getRenderer(standIn);
        if (renderer == null || renderer.shouldRenderOffScreen()) return null;
        standIn.setLevel(level);
        if (standIn instanceof TheEndGatewayBlockEntity gateway) gateway.age = GATEWAY_BEAM_TICKS;
        if (standIn instanceof BannerBlockEntity && real instanceof BannerBlockEntity) {
            standIn.applyComponents(real.collectComponents(), DataComponentPatch.EMPTY);
        }
        // The renderer would read the world's light, which is 0 inside the solid block that is really there.
        int blockLight = Math.max(CosmeticLight.brightness(view, LightLayer.BLOCK, x, y, z), drawn.getLightEmission());
        ((StandIn) standIn).cbLight(LightCoordsUtil.pack(blockLight, CosmeticLight.brightness(view, LightLayer.SKY, x, y, z)));
        return standIn;
    }

    /** Whether nothing of the block can be seen: a lake remapped to gateways needs only the ones on its surface. */
    private static boolean enclosed(CosmeticLight.View view, BlockState drawn, int x, int y, int z) {
        for (Direction d : DIRECTIONS) {
            BlockState near = view.cbDrawnState(x + d.getStepX(), y + d.getStepY(), z + d.getStepZ());
            if (!near.isSolidRender() && !(near.is(Blocks.END_GATEWAY) && drawn.is(Blocks.END_GATEWAY))) return false;
        }
        return true;
    }

    /**
     * What a block entity is drawn as, with {@code vanilla} reading its look: nothing when the block there is drawn as
     * one it doesn't belong to (a beacon's beam goes with the beacon), otherwise in the drawn block's state. Render
     * thread.
     */
    public static <S extends BlockEntityRenderState> @Nullable S extract(BlockEntity entity, Supplier<@Nullable S> vanilla) {
        ClientLevel level = Minecraft.getInstance().level;
        if (level == null || entity.getLevel() != level || !CosmeticBlocks.redrawing()) return vanilla.get();
        BlockState world = level.getBlockState(entity.getBlockPos());
        BlockState drawn = drawnIn(level, entity.getBlockPos());
        if (drawn == world) return vanilla.get();
        if (!entity.getType().isValid(drawn)) return null;
        BlockState own = entity.getBlockState();
        if (own != drawn) entity.setBlockState(drawn);
        try {
            S state = vanilla.get();
            int light = ((StandIn) entity).cbLight();
            if (state != null && light >= 0) state.lightCoords = light;
            return state;
        } finally {
            if (own != drawn) entity.setBlockState(own);
        }
    }

    /** The block a position of the client's world is drawn as, its own when nothing changes it. Render thread. */
    public static BlockState drawnIn(BlockGetter level, BlockPos pos) {
        BlockState world = level.getBlockState(pos);
        BlockState drawn = CosmeticBlocks.drawnAt(world, pos.getX(), pos.getY(), pos.getZ(),
            (x, y, z) -> drawnIn(level, new BlockPos(x, y, z)));
        return drawn == null ? world : drawn;
    }
}
