package rabidrat.cb.mixin;

import rabidrat.cb.blocks.CosmeticBlocks;
import rabidrat.cb.remap.RemapBlockEntities;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.TheEndGatewayBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Block Remaps: an end gateway shows the faces the blocks drawn around it leave open, not the ones the world's blocks
 * do. The faces between two gateways are left out, since a lake remapped to gateways has thousands and none can be seen.
 */
@Mixin(TheEndGatewayBlockEntity.class)
public abstract class RemapGatewayFacesMixin {
    @Inject(method = "shouldRenderFace", at = @At("HEAD"), cancellable = true)
    private void cb$drawnNeighbour(Direction direction, CallbackInfoReturnable<Boolean> cir) {
        TheEndGatewayBlockEntity gateway = (TheEndGatewayBlockEntity) (Object) this;
        Level level = gateway.getLevel();
        if (level == null || !level.isClientSide() || level != Minecraft.getInstance().level || !CosmeticBlocks.redrawing()) return;
        BlockPos next = gateway.getBlockPos().relative(direction);
        BlockState near = RemapBlockEntities.drawnIn(level, next);
        cir.setReturnValue(!near.isSolidRender() && !near.is(Blocks.END_GATEWAY));
    }
}
