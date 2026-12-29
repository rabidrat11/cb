package rabidrat.cb.blocks;

import rabidrat.cb.util.ChatUtil;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.Property;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.StringJoiner;

/**
 * Edit Mode, the cosmetic brush, ported from cosmetic-blocks (cosmetic/EditMode.kt). While it is on, a right click
 * puts the brush block on the block you look at (with Place Mode, in the air against the face you look at), a left
 * click takes a cosmetic block away and a middle click makes the block you look at the brush. The clicks are
 * {@code CosmeticMouseMixin}'s and never reach vanilla, so nothing is sent for them. With the freecam on, the clicks
 * aim from the freecam.
 */
public final class EditMode {
    private EditMode() {}

    /** How far a click reaches for a phantom block, which vanilla's crosshair ray passes through (it is air). */
    private static final double PHANTOM_REACH = 5.0;
    private static final double PHANTOM_STEP = 0.15;

    private static final CosmeticBlocksSettings settings = CosmeticBlocksSettings.INSTANCE;

    private static boolean editing;
    private static String brush = "minecraft:stone";
    /** A fence, wall or pane shape every new block takes, drawn with the brush's texture; null for none. */
    private static @Nullable String shape;
    /** A right click floods every connected block of the same type instead. */
    private static boolean fillMode;

    public static boolean editing() {
        return editing;
    }

    public static String brush() {
        return brush;
    }

    public static @Nullable String currentShape() {
        return shape;
    }

    public static void setShape(@Nullable String value) {
        shape = value;
    }

    public static boolean fillMode() {
        return fillMode;
    }

    public static void toggleFillMode() {
        fillMode = !fillMode;
        ChatUtil.send(fillMode ? "fill mode on: a right click fills the connected blocks of its type (limit " + settings.fillModeLimit.shown() + ")"
            : "fill mode off");
    }

    public static void toggle() {
        if (editing) {
            editing = false;
            CosmeticSaves.flush();
            ChatUtil.send("cosmetic edit mode off");
            return;
        }
        editing = true;
        settings.setEnabled(true);
        ChatUtil.send("cosmetic edit mode on, brush: " + shortName(brush));
        ChatUtil.send("right click: place, left click: remove, middle click: pick, /cb em to stop");
    }

    static void stop() {
        editing = false;
    }

    /** Sets the brush to a block id (properties allowed); says so in chat, or that it doesn't exist. */
    public static void setBrush(String blockId) {
        String id = BlockStateCodec.normalizeId(blockId);
        if (BlockStateCodec.resolve(id) == null) {
            ChatUtil.send("unknown block '" + blockId + "'");
            return;
        }
        brush = id;
        ChatUtil.send("brush set to " + shortName(id));
    }

    private static void setBrushState(BlockState state) {
        brush = BlockStateCodec.serialize(state);
        ChatUtil.send("brush set to " + shortName(brush));
    }

    static boolean hasExplicitProperties() {
        return brush.indexOf('[') >= 0;
    }

    private static String baseId() {
        int bracket = brush.indexOf('[');
        return bracket < 0 ? brush : brush.substring(0, bracket);
    }

    /** Sets one property of the brush ({@code /cb state facing east}). */
    static void setProperty(String name, String value) {
        BlockState base = BlockStateCodec.resolve(baseId());
        if (base == null) {
            ChatUtil.send("the brush is not a block");
            return;
        }
        Property<?> property = base.getBlock().getStateDefinition().getProperty(name);
        if (property == null) {
            ChatUtil.send("'" + name + "' is not a property of " + shortName(baseId()) + ": " + propertyNames(base));
            return;
        }
        Optional<?> parsed = property.getValue(value);
        if (parsed.isEmpty()) {
            ChatUtil.send("'" + value + "' is not a value of " + name + ": " + valueNames(property));
            return;
        }
        Map<String, String> properties = new LinkedHashMap<>();
        int bracket = brush.indexOf('[');
        if (bracket >= 0 && brush.endsWith("]")) {
            for (String pair : brush.substring(bracket + 1, brush.length() - 1).split(",")) {
                int eq = pair.indexOf('=');
                if (eq >= 0) properties.put(pair.substring(0, eq), pair.substring(eq + 1));
            }
        }
        properties.put(name, value);
        StringJoiner joined = new StringJoiner(",", "[", "]");
        properties.forEach((key, val) -> joined.add(key + "=" + val));
        brush = baseId() + joined;
        ChatUtil.send("brush set to " + shortName(brush));
    }

