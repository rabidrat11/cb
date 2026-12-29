package rabidrat.cb.mixin;

import rabidrat.cb.blocks.CosmeticBlocks;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

/**
 * Footsteps on a remapped (or cosmetic) block sound like its target. Client side only: in singleplayer the integrated server moves
 * entities through the same code. Ported from cosmetic-blocks' EntityStepSoundMixin.
 */
@Mixin(Entity.class)
public abstract class RemapStepSoundMixin {
    @ModifyVariable(method = "playStepSound", at = @At("HEAD"), argsOnly = true)
    private BlockState cb$remapStepSound(BlockState state, BlockPos pos, BlockState argument) {
        if (!((Entity) (Object) this).level().isClientSide()) return state;
        return CosmeticBlocks.effectState(pos, state);
    }
}
