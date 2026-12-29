package rabidrat.cb.remap;

import net.fabricmc.fabric.api.client.renderer.v1.mesh.MutableQuadView;
import net.fabricmc.fabric.api.client.renderer.v1.mesh.QuadEmitter;
import net.fabricmc.fabric.api.client.renderer.v1.mesh.ShadeMode;
import net.fabricmc.fabric.api.util.TriState;
import net.minecraft.client.Minecraft;
import net.minecraft.client.color.block.BlockTintSource;
import net.minecraft.client.renderer.block.BlockAndTintGetter;
import net.minecraft.client.renderer.block.dispatch.BlockStateModel;
import net.minecraft.client.renderer.block.dispatch.BlockStateModelPart;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.client.resources.model.geometry.BakedQuad;
import net.minecraft.client.resources.model.sprite.Material;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.IronBarsBlock;
import net.minecraft.world.level.block.state.BlockState;
import org.jspecify.annotations.Nullable;

import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;
import java.util.Set;
import java.util.function.Predicate;

/**
 * Every block model while Keep Block Shape is on, ported from cosmetic-blocks (CFMEModelWrapper.kt). At a position
 * {@link RemapShapes} marked, it draws the source's shape with the target's texture; elsewhere it draws the model
 * as it is, except that a face against a see-through block drawn in a stair's shape is kept, since the gap in the
 * stair shows it.
 */
public final class RemapModelWrapper implements BlockStateModel {
    private static final Direction[] FACES = {Direction.DOWN, Direction.UP, Direction.NORTH, Direction.SOUTH, Direction.WEST, Direction.EAST, null};

    /** Where the black sheet of an end portal is in its block, as vanilla draws it ({@code TheEndPortalRenderer}). */
    private static final float SHEET_BOTTOM = 0.375f, SHEET_HEIGHT = 0.375f;

    private final BlockStateModel wrapped;

    public RemapModelWrapper(BlockStateModel wrapped) {
        this.wrapped = wrapped;
    }

    public BlockStateModel wrapped() {
        return wrapped;
    }

    @Override
    public void emitQuads(QuadEmitter emitter, BlockAndTintGetter view, BlockPos pos, BlockState state, RandomSource random,
                          Predicate<@Nullable Direction> cullTest) {
        // Opaque target: `wrapped` is the source's model (the position reports the source); retexture it.
        BlockState retexture = RemapShapes.retextureAt(pos.getX(), pos.getY(), pos.getZ());
        if (retexture != null) {
            if (RemapShapes.isSheet(state, pos)) emitSheet(emitter, retexture, view, pos, random, cullTest);
            else emitRetextured(emitter, wrapped, random, particleMaterial(retexture), Set.of());
            return;
        }
        // See-through target: the position reports the target (glass); draw the source's model with its texture.
        BlockState shape = RemapShapes.originalShapeAt(pos.getX(), pos.getY(), pos.getZ());
        if (shape != null) {
            BlockStateModel geometry = Minecraft.getInstance().getModelManager().getBlockStateModelSet().get(shape);
            if (geometry instanceof RemapModelWrapper wrapper) geometry = wrapper.wrapped;
            // Connected glass: the face against the same glass is culled as glass culls.
            Set<Direction> connected = EnumSet.noneOf(Direction.class);
            for (Direction dir : Direction.values()) {
                if (state.skipRendering(view.getBlockState(pos.relative(dir)), dir)) connected.add(dir);
            }
            emitRetextured(emitter, geometry, random, particleMaterial(state), connected);
            return;
        }
        // Face culling here is decided with positions, which Block.shouldRenderFace has no access to (see
        // RemapFaceCullingMixin, which therefore keeps faces it would otherwise cull).
        wrapped.emitQuads(emitter, view, pos, state, random, dir -> {
            if (dir == null) return false;
            BlockPos adjacent = pos.relative(dir);
            // A see-through stair next door: its step gap shows this face.
            if (RemapShapes.originalShapeAt(adjacent.getX(), adjacent.getY(), adjacent.getZ()) != null) return false;
            BlockState adjacentState = view.getBlockState(adjacent);
            if (state.skipRendering(adjacentState, dir)) return true;
            if (state.getBlock() == adjacentState.getBlock() && state.getBlock() instanceof IronBarsBlock) return true;
            return cullTest.test(dir);
        });
    }

    private static Material.Baked particleMaterial(BlockState state) {
        return Minecraft.getInstance().getModelManager().getBlockStateModelSet().getParticleMaterial(state);
    }