    /** Lists the brush block's properties with their current value and options. */
    static void listProperties() {
        BlockState state = BlockStateCodec.resolve(brush);
        if (state == null) {
            ChatUtil.send("the brush is not a block");
            return;
        }
        if (state.getProperties().isEmpty()) {
            ChatUtil.send(shortName(baseId()) + " has no properties");
            return;
        }
        ChatUtil.send("properties of " + shortName(baseId()) + ":");
        for (Property<?> property : state.getProperties()) {
            ChatUtil.send("  " + property.getName() + "=" + currentValue(state, property) + " [" + valueNames(property) + "]");
        }
    }

    private static <T extends Comparable<T>> String currentValue(BlockState state, Property<T> property) {
        return property.getName(state.getValue(property));
    }

    private static String propertyNames(BlockState state) {
        StringJoiner names = new StringJoiner(", ");
        for (Property<?> property : state.getProperties()) names.add(property.getName());
        return names.toString();
    }

    static <T extends Comparable<T>> String valueNames(Property<T> property) {
        StringJoiner names = new StringJoiner(", ");
        for (T value : property.getPossibleValues()) names.add(property.getName(value));
        return names.toString();
    }

    static String shortName(String id) {
        return id.startsWith("minecraft:") ? id.substring("minecraft:".length()) : id;
    }

    // ==================== Clicks ====================

    /**
     * Vanilla's pick key over a cosmetic block (Edit Mode off): the brush becomes that block and vanilla's pick is
     * skipped. False when there is no cosmetic block there, and vanilla picks as usual.
     */
    static boolean pickCosmeticAtCrosshair() {
        if (!settings.isEnabled()) return false;
        Minecraft mc = Minecraft.getInstance();
        if (mc.hitResult instanceof BlockHitResult hit && hit.getType() == HitResult.Type.BLOCK) {
            BlockState state = ReplacementCache.replacementAt(hit.getBlockPos());
            if (state != null) {
                setBrushState(state);
                return true;
            }
        }
        if (!settings.placeMode.get()) return false;
        BlockPos phantom = phantomTarget();
        BlockState state = phantom == null ? null : ReplacementCache.replacementAt(phantom);
        if (state == null) return false;
        setBrushState(state);
        return true;
    }

    /** Middle click: the brush becomes the block you look at, cosmetic or real (or a phantom in Place Mode). */
    static void onMiddleClick() {
        Minecraft mc = Minecraft.getInstance();
        if (mc.hitResult instanceof BlockHitResult hit && hit.getType() == HitResult.Type.BLOCK && mc.level != null) {
            BlockState cosmetic = ReplacementCache.replacementAt(hit.getBlockPos());
            BlockState state = cosmetic != null ? cosmetic : mc.level.getBlockState(hit.getBlockPos());
            if (!state.isAir()) {
                setBrushState(state);
                return;
            }
        }
        if (!settings.placeMode.get()) return;
        BlockPos phantom = phantomTarget();
        BlockState state = phantom == null ? null : ReplacementCache.replacementAt(phantom);
        if (state != null) setBrushState(state);
    }

    /** Left click: takes away the cosmetic block looked at, the one in front of the face, or a phantom on the line. */
    static void onLeftClick() {
        BlockHitResult hit = effectiveHit();
        BlockPos removedAt = null;
        if (hit != null) {
            if (ReplacementStore.remove(hit.getBlockPos())) {
                removedAt = hit.getBlockPos();
            } else {
                // The click may have landed on the face of the real block a phantom sits against.
                BlockPos adjacent = hit.getBlockPos().relative(hit.getDirection());
                if (ReplacementStore.remove(adjacent)) removedAt = adjacent;
            }
        }
        if (removedAt == null) {
            BlockPos phantom = phantomTarget();
            if (phantom != null && ReplacementStore.remove(phantom)) removedAt = phantom;
        }
        if (removedAt != null) ChatUtil.send("removed at " + removedAt.getX() + "," + removedAt.getY() + "," + removedAt.getZ());
    }

