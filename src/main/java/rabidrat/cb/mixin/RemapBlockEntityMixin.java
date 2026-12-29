package rabidrat.cb.mixin;

import rabidrat.cb.remap.RemapBlockEntities;
import net.minecraft.world.level.block.entity.BlockEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;

/** Block Remaps: the light a stand-in block entity is drawn with ({@link RemapBlockEntities}). */
@Mixin(BlockEntity.class)
public abstract class RemapBlockEntityMixin implements RemapBlockEntities.StandIn {
    @Unique
    private int cb$light = -1;

    @Override
    public int cbLight() {
        return cb$light;
    }

    @Override
    public void cbLight(int light) {
        cb$light = light;
    }
}