    /** Every quad of {@code geometry}, re-baked onto {@code material}'s sprite, none culled but the connected faces. */
    private static void emitRetextured(QuadEmitter emitter, BlockStateModel geometry, RandomSource random, Material.Baked material,
                                       Set<Direction> connected) {
        List<BlockStateModelPart> parts = new ArrayList<>();
        geometry.collectParts(random, parts);
        for (BlockStateModelPart part : parts) {
            TriState ao = part.useAmbientOcclusion() ? TriState.DEFAULT : TriState.FALSE;
            for (Direction dir : FACES) {
                if (dir != null && connected.contains(dir)) continue;
                for (BakedQuad quad : part.getQuads(dir)) {
                    emitter.fromBakedQuad(quad);
                    emitter.cullFace(null);
                    // Un-bake the UVs to 0-1 of the quad's own sprite; materialBake re-bakes them onto the target's
                    // sprite and rebinds the atlas and chunk layer (so glass stays translucent).
                    normalizeUvs(emitter, quad);
                    emitter.materialBake(material, MutableQuadView.BAKE_NORMALIZED);
                    emitter.tintIndex(-1);
                    emitter.ambientOcclusion(ao);
                    emitter.shadeMode(ShadeMode.VANILLA);
                    emitter.emit();
                }
            }
        }
    }

    /**
     * {@code target}'s own model pressed flat to an end portal's height, for a portal that keeps its shape. Two sheets
     * side by side are one surface, so the edges between them are left out.
     */
    private static void emitSheet(QuadEmitter emitter, BlockState target, BlockAndTintGetter view, BlockPos pos, RandomSource random,
                                  Predicate<@Nullable Direction> cullTest) {
        BlockStateModel model = Minecraft.getInstance().getModelManager().getBlockStateModelSet().get(target);
        if (model instanceof RemapModelWrapper wrapper) model = wrapper.wrapped;
        emitter.pushTransform(quad -> {
            Direction side = quad.cullFace();
            if (side != null && side.getAxis().isHorizontal()) {
                BlockPos next = pos.relative(side);
                if (RemapShapes.isSheet(view.getBlockState(next), next)) return false;
            } else {
                // The top and bottom no longer touch the blocks above and below, which would hide them.
                quad.cullFace(null);
            }
            for (int i = 0; i < 4; i++) quad.pos(i, quad.x(i), SHEET_BOTTOM + quad.y(i) * SHEET_HEIGHT, quad.z(i));
            // The renderer would look the tint (grass, leaves) up for the reported block, which has none.
            BlockTintSource tint = quad.tintIndex() < 0 ? null : Minecraft.getInstance().getBlockColors().getTintSource(target, quad.tintIndex());
            if (tint != null) quad.multiplyColor(0xFF000000 | tint.colorInWorld(target, view, pos));
            quad.tintIndex(-1);
            return true;
        });
        model.emitQuads(emitter, view, pos, target, random, dir -> dir != null && dir.getAxis().isHorizontal() && cullTest.test(dir));
        emitter.popTransform();
    }

    private static void normalizeUvs(QuadEmitter emitter, BakedQuad quad) {
        TextureAtlasSprite sprite = quad.materialInfo().sprite();
        float u0 = sprite.getU0();
        float v0 = sprite.getV0();
        float uRange = sprite.getU1() - u0;
        float vRange = sprite.getV1() - v0;
        if (uRange <= 0f || vRange <= 0f) return;
        for (int i = 0; i < 4; i++) emitter.uv(i, (emitter.u(i) - u0) / uRange, (emitter.v(i) - v0) / vRange);
    }

    // ==================== Delegated ====================

    @Override
    public void collectParts(RandomSource random, List<BlockStateModelPart> parts) {
        wrapped.collectParts(random, parts);
    }

    @Override
    public Material.Baked particleMaterial() {
        return wrapped.particleMaterial();
    }

    @Override
    public int materialFlags() {
        return wrapped.materialFlags();
    }

    @Override
    public boolean hasMaterialFlag(int flag) {
        return wrapped.hasMaterialFlag(flag);
    }

    @Override
    public @Nullable Object createGeometryKey(BlockAndTintGetter view, BlockPos pos, BlockState state, RandomSource random) {
        // A remapped position's geometry depends on the position, not only on the state: never share it.
        if (RemapShapes.retextureAt(pos.getX(), pos.getY(), pos.getZ()) != null
            || RemapShapes.originalShapeAt(pos.getX(), pos.getY(), pos.getZ()) != null) {
            return null;
        }
        return wrapped.createGeometryKey(view, pos, state, random);
    }

    @Override
    public Material.Baked particleMaterial(BlockAndTintGetter view, BlockPos pos, BlockState state) {
        return wrapped.particleMaterial(view, pos, state);
    }

    @Override
    public int materialFlags(BlockAndTintGetter view, BlockPos pos, BlockState state, RandomSource random) {
        return wrapped.materialFlags(view, pos, state, random);
    }

    @Override
    public boolean hasMaterialFlag(BlockAndTintGetter view, BlockPos pos, BlockState state, RandomSource random, int flag) {
        return wrapped.hasMaterialFlag(view, pos, state, random, flag);
    }
}
