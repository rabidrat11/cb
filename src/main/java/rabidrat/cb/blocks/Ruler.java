package rabidrat.cb.blocks;

import rabidrat.cb.util.ChatUtil;
import rabidrat.cb.render.WorldGizmos;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.gizmos.GizmoStyle;
import net.minecraft.gizmos.Gizmos;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;

/**
 * The ruler, ported from cosmetic-blocks (cosmetic/Ruler.kt): a straight line of brush blocks between two points. A
 * right click sets the start (the block looked at, or the point at the ruler's reach in the air), the line to where
 * you look now is previewed, and a second right click places exactly the previewed blocks; a left click cancels. The
 * scroll wheel sets the reach in the air. It only draws and stores cosmetic blocks; nothing is sent.
 */
public final class Ruler {
    private Ruler() {}

    private static final double MIN_REACH = 1.0;
    private static final double MAX_REACH = 100.0;

    private static boolean active;
    private static @Nullable BlockPos start;
    private static volatile List<BlockPos> preview = List.of();
    private static volatile @Nullable BlockPos reachTarget;
    private static double airReach = 4.0;

    public static boolean active() {
        return active;
    }

    /** The keybind's toggle; does nothing while Cosmetic Blocks is off. */
    public static void toggle() {
        if (!CosmeticBlocksSettings.INSTANCE.isEnabled()) return;
        active = !active;
        if (!active) reset();
        ChatUtil.send(active ? "ruler on (reach " + (int) airReach + ")" : "ruler off");
    }

    static void stop() {
        active = false;
        reset();
    }

    private static void reset() {
        start = null;
        preview = List.of();
        reachTarget = null;
    }

    /** The scroll wheel while the ruler is on: changes the reach in the air. Returns whether it was used. */
    public static boolean onScroll(double amount) {
        if (!active || Minecraft.getInstance().gui.screen() != null) return false;
        airReach = Math.clamp(airReach + amount, MIN_REACH, MAX_REACH);
        ChatUtil.send("ruler reach: " + (int) airReach);
        return true;
    }

    static void tick() {
        if (!active || Minecraft.getInstance().gui.screen() != null) return;
        reachTarget = airTarget();
        BlockPos from = start;
        if (from == null) return;
        BlockPos to = target();
        if (to != null) preview = line(from, to);
    }

    static void onRightClick() {
        if (start == null) {
            BlockPos to = target();
            if (to == null) return;
            start = to;
            ChatUtil.send("ruler: start set at " + to.getX() + ", " + to.getY() + ", " + to.getZ());
            return;
        }
        List<BlockPos> blocks = preview;
        if (blocks.isEmpty()) return;
        boolean phantom = CosmeticBlocksSettings.INSTANCE.placeMode.get();
        for (BlockPos pos : blocks) ReplacementStore.set(pos, EditMode.brush(), phantom);
        ChatUtil.send("ruler: placed " + blocks.size() + " blocks");
        start = null;
        preview = List.of();
    }

    static void onLeftClick() {
        if (start == null) return;
        start = null;
        preview = List.of();
        ChatUtil.send("ruler: cancelled");
    }

    /** The reach marker before a start is set, then the previewed line. Per frame. */
    static void emitGizmos() {
        if (!active) return;
        BlockPos reach = reachTarget;
        if (reach != null && start == null) WorldGizmos.box(Vec3.atLowerCornerOf(reach), new Vec3(1, 1, 1), 0, 0x9980FF80, 1f, true);
        GizmoStyle fill = GizmoStyle.fill(0x59FFFFFF);
        for (BlockPos pos : preview) Gizmos.cuboid(pos, fill).setAlwaysOnTop();
    }

    private static @Nullable BlockPos target() {
        Minecraft mc = Minecraft.getInstance();
        if (mc.hitResult instanceof BlockHitResult hit && hit.getType() == HitResult.Type.BLOCK) return hit.getBlockPos();
        return airTarget();
    }

    private static @Nullable BlockPos airTarget() {
        LocalPlayer player = Minecraft.getInstance().player;
        if (player == null) return null;
        Vec3 eye = player.getEyePosition(1f);
        return BlockPos.containing(eye.add(player.getLookAngle().scale(airReach)));
    }

    /** The blocks of a 3D Bresenham line from {@code from} to {@code to}, both ends included. */
    static List<BlockPos> line(BlockPos from, BlockPos to) {
        List<BlockPos> out = new ArrayList<>();
        int x = from.getX(), y = from.getY(), z = from.getZ();
        int dx = Math.abs(to.getX() - x), dy = Math.abs(to.getY() - y), dz = Math.abs(to.getZ() - z);
        int sx = to.getX() > x ? 1 : -1, sy = to.getY() > y ? 1 : -1, sz = to.getZ() > z ? 1 : -1;
        if (dx >= dy && dx >= dz) {
            int ey = 2 * dy - dx, ez = 2 * dz - dx;
            for (int i = 0; i <= dx; i++) {
                out.add(new BlockPos(x, y, z));
                if (ey >= 0) { y += sy; ey -= 2 * dx; }
                if (ez >= 0) { z += sz; ez -= 2 * dx; }
                ey += 2 * dy;
                ez += 2 * dz;
                x += sx;
            }
        } else if (dy >= dx && dy >= dz) {
            int ex = 2 * dx - dy, ez = 2 * dz - dy;
            for (int i = 0; i <= dy; i++) {
                out.add(new BlockPos(x, y, z));
                if (ex >= 0) { x += sx; ex -= 2 * dy; }
                if (ez >= 0) { z += sz; ez -= 2 * dy; }
                ex += 2 * dx;
                ez += 2 * dz;
                y += sy;
            }
        } else {
            int ex = 2 * dx - dz, ey = 2 * dy - dz;
            for (int i = 0; i <= dz; i++) {
                out.add(new BlockPos(x, y, z));
                if (ex >= 0) { x += sx; ex -= 2 * dz; }
                if (ey >= 0) { y += sy; ey -= 2 * dz; }
                ex += 2 * dx;
                ey += 2 * dy;
                z += sz;
            }
        }
        return out;
    }
}
