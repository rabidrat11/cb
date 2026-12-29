package rabidrat.cb.mixin;

import rabidrat.cb.blocks.CosmeticBlocks;
import rabidrat.cb.blocks.CosmeticLight;
import rabidrat.cb.remap.RemapBlockEntities;
import net.minecraft.client.renderer.chunk.RenderSectionRegion;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.LightLayer;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Cosmetic blocks and block remaps in vanilla's chunk builder: every block the section build reads (its own and its
 * neighbours, for culling and connections) is read as what it is drawn as ({@link CosmeticBlocks#drawnAt}), and its
 * light as the drawn block would have it ({@link CosmeticLight}, which {@link LightMixin} asks). Ported from
 * cosmetic-blocks' RenderSectionRegionMixin.
 */
@Mixin(RenderSectionRegion.class)
public abstract class RemapRenderSectionRegionMixin implements CosmeticLight.View {
    /** Set while {@link CosmeticLight} reads the world's own block. A region is built on one thread. */
    @Unique
    private boolean cb$real;

    @Inject(method = "getBlockState", at = @At("RETURN"), cancellable = true)
    private void cb$remap(BlockPos pos, CallbackInfoReturnable<BlockState> cir) {
        if (cb$real) return;
        RenderSectionRegion region = (RenderSectionRegion) (Object) this;
        BlockState drawn = CosmeticBlocks.drawnAt(cir.getReturnValue(), pos.getX(), pos.getY(), pos.getZ(),
            (nx, ny, nz) -> region.getBlockState(new BlockPos(nx, ny, nz)));
        if (drawn != null) cir.setReturnValue(drawn);
    }

    /** A block drawn through a block entity the world doesn't have here gets a stand-in ({@link RemapBlockEntities}). */
    @Inject(method = "getBlockEntity", at = @At("RETURN"), cancellable = true)
    private void cb$standIn(BlockPos pos, CallbackInfoReturnable<BlockEntity> cir) {
        cir.setReturnValue(RemapBlockEntities.at(this, cir.getReturnValue(), pos.getX(), pos.getY(), pos.getZ()));
    }

    @Override
    public BlockState cbRealState(int x, int y, int z) {
        cb$real = true;
        try {
            return ((RenderSectionRegion) (Object) this).getBlockState(new BlockPos(x, y, z));
        } finally {
            cb$real = false;
        }
    }

    @Override
    public BlockState cbDrawnState(int x, int y, int z) {
        return ((RenderSectionRegion) (Object) this).getBlockState(new BlockPos(x, y, z));
    }

    @Override
    public int cbStoredLight(LightLayer layer, int x, int y, int z) {
        return ((RenderSectionRegion) (Object) this).getBrightness(layer, new BlockPos(x, y, z));
    }
}
