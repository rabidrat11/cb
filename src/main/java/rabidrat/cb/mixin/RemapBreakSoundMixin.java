package rabidrat.cb.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import rabidrat.cb.blocks.CosmeticBlocks;
import net.minecraft.client.renderer.LevelEventHandler;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/**
 * A remapped (or cosmetic) block breaks with its target's sound: level event 2001 (block destroyed) reads it from the real block.
 * Its particles are {@link RemapBlockEffectsMixin}'s. Ported from cosmetic-blocks' LevelEventHandlerMixin.
 */
@Mixin(LevelEventHandler.class)
public abstract class RemapBreakSoundMixin {
    @WrapOperation(method = "levelEvent", at = @At(value = "INVOKE",
        target = "Lnet/minecraft/world/level/block/state/BlockState;getSoundType()Lnet/minecraft/world/level/block/SoundType;"))
    private SoundType cb$remapBreakSound(BlockState state, Operation<SoundType> original, @Local(argsOnly = true) BlockPos pos) {
        return original.call(CosmeticBlocks.effectState(pos, state));
    }
}
