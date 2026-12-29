package rabidrat.cb.mixin;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import rabidrat.cb.remap.RemapBlockEntities;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderDispatcher;
import net.minecraft.client.renderer.blockentity.state.BlockEntityRenderState;
import net.minecraft.client.renderer.feature.ModelFeatureRenderer;
import net.minecraft.world.level.block.entity.BlockEntity;
import org.jspecify.annotations.Nullable;
import org.spongepowered.asm.mixin.Mixin;

/**
 * Block Remaps: a block entity is drawn as the block its position is drawn as, or not at all
 * ({@link RemapBlockEntities#extract}). Vanilla and Sodium both read every block entity's look through this method.
 */
@Mixin(BlockEntityRenderDispatcher.class)
public abstract class RemapBlockEntityDrawMixin {
    @WrapMethod(method = "tryExtractRenderState")
    private <E extends BlockEntity, S extends BlockEntityRenderState> @Nullable S cb$drawnBlock(
            E blockEntity, float partialTicks, ModelFeatureRenderer.@Nullable CrumblingOverlay breakProgress, boolean global, Operation<S> original) {
        return RemapBlockEntities.extract(blockEntity, () -> original.call(blockEntity, partialTicks, breakProgress, global));
    }
}
