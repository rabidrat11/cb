package rabidrat.cb.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import rabidrat.cb.blocks.CosmeticBlocks;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

/**
 * A remapped (or cosmetic) block's particles and mining sound are its target's: the break particles (level event 2001) and the
 * crack particles and hit sound while mining, which since 26.3 both come from one state lookup. So are the ones a block
 * gives off by itself: a remapped end portal stops smoking. Ported from cosmetic-blocks' ClientLevelMixin.
 */
@Mixin(ClientLevel.class)
public abstract class RemapBlockEffectsMixin {
    @ModifyVariable(method = "addDestroyBlockEffect", at = @At("HEAD"), argsOnly = true)
    private BlockState cb$remapDestroyParticles(BlockState state, BlockPos pos, BlockState argument) {
        return CosmeticBlocks.effectState(pos, state);
    }

    @WrapOperation(method = "addBreakingBlockEffects", at = @At(value = "INVOKE",
        target = "Lnet/minecraft/client/multiplayer/ClientLevel;getBlockState(Lnet/minecraft/core/BlockPos;)Lnet/minecraft/world/level/block/state/BlockState;"))
    private BlockState cb$remapBreakingEffects(ClientLevel level, BlockPos pos, Operation<BlockState> original) {
        return CosmeticBlocks.effectState(pos, original.call(level, pos));
    }

    @WrapOperation(method = "doAnimateTick", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/level/block/Block;animateTick("
        + "Lnet/minecraft/world/level/block/state/BlockState;Lnet/minecraft/world/level/Level;Lnet/minecraft/core/BlockPos;"
        + "Lnet/minecraft/util/RandomSource;)V"))
    private void cb$remapAmbientEffects(Block block, BlockState state, Level level, BlockPos pos, RandomSource random, Operation<Void> original) {
        BlockState drawn = CosmeticBlocks.effectState(pos, state);
        original.call(drawn.getBlock(), drawn, level, pos, random);
    }
}
