package rabidrat.cb.mixin;

import rabidrat.cb.blocks.CosmeticBlocks;
import rabidrat.cb.remap.GlobalRemap;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.shapes.Shapes;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Keep Block Shape: a face against or of a part block is kept, since a see-through remap may be drawn in a stair's
 * shape while it reports a full block. {@link rabidrat.cb.remap.RemapModelWrapper} culls such faces itself, with
 * the positions this check has no access to. Ported from cosmetic-blocks' BlockFaceCullingMixin; off without remaps.
 */
@Mixin(Block.class)
public abstract class RemapFaceCullingMixin {
    @Inject(method = "shouldRenderFace", at = @At("HEAD"), cancellable = true)
    private static void cb$keepPartFaces(BlockState state, BlockState neighbour, Direction direction, CallbackInfoReturnable<Boolean> cir) {
        if (!GlobalRemap.keepShape() && !CosmeticBlocks.keepsBlockSize()) return;
        if (neighbour.getFaceOcclusionShape(direction.getOpposite()) != Shapes.block() || state.getFaceOcclusionShape(direction) != Shapes.block()) {
            cir.setReturnValue(true);
        }
    }
}
