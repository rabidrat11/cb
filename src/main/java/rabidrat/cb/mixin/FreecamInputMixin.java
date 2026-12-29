package rabidrat.cb.mixin;

import net.minecraft.client.Minecraft;
import net.minecraft.client.player.ClientInput;
import net.minecraft.client.player.KeyboardInput;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.entity.player.Input;
import net.minecraft.world.phys.Vec2;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import rabidrat.cb.blocks.Freecam;

/** While the freecam flies on the movement keys, the player stands still, as if no key were down. */
@Mixin(KeyboardInput.class)
public abstract class FreecamInputMixin extends ClientInput {
    @Inject(method = "tick", at = @At("RETURN"))
    private void cb$holdPlayer(CallbackInfo ci) {
        LocalPlayer player = Minecraft.getInstance().player;
        if (player == null || player.input != this || !Freecam.holdsPlayer()) return;
        keyPresses = Input.EMPTY;
        moveVector = Vec2.ZERO;
    }
}
