package rabidrat.cb.mixin;

import rabidrat.cb.blocks.CosmeticBlocks;
import rabidrat.cb.blocks.CosmeticLight;
import rabidrat.cb.remap.RemapBlockEntities;
import net.minecraft.client.renderer.block.BlockAndTintGetter;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.LightLayer;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Cosmetic blocks and block remaps in Sodium's chunk builder, which reads blocks through its own {@code LevelSlice}. Its
 * {@code getBlockState(BlockPos)} only calls {@code getBlockState(int, int, int)} (Sodium 0.9.4 for 26.3), so this one
 * injection covers both. Its light reads ({@code getBrightness}, which Sodium's lighter goes through) give the light the
 * drawn block would have ({@link CosmeticLight}). Skipped when Sodium isn't installed. Ported from cosmetic-blocks'
 * SodiumLevelSliceMixin.
 */
@Pseudo
@Mixin(targets = "net.caffeinemc.mods.sodium.client.world.LevelSlice", remap = false)
public abstract class RemapSodiumLevelSliceMixin implements CosmeticLight.View {
    /** Set while {@link CosmeticLight} reads the world's own block, or the slice's own light. A slice is built on one thread. */
    @Unique
    private boolean cb$real, cb$stored;

    @Inject(method = "getBlockState(III)Lnet/minecraft/world/level/block/state/BlockState;", at = @At("RETURN"), cancellable = true,
        require = 0)
    private void cb$remap(int x, int y, int z, CallbackInfoReturnable<BlockState> cir) {
        if (cb$real) return;
        BlockAndTintGetter slice = (BlockAndTintGetter) (Object) this;
        BlockState drawn = CosmeticBlocks.drawnAt(cir.getReturnValue(), x, y, z, (nx, ny, nz) -> slice.getBlockState(new BlockPos(nx, ny, nz)));
        if (drawn != null) cir.setReturnValue(drawn);
    }

    /** A block drawn through a block entity the world doesn't have here gets a stand-in ({@link RemapBlockEntities}). */
    @Inject(method = "getBlockEntity(III)Lnet/minecraft/world/level/block/entity/BlockEntity;", at = @At("RETURN"), cancellable = true,
        require = 0)
    private void cb$standIn(int x, int y, int z, CallbackInfoReturnable<BlockEntity> cir) {
        cir.setReturnValue(RemapBlockEntities.at(this, cir.getReturnValue(), x, y, z));
    }

    @Inject(method = "getBrightness(Lnet/minecraft/world/level/LightLayer;Lnet/minecraft/core/BlockPos;)I", at = @At("HEAD"),
        cancellable = true, require = 0)
    private void cb$light(LightLayer layer, BlockPos pos, CallbackInfoReturnable<Integer> cir) {
        if (cb$stored || !CosmeticBlocks.redrawing()) return;
        cir.setReturnValue(CosmeticLight.brightness(this, layer, pos.getX(), pos.getY(), pos.getZ()));
    }

    @Override
    public BlockState cbRealState(int x, int y, int z) {
        cb$real = true;
        try {
            return ((BlockAndTintGetter) (Object) this).getBlockState(new BlockPos(x, y, z));
        } finally {
            cb$real = false;
        }
    }

    @Override
    public BlockState cbDrawnState(int x, int y, int z) {
        return ((BlockAndTintGetter) (Object) this).getBlockState(new BlockPos(x, y, z));
    }

    @Override
    public int cbStoredLight(LightLayer layer, int x, int y, int z) {
        cb$stored = true;
        try {
            return ((BlockAndTintGetter) (Object) this).getBrightness(layer, new BlockPos(x, y, z));
        } finally {
            cb$stored = false;
        }
    }
}
