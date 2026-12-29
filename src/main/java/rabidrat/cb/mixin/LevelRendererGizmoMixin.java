package rabidrat.cb.mixin;

import rabidrat.cb.render.WorldGizmos;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.gizmos.Gizmos;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Lets {@link WorldGizmos} add this frame's boxes to the render thread's gizmos, which the same render then draws. */
@Mixin(LevelRenderer.class)
public abstract class LevelRendererGizmoMixin {
    @Inject(method = "render", at = @At("HEAD"))
    private void cb$emitGizmos(CallbackInfo ci) {
        try (Gizmos.TemporaryCollection ignored = ((LevelRenderer) (Object) this).collectPerFrameRenderThreadGizmos()) {
            WorldGizmos.emit();
        }
    }
}
