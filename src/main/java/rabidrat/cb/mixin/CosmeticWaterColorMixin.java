package rabidrat.cb.mixin;

import rabidrat.cb.blocks.CosmeticBlocks;
import net.minecraft.client.renderer.BiomeColors;
import net.minecraft.client.renderer.block.BlockAndTintGetter;
import net.minecraft.core.BlockPos;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Cosmetic Blocks' Custom Water Color in place of the biome's. Ported from cosmetic-blocks' BiomeColorsMixin. */
@Mixin(BiomeColors.class)
public abstract class CosmeticWaterColorMixin {
    @Inject(method = "getAverageWaterColor", at = @At("HEAD"), cancellable = true)
    private static void cb$waterColor(BlockAndTintGetter level, BlockPos pos, CallbackInfoReturnable<Integer> cir) {
        Integer color = CosmeticBlocks.waterColor();
        if (color != null) cir.setReturnValue(color);
    }
}
