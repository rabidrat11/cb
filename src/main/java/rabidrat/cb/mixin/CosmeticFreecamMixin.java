package rabidrat.cb.mixin;

import rabidrat.cb.blocks.Freecam;
import net.minecraft.client.Camera;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * The freecam's view, ported from cosmetic-blocks' CameraMixin: once the camera is placed on the player, and before the
 * field of view and the culling frustum are worked out from it, it is moved to the freecam. Away from the player it is
 * marked detached, so the player is drawn where they stand. Only the camera moves: the player's position and rotation
 * are not touched, so nothing they send changes.
 */
@Mixin(Camera.class)
public abstract class CosmeticFreecamMixin {
    @Shadow private boolean detached;
    @Shadow private @Nullable Level level;
    @Shadow private @Nullable Entity entity;

    @Shadow protected abstract void setRotation(float yRot, float xRot);

    @Shadow protected abstract void setPosition(Vec3 position);

    @Shadow public abstract float getCameraEntityPartialTicks(DeltaTracker deltaTracker);

    @Inject(method = "update", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/Camera;calculateFov(F)F"))
    private void cb$cosmeticFreecam(DeltaTracker deltaTracker, CallbackInfo ci) {
        if (!Freecam.active() || (Object) this != Minecraft.getInstance().gameRenderer.mainCamera()) return;
        Vec3 position = Freecam.position(getCameraEntityPartialTicks(deltaTracker));
        setRotation(Freecam.yaw(), Freecam.pitch());
        setPosition(position);
        Entity viewer = entity;
        detached = viewer == null || !viewer.getBoundingBox().inflate(0.3).contains(position);
    }

    /** No first-person effects (the hand, fire, the inside of a block) and no cave culling from inside a solid block. */
    @Inject(method = "extractRenderState", at = @At("TAIL"))
    private void cb$cosmeticFreecamState(CameraRenderState state, DeltaTracker deltaTracker, CallbackInfo ci) {
        if (!Freecam.active() || (Object) this != Minecraft.getInstance().gameRenderer.mainCamera()) return;
        state.isFirstPerson = false;
        Level world = level;
        if (world != null && world.getBlockState(state.blockPos).isSolidRender()) state.smartCull = false;
    }
}
