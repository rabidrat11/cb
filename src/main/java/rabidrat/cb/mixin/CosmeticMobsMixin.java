package rabidrat.cb.mixin;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import rabidrat.cb.mobs.CosmeticMobs;
import net.minecraft.client.renderer.entity.EntityRenderDispatcher;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** Cosmetic Mobs: what is read from a mob in the world to draw it by is swapped for another mob's. Menus read mobs elsewhere. */
@Mixin(EntityRenderDispatcher.class)
public abstract class CosmeticMobsMixin {
    @ModifyReturnValue(method = "extractEntity", at = @At("RETURN"))
    private EntityRenderState cb$cosmeticMob(EntityRenderState state, Entity entity, float partialTick) {
        return CosmeticMobs.swapped(entity, state, partialTick);
    }
}
