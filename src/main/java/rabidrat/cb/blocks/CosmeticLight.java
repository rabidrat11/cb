package rabidrat.cb.blocks;

import net.minecraft.core.Direction;
import net.minecraft.world.level.LightLayer;
import net.minecraft.world.level.block.state.BlockState;

/**
 * Light where a block is drawn see-through but is solid in the world (a cosmetic block, or a remap).
 * The light engine runs on the real blocks, so inside a real solid block the light is 0, and every face lit from there
 * (the floor under a stone block drawn as glass) comes out black. The chunk builders read the light here instead: at such
 * a block, the light the drawn block would have had, the brightest neighbour's less what the drawn block takes (sky light
 * straight down through a clear block keeps full strength), the way the light engine spreads light into an open block.
 * Neighbours drawn the same way are worked out the same, {@link #DEPTH} deep, so a wall two thick drawn as glass lights too.
 */
public final class CosmeticLight {
    private CosmeticLight() {}

    private static final int DEPTH = 2;
    private static final Direction[] DIRECTIONS = Direction.values();

    /** A chunk builder's view of a position: the world's block, what it is drawn as, and the light engine's value. */
    public interface View {
        BlockState cbRealState(int x, int y, int z);

        BlockState cbDrawnState(int x, int y, int z);

        int cbStoredLight(LightLayer layer, int x, int y, int z);
    }

    /** The light a chunk builder draws {@code (x, y, z)} with. Any thread. */
    public static int brightness(View view, LightLayer layer, int x, int y, int z) {
        return CosmeticBlocks.redrawing() ? at(view, layer, x, y, z, DEPTH) : view.cbStoredLight(layer, x, y, z);
    }

    private static int at(View view, LightLayer layer, int x, int y, int z, int depth) {
        int stored = view.cbStoredLight(layer, x, y, z);
        if (stored >= 15 || depth == 0) return stored;
        BlockState real = view.cbRealState(x, y, z);
        if (real.getLightDampening() < 15) return stored;
        BlockState drawn = view.cbDrawnState(x, y, z);
        if (drawn == real || drawn.getLightDampening() >= 15) return stored;
        int taken = Math.max(1, drawn.getLightDampening());
        int best = stored;
        for (Direction d : DIRECTIONS) {
            int near = at(view, layer, x + d.getStepX(), y + d.getStepY(), z + d.getStepZ(), depth - 1);
            int through = layer == LightLayer.SKY && d == Direction.UP && near == 15 && taken == 1 ? 15 : near - taken;
            if (through > best) best = through;
        }
        return best;
    }
}
