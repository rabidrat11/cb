package rabidrat.cb.mixin;

import rabidrat.cb.blocks.CosmeticBlocks;
import rabidrat.cb.remap.GlobalRemap;
import rabidrat.cb.remap.RemapShapes;
import net.minecraft.client.renderer.block.BlockAndTintGetter;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.IronBarsBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.shapes.Shapes;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Keep Block Shape under Sodium, which decides face culling in its render context: a full glass block next to glass
 * drawn in a stair's shape keeps the shared face (the stair's step gap shows it), connected glass and panes still
 * cull, and faces against part blocks are kept. Skipped without Sodium. Ported from cosmetic-blocks'
 * SodiumBlockOcclusionMixin.
 */
@Pseudo
@Mixin(targets = "net.caffeinemc.mods.sodium.client.render.model.AbstractBlockRenderContext", remap = false)
public abstract class RemapSodiumOcclusionMixin {
    @Shadow(remap = false) protected BlockState state;
    @Shadow(remap = false) protected BlockPos pos;
    @Shadow(remap = false) protected BlockAndTintGetter level;

    @Inject(method = "shouldDrawSide(Lnet/minecraft/core/Direction;)Z", at = @At("HEAD"), cancellable = true, require = 0, remap = false)
    private void cb$remapCulling(Direction direction, CallbackInfoReturnable<Boolean> cir) {
        if (!GlobalRemap.keepShape() && !CosmeticBlocks.keepsBlockSize()) return;
        BlockState self = this.state;
        BlockPos selfPos = this.pos;
        if (self == null || selfPos == null || this.level == null) return;
        BlockPos adjacentPos = selfPos.relative(direction);
        BlockState adjacent = this.level.getBlockState(adjacentPos);
        boolean adjacentShaped = RemapShapes.originalShapeAt(adjacentPos.getX(), adjacentPos.getY(), adjacentPos.getZ()) != null;
        if (self.skipRendering(adjacent, direction)) {
            boolean selfShaped = RemapShapes.originalShapeAt(selfPos.getX(), selfPos.getY(), selfPos.getZ()) != null;
            cir.setReturnValue(adjacentShaped && !selfShaped);
            return;
        }
        if (self.getBlock() == adjacent.getBlock() && self.getBlock() instanceof IronBarsBlock) {
            cir.setReturnValue(adjacentShaped || RemapShapes.originalShapeAt(selfPos.getX(), selfPos.getY(), selfPos.getZ()) != null);
            return;
        }
        if (adjacent.getFaceOcclusionShape(direction.getOpposite()) != Shapes.block()) cir.setReturnValue(true);
    }
}
