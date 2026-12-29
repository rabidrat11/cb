package rabidrat.cb.blocks;

import rabidrat.cb.render.WorldGizmos;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.List;

/**
 * The world-edit selection box and the Show Replaced Blocks wireframes, ported from cosmetic-blocks
 * (cosmetic/CosmeticRenderer.kt), plus the ruler's preview. The wireframes are worked out once a tick (only inside
 * the selection and Overlay Range) and drawn every frame. It only draws: nothing is sent.
 */
final class CosmeticRenderer {
    private CosmeticRenderer() {}

    private static final CosmeticBlocksSettings settings = CosmeticBlocksSettings.INSTANCE;

    private static volatile List<BlockPos> overlay = List.of();

    static void register() {
        WorldGizmos.register(CosmeticRenderer::emit);
    }

    /** Per tick: the cosmetic blocks to outline. */
    static void tick() {
        BlockPos p1 = WorldEditMode.pos1(), p2 = WorldEditMode.pos2();
        LocalPlayer player = Minecraft.getInstance().player;
        if (!settings.isEnabled() || !settings.showReplacedBlocks.get() || p1 == null || p2 == null || player == null || !ReplacementCache.hasActive()) {
            overlay = List.of();
            return;
        }
        int minX = Math.min(p1.getX(), p2.getX()), maxX = Math.max(p1.getX(), p2.getX());
        int minY = Math.min(p1.getY(), p2.getY()), maxY = Math.max(p1.getY(), p2.getY());
        int minZ = Math.min(p1.getZ(), p2.getZ()), maxZ = Math.max(p1.getZ(), p2.getZ());
        double range = settings.overlayRange.get();
        double rangeSq = range * range;
        List<BlockPos> out = new ArrayList<>();
        for (long packed : ReplacementCache.active.keySet()) {
            int x = BlockPos.getX(packed), y = BlockPos.getY(packed), z = BlockPos.getZ(packed);
            if (x < minX || x > maxX || y < minY || y > maxY || z < minZ || z > maxZ) continue;
            double dx = x + 0.5 - player.getX(), dy = y + 0.5 - player.getY(), dz = z + 0.5 - player.getZ();
            if (dx * dx + dy * dy + dz * dz <= rangeSq) out.add(new BlockPos(x, y, z));
        }
        overlay = List.copyOf(out);
    }

    private static void emit() {
        if (!settings.isEnabled() || Minecraft.getInstance().level == null) return;
        Ruler.emitGizmos();
        BlockPos p1 = WorldEditMode.pos1(), p2 = WorldEditMode.pos2();
        if (p1 != null && p2 != null) {
            AABB box = new AABB(Math.min(p1.getX(), p2.getX()), Math.min(p1.getY(), p2.getY()), Math.min(p1.getZ(), p2.getZ()),
                Math.max(p1.getX(), p2.getX()) + 1, Math.max(p1.getY(), p2.getY()) + 1, Math.max(p1.getZ(), p2.getZ()) + 1);
            WorldGizmos.box(box.getMinPosition(), new Vec3(box.getXsize(), box.getYsize(), box.getZsize()), 0x264DFF4D, 0xCC4DFF4D, 2f, true);
        } else if (p1 != null || p2 != null) {
            WorldGizmos.box(Vec3.atLowerCornerOf(p1 != null ? p1 : p2), new Vec3(1, 1, 1), 0, 0xCCFFFF00, 2f, true);
        }
        List<BlockPos> blocks = overlay;
        if (blocks.isEmpty()) return;
        // The overlay colour at 60% alpha, as cosmetic-blocks drew it.
        int color = 0x99000000 | settings.overlayColor.get();
        Vec3 one = new Vec3(1, 1, 1);
        for (BlockPos pos : blocks) WorldGizmos.box(Vec3.atLowerCornerOf(pos), one, 0, color, 1f, true);
    }
}
