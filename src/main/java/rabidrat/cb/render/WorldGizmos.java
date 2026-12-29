package rabidrat.cb.render;

import rabidrat.cb.Cb;
import net.minecraft.client.Minecraft;
import net.minecraft.core.Direction;
import net.minecraft.gizmos.GizmoProperties;
import net.minecraft.gizmos.GizmoStyle;
import net.minecraft.gizmos.Gizmos;
import net.minecraft.world.phys.Vec3;

import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;

/**
 * World boxes for this frame, drawn with vanilla's gizmos (the 26.x debug-shape renderer). Emitters run at the start
 * of {@code LevelRenderer.render}, inside its per-frame render-thread collection, which the same render drains later.
 *
 * <p>A box is drawn as the camera sees a solid cube: only the faces turned toward the camera are filled, and only
 * its silhouette is outlined (the edges where a face turned toward the camera meets one turned away). Nothing is drawn
 * twice over itself, so a translucent box reads as one clean shape from any angle.
 */
public final class WorldGizmos {
    private WorldGizmos() {}

    private static final List<Runnable> emitters = new CopyOnWriteArrayList<>();

    /** {@code emitter} adds this frame's gizmos with {@link #box}. */
    public static void register(Runnable emitter) {
        emitters.add(emitter);
    }

    /** Called by {@code LevelRendererGizmoMixin} inside the collection scope. */
    public static void emit() {
        for (Runnable emitter : emitters) {
            try {
                emitter.run();
            } catch (RuntimeException e) {
                Cb.LOGGER.error("World gizmo emitter failed", e);
            }
        }
    }

    /**
     * A box from {@code position} (its lowest corner) spanning {@code size}: the faces turned toward the camera filled
     * with {@code fillColor} (none when its alpha is 0), its silhouette outlined in {@code outlineColor}.
     */
    public static void box(Vec3 position, Vec3 size, int fillColor, int outlineColor, float lineWidth, boolean throughWalls) {
        Vec3 min = position;
        Vec3 max = position.add(size);
        Vec3 camera = Minecraft.getInstance().gameRenderer.mainCamera().position();

        // A face is turned toward the camera when the camera is on its outer side.
        boolean down = min.y > camera.y;
        boolean up = max.y < camera.y;
        boolean north = min.z > camera.z;
        boolean south = max.z < camera.z;
        boolean west = min.x > camera.x;
        boolean east = max.x < camera.x;

        if (fillColor >>> 24 != 0) {
            GizmoStyle fill = GizmoStyle.fill(fillColor);
            if (down) face(min, max, Direction.DOWN, fill, throughWalls);
            if (up) face(min, max, Direction.UP, fill, throughWalls);
            if (north) face(min, max, Direction.NORTH, fill, throughWalls);
            if (south) face(min, max, Direction.SOUTH, fill, throughWalls);
            if (west) face(min, max, Direction.WEST, fill, throughWalls);
            if (east) face(min, max, Direction.EAST, fill, throughWalls);
        }

        // Silhouette: an edge is outlined when exactly one of its two faces is turned toward the camera.
        if (down != north) edge(min.x, min.y, min.z, max.x, min.y, min.z, outlineColor, lineWidth, throughWalls);
        if (down != east) edge(max.x, min.y, min.z, max.x, min.y, max.z, outlineColor, lineWidth, throughWalls);
        if (down != south) edge(max.x, min.y, max.z, min.x, min.y, max.z, outlineColor, lineWidth, throughWalls);
        if (down != west) edge(min.x, min.y, max.z, min.x, min.y, min.z, outlineColor, lineWidth, throughWalls);

        if (up != north) edge(min.x, max.y, min.z, max.x, max.y, min.z, outlineColor, lineWidth, throughWalls);
        if (up != east) edge(max.x, max.y, min.z, max.x, max.y, max.z, outlineColor, lineWidth, throughWalls);
        if (up != south) edge(max.x, max.y, max.z, min.x, max.y, max.z, outlineColor, lineWidth, throughWalls);
        if (up != west) edge(min.x, max.y, max.z, min.x, max.y, min.z, outlineColor, lineWidth, throughWalls);

        if (north != west) edge(min.x, min.y, min.z, min.x, max.y, min.z, outlineColor, lineWidth, throughWalls);
        if (north != east) edge(max.x, min.y, min.z, max.x, max.y, min.z, outlineColor, lineWidth, throughWalls);
        if (south != east) edge(max.x, min.y, max.z, max.x, max.y, max.z, outlineColor, lineWidth, throughWalls);
        if (south != west) edge(min.x, min.y, max.z, min.x, max.y, max.z, outlineColor, lineWidth, throughWalls);
    }

    private static void face(Vec3 min, Vec3 max, Direction side, GizmoStyle style, boolean throughWalls) {
        onTop(Gizmos.rect(min, max, side, style), throughWalls);
    }

    private static void edge(double x1, double y1, double z1, double x2, double y2, double z2, int color, float width, boolean throughWalls) {
        onTop(Gizmos.line(new Vec3(x1, y1, z1), new Vec3(x2, y2, z2), color, width), throughWalls);
    }

    private static void onTop(GizmoProperties properties, boolean throughWalls) {
        if (throughWalls) properties.setAlwaysOnTop();
    }
}
