package rabidrat.cb.mixin;

import net.minecraft.core.BlockPos;
import net.minecraft.util.LightCoordsUtil;
import net.minecraft.world.level.BlockAndLightGetter;
import net.minecraft.world.level.LightLayer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import rabidrat.cb.blocks.CosmeticBlocks;
import rabidrat.cb.blocks.CosmeticLight;

/**
 * Vanilla's chunk builder reads a position's light through here once and keeps it: a block drawn see-through is lit as
 * one ({@link CosmeticLight}). {@code lambda$static$0} is the body of {@code BrightnessGetter.DEFAULT}.
 */
@Mixin(LightCoordsUtil.BrightnessGetter.class)
public interface LightMixin {
    @Inject(method = "lambda$static$0", at = @At("RETURN"), cancellable = true)
    private static void cb$drawnLight(BlockAndLightGetter level, BlockPos pos, CallbackInfoReturnable<Integer> cir) {
        if (!CosmeticBlocks.redrawing() || !(level instanceof CosmeticLight.View view)) return;
        cir.setReturnValue(LightCoordsUtil.pack(CosmeticLight.brightness(view, LightLayer.BLOCK, pos.getX(), pos.getY(), pos.getZ()),
            CosmeticLight.brightness(view, LightLayer.SKY, pos.getX(), pos.getY(), pos.getZ())));
    }
}
