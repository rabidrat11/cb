package rabidrat.cb.mixin;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import rabidrat.cb.remap.RemapModelWrapper;
import rabidrat.cb.remap.RemapShapes;
import net.minecraft.client.renderer.block.BlockStateModelSet;
import net.minecraft.client.renderer.block.dispatch.BlockStateModel;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;

/**
 * Keep Block Shape: every block model is wrapped, so a remapped stair, slab, fence or wall can be drawn in its source's
 * shape with its target's texture ({@link RemapModelWrapper}). Ported from cosmetic-blocks' BlockModelShaperMixin.
 *
 * <p>Around the whole method, so the model wrapped is the one other mods answer with: Optimized Block Entities gives
 * chests their model here, and wrapping vanilla's empty one instead made them invisible.
 */
@Mixin(BlockStateModelSet.class)
public abstract class RemapModelSetMixin {
    @WrapMethod(method = "get")
    private BlockStateModel cb$wrap(BlockState state, Operation<BlockStateModel> original) {
        BlockStateModel model = original.call(state);
        return model == null || model instanceof RemapModelWrapper || !RemapShapes.shaping() ? model : new RemapModelWrapper(model);
    }
}
