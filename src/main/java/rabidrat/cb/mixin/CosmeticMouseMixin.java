package rabidrat.cb.mixin;

import rabidrat.cb.blocks.CosmeticBlocks;
import rabidrat.cb.blocks.Freecam;
import net.minecraft.client.MouseHandler;
import net.minecraft.client.input.MouseButtonInfo;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Cosmetic Blocks' mouse, ported from cosmetic-blocks' MouseHandlerMixin. A press used by Edit Mode, World Edit, the
 * ruler or the freecam is taken here, before any key mapping sees it, so vanilla never attacks, uses or picks with it
 * and nothing is sent. While the freecam is on, the mouse turns the freecam instead of the player and the wheel sets
 * its speed; with the ruler on, the wheel sets the ruler's reach.
 */
@Mixin(MouseHandler.class)
public abstract class CosmeticMouseMixin {
    @Shadow private double accumulatedDX;
    @Shadow private double accumulatedDY;

    @Inject(method = "onButton", at = @At("HEAD"), cancellable = true)
    private void cb$cosmeticClick(long handle, MouseButtonInfo info, int action, CallbackInfo ci) {
        if (CosmeticBlocks.onMouseButton(info.button(), action)) ci.cancel();
    }

    @Inject(method = "turnPlayer", at = @At("HEAD"), cancellable = true)
    private void cb$turnFreecam(double movementTime, CallbackInfo ci) {
        if (!Freecam.active()) return;
        // handleAccumulatedMovement clears these after this call, as it does after turning the player.
        Freecam.turn(accumulatedDX, accumulatedDY);
        ci.cancel();
    }

    @Inject(method = "onScroll", at = @At("HEAD"), cancellable = true)
    private void cb$cosmeticScroll(long handle, double xoffset, double yoffset, CallbackInfo ci) {
        if (CosmeticBlocks.onScroll(yoffset)) ci.cancel();
    }
}