    /** Right click: replaces the block looked at, fills from it (Fill Mode), or places in the air (Place Mode). */
    static void onRightClick() {
        Minecraft mc = Minecraft.getInstance();
        ClientLevel level = mc.level;
        if (level == null) return;
        boolean placeMode = settings.placeMode.get();
        BlockHitResult hit = effectiveHit();
        if (hit != null) {
            if (placeMode) {
                // On the face clicked, or into the block itself when it isn't a full cube (a chain, a flower).
                BlockState hitState = level.getBlockState(hit.getBlockPos());
                boolean full = hitState.isCollisionShapeFullBlock(level, hit.getBlockPos());
                BlockPos pos = full ? hit.getBlockPos().relative(hit.getDirection()) : hit.getBlockPos();
                boolean free = level.getBlockState(pos).isAir() || !full;
                if (free && !ReplacementCache.active.containsKey(pos.asLong())) place(pos, hit, true);
            } else if (fillMode) {
                ChatUtil.send(WorldEditMode.floodFill(hit.getBlockPos(), brush));
            } else {
                place(hit.getBlockPos(), hit, false);
            }
            return;
        }
        if (!placeMode) return;
        // Nothing real in reach: build on from the face of a phantom block on the line.
        PhantomHit phantom = phantomHit();
        if (phantom == null) return;
        BlockPos pos = phantom.pos().relative(phantom.face());
        if (!level.getBlockState(pos).isAir() || ReplacementCache.active.containsKey(pos.asLong())) return;
        BlockHitResult synthetic = new BlockHitResult(Vec3.atCenterOf(phantom.pos()), phantom.face(), phantom.pos(), false);
        place(pos, synthetic, true);
    }

    /** Stores the brush at {@code pos}: as typed when it names properties, else as a real placement would face it. */
    private static void place(BlockPos pos, BlockHitResult hit, boolean phantom) {
        BlockState placement = hasExplicitProperties() ? null : BlockStateCodec.placementState(brush, hit);
        if (placement != null) ReplacementStore.setState(pos, placement, phantom);
        else ReplacementStore.set(pos, brush, phantom);
        ChatUtil.send(pos.getX() + "," + pos.getY() + "," + pos.getZ() + " -> " + shortName(brush));
    }

    /** The block the player (or the freecam, when on) looks at. */
    private static @Nullable BlockHitResult effectiveHit() {
        if (Freecam.active()) return Freecam.blockHit();
        Minecraft mc = Minecraft.getInstance();
        return mc.hitResult instanceof BlockHitResult hit && hit.getType() == HitResult.Type.BLOCK ? hit : null;
    }

    // ==================== Phantom blocks ====================

    private record PhantomHit(BlockPos pos, Direction face) {}

    static @Nullable BlockPos phantomTarget() {
        PhantomHit hit = phantomHit();
        return hit == null ? null : hit.pos();
    }

    /** The first phantom block on the look line within reach, and the face the line enters it by. */
    private static @Nullable PhantomHit phantomHit() {
        Vec3 eye;
        Vec3 look;
        if (Freecam.active()) {
            eye = Freecam.position();
            look = Freecam.look();
        } else {
            LocalPlayer player = Minecraft.getInstance().player;
            if (player == null) return null;
            eye = player.getEyePosition(1f);
            look = player.getLookAngle();
        }
        if (ReplacementCache.phantoms.isEmpty()) return null;
        Set<Long> checked = new HashSet<>();
        for (double distance = 0; distance <= PHANTOM_REACH; distance += PHANTOM_STEP) {
            BlockPos pos = BlockPos.containing(eye.add(look.scale(distance)));
            long packed = pos.asLong();
            if (checked.add(packed) && ReplacementCache.phantoms.contains(packed)) return new PhantomHit(pos, entryFace(eye, look, pos));
        }
        return null;
    }

    /** The face of the block at {@code pos} that a line from {@code eye} along {@code dir} enters by. */
    private static Direction entryFace(Vec3 eye, Vec3 dir, BlockPos pos) {
        double near = Double.NEGATIVE_INFINITY;
        Direction face = Direction.NORTH;
        if (dir.x != 0) {
            double t = Math.min((pos.getX() - eye.x) / dir.x, (pos.getX() + 1 - eye.x) / dir.x);
            if (t > near) {
                near = t;
                face = dir.x > 0 ? Direction.WEST : Direction.EAST;
            }
        }
        if (dir.y != 0) {
            double t = Math.min((pos.getY() - eye.y) / dir.y, (pos.getY() + 1 - eye.y) / dir.y);
            if (t > near) {
                near = t;
                face = dir.y > 0 ? Direction.DOWN : Direction.UP;
            }
        }
        if (dir.z != 0) {
            double t = Math.min((pos.getZ() - eye.z) / dir.z, (pos.getZ() + 1 - eye.z) / dir.z);
            if (t > near) face = dir.z > 0 ? Direction.NORTH : Direction.SOUTH;
        }
        return face;
    }
}
