package rabidrat.cb.mixin;

import rabidrat.cb.blocks.CosmeticBlocks;
import net.minecraft.client.Minecraft;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Pick block over a cosmetic block makes it Cosmetic Blocks' brush instead of picking the real block (which would
 * ask the server for an item). Ported from cosmetic-blocks' MinecraftPickBlockMixin.
 */
@Mixin(Minecraft.class)
public abstract class CosmeticPickMixin {
    @Inject(method = "pickBlockOrEntity", at = @At("HEAD"), cancellable = true)
    private void cb$pickCosmetic(CallbackInfo ci) {
        if (CosmeticBlocks.onPickBlock()) ci.cancel();
    }
}
