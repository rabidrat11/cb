package rabidrat.cb.blocks;

import com.mojang.blaze3d.platform.InputConstants;
import rabidrat.cb.util.ChatUtil;
import net.minecraft.client.Camera;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Options;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.CollisionContext;
import org.jspecify.annotations.Nullable;


/**
 * A detached camera for building, ported from cosmetic-blocks (cosmetic/Freecam.kt). While it is on, the world is drawn
 * from where it flies ({@code CosmeticFreecamMixin}), the mouse turns it instead of the player, the scroll wheel sets its
 * speed, and Edit Mode aims from it. The player stands still: {@code KeyboardInputMixin} gives them no movement keys
 * (the {@code player_input} packet then says no keys, which is true of the player), their rotation is never turned,
 * and world clicks do nothing. Gravity and knockback still move the real player as they would a player at rest.
 * Nothing is faked to the server.
 */
public final class Freecam {
    private Freecam() {}

    /** How far Edit Mode reaches from the freecam, as from the player. */
    private static final double REACH = 5.0;
    private static final float TURN_SCALE = 0.15f;
    /** Each part of a diagonal move, so it is as fast as a straight one. */
    private static final double DIAGONAL = 1.0 / Math.sqrt(2.0);

    private static final CosmeticBlocksSettings settings = CosmeticBlocksSettings.INSTANCE;

    private static volatile boolean active;
    private static Vec3 position = Vec3.ZERO;
    private static Vec3 previous = Vec3.ZERO;
    // Turned straight from the mouse every frame, as the player's own view is, so never interpolated.
    private static float yaw;
    private static float pitch;

    public static boolean active() {
        return active;
    }

    /** Whether the player gets no movement keys: the freecam is on and no screen is open. */
    public static boolean holdsPlayer() {
        return active && Minecraft.getInstance().gui.screen() == null;
    }

    public static void toggle() {
        if (active) disable();
        else enable();
    }

    static void enable() {
        Minecraft mc = Minecraft.getInstance();
        if (active) return;
        if (mc.level == null) {
            ChatUtil.send("freecam needs a loaded world");
            return;
        }
        Camera camera = mc.gameRenderer.mainCamera();
        position = camera.position();
        previous = position;
        yaw = camera.yRot();
        pitch = camera.xRot();
        active = true;
        ChatUtil.send("freecam on (scroll to change speed)");
    }

    static void disable() {
        if (!active) return;
        active = false;
        ChatUtil.send("freecam off");
    }

    /** Per tick: flies with the movement keys. */
    static void tick() {
        if (!active) return;
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) {
            disable();
            return;
        }
        previous = position;
        // Not while typing in chat or a menu: the raw key reads below would see the letters typed.
        if (mc.gui.screen() != null) return;
        Options o = mc.options;
        double speed = settings.freecamSpeed.get();
        Vec3 forward = Vec3.directionFromRotation(0f, yaw);
        Vec3 strafe = Vec3.directionFromRotation(0f, yaw + 90f);
        double vx = 0, vy = 0, vz = 0;
        if (o.keyUp.isDown()) { vx += forward.x * speed; vz += forward.z * speed; }
        if (o.keyDown.isDown()) { vx -= forward.x * speed; vz -= forward.z * speed; }
        if (o.keyRight.isDown()) { vx += strafe.x * speed; vz += strafe.z * speed; }
        if (o.keyLeft.isDown()) { vx -= strafe.x * speed; vz -= strafe.z * speed; }
        if (physicallyDown(o.keyJump)) vy += speed;
        if (physicallyDown(o.keyShift)) vy -= speed;
        // A diagonal is no faster than a straight line.
        if ((o.keyUp.isDown() || o.keyDown.isDown()) && (o.keyRight.isDown() || o.keyLeft.isDown())) {
            vx *= DIAGONAL;
            vz *= DIAGONAL;
        }
        position = position.add(vx, vy, vz);
    }

    /** The key itself, so toggle sneak (which latches the mapping) doesn't keep the camera sinking. */
    private static boolean physicallyDown(KeyMapping mapping) {
        InputConstants.Key key = InputConstants.getKey(mapping.saveString());
        return key.getType() == InputConstants.Type.KEYBOARD ? InputConstants.isKeyDown(key.getValue()) : mapping.isDown();
    }

    /** The mouse's turn this frame, with vanilla's sensitivity curve and invert options. */
    public static void turn(double dx, double dy) {
        Minecraft mc = Minecraft.getInstance();
        double e = mc.options.sensitivity().get() * 0.6 + 0.2;
        double g = e * e * e * 8.0;
        double x = mc.options.invertMouseX().get() ? -dx : dx;
        double y = mc.options.invertMouseY().get() ? -dy : dy;
        yaw += (float) (x * g * TURN_SCALE);
        pitch = Mth.clamp(pitch + (float) (y * g * TURN_SCALE), -90f, 90f);
    }

    /** The scroll wheel: changes the fly speed, shown above the hotbar. */
    public static void scroll(double amount) {
        settings.freecamSpeed.set(settings.freecamSpeed.get() + amount / 5.0);
        Minecraft.getInstance().gui.hud.setOverlayMessage(Component.literal("Freecam speed: " + settings.freecamSpeed.shown()), false);
    }

    public static Vec3 position(float partialTick) {
        return previous.lerp(position, partialTick);
    }

    static Vec3 position() {
        return position;
    }

    public static float yaw() {
        return yaw;
    }

    public static float pitch() {
        return pitch;
    }

    static Vec3 look() {
        return Vec3.directionFromRotation(pitch, yaw);
    }

    /** The block the freecam looks at, for Edit Mode. */
    static @Nullable BlockHitResult blockHit() {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || !active) return null;
        Vec3 end = position.add(look().scale(REACH));
        BlockHitResult hit = mc.level.clip(new ClipContext(position, end, ClipContext.Block.OUTLINE, ClipContext.Fluid.NONE, CollisionContext.empty()));
        return hit.getType() == HitResult.Type.BLOCK ? hit : null;
    }
}
