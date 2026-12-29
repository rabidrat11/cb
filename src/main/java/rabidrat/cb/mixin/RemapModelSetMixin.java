package rabidrat.cb.mixin;

import rabidrat.cb.remap.RemapShapes;
import rabidrat.cb.remap.RemapModelWrapper;
import net.minecraft.client.renderer.block.BlockStateModelSet;
import net.minecraft.client.renderer.block.dispatch.BlockStateModel;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Keep Block Shape: every block model is wrapped, so a remapped stair, slab, fence or wall can be drawn in its source's
 * shape with its target's texture ({@link RemapModelWrapper}). Ported from cosmetic-blocks' BlockModelShaperMixin.
 */
@Mixin(BlockStateModelSet.class)
public abstract class RemapModelSetMixin {
    @Inject(method = "get", at = @At("RETURN"), cancellable = true)
    private void cb$wrap(BlockState state, CallbackInfoReturnable<BlockStateModel> cir) {
        if (!RemapShapes.shaping()) return;
        BlockStateModel model = cir.getReturnValue();
        if (model != null && !(model instanceof RemapModelWrapper)) cir.setReturnValue(new RemapModelWrapper(model));
    }
}
