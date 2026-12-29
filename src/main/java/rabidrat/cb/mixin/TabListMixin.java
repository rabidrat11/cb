package rabidrat.cb.mixin;

import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.network.protocol.game.ClientboundPlayerInfoUpdatePacket;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import rabidrat.cb.dungeon.Dungeon;

/** Tells {@link Dungeon} when the server has changed the tab list, which names the place the player is in. */
@Mixin(ClientPacketListener.class)
public abstract class TabListMixin {
    @Inject(method = "handlePlayerInfoUpdate", at = @At("TAIL"))
    private void cb$tabListChanged(ClientboundPlayerInfoUpdatePacket packet, CallbackInfo ci) {
        Dungeon.onTabList(packet);
    }
}
