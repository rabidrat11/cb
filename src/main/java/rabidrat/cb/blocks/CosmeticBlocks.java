package rabidrat.cb.blocks;

import com.mojang.blaze3d.platform.InputConstants;
import rabidrat.cb.dungeon.Dungeon;
import rabidrat.cb.remap.GlobalRemap;
import rabidrat.cb.remap.RemapShapes;
import rabidrat.cb.ui.BlockSelectorScreen;
import rabidrat.cb.ui.BlockWheelScreen;
import rabidrat.cb.settings.Keys;
import rabidrat.cb.util.ChatUtil;
import rabidrat.cb.util.Worlds;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientLifecycleEvents;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.CrossCollisionBlock;
import net.minecraft.world.level.block.LiquidBlock;
import net.minecraft.world.level.block.WallBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.Fluids;
import org.jspecify.annotations.Nullable;

import java.util.Objects;

/**
 * Cosmetic Blocks: single blocks, or whole areas, drawn as other blocks on your screen only. Ported from
 * cosmetic-blocks (cosmetic/CosmeticBlocks.kt), the per-position editing system: Edit Mode's brush, World Edit's
 * region tools, the ruler, the freecam, named configs and room-relative dungeon blocks.
 *
 * <p>Cosmetic blocks change only what the chunk builders read ({@code RemapRenderSectionRegionMixin},
 * {@code RemapSodiumLevelSliceMixin}) and the block sounds and particles; the client world itself keeps the real
 * blocks, so collisions, the crosshair, prediction and everything sent stay as they are. The tools' clicks are taken
 * from the mouse before vanilla sees them ({@code CosmeticMouseMixin}), so they never attack, use or pick. It only
 * draws: nothing is sent.
 */
public final class CosmeticBlocks {
    private CosmeticBlocks() {}

    private static final CosmeticBlocksSettings settings = CosmeticBlocksSettings.INSTANCE;

    /** Whether cosmetic blocks are drawn now. Read by the chunk builders, so kept in one volatile per tick. */
    private static volatile boolean drawing;
    private static volatile boolean keepBlockSize;
    private static volatile boolean lavaAsWater;
    private static volatile boolean inDungeon;
    /** The water colour drawn last tick, to notice a change. */
    private static @Nullable Integer lastWaterColor;
    private static boolean loaded;

    public static void register() {
        CosmeticRenderer.register();
        ClientTickEvents.END_CLIENT_TICK.register(client -> tick());
        Worlds.onChange(CosmeticBlocks::onWorldChange);
        // Nothing may be lost when the game closes between an edit and its delayed save.
        ClientLifecycleEvents.CLIENT_STOPPING.register(client -> {
            if (loaded) CosmeticSaves.flushAll();
        });
    }

    // ==================== Lookups (any thread) ====================

    public static boolean drawing() {
        return drawing;
    }

    /** Whether any block may be drawn as other than it is: a cosmetic block or a block remap. */
    public static boolean redrawing() {
        return drawing || GlobalRemap.active();
    }

    static boolean inDungeon() {
        return inDungeon;
    }

    /** Whether faces against a not-full block must be kept, as Keep Block Size draws cosmetic blocks in real shapes. */
    public static boolean keepsBlockSize() {
        return drawing && keepBlockSize;
    }

    /** Whether block models need {@link rabidrat.cb.remap.RemapModelWrapper}: Keep Block Size, or a shaped entry. */
    public static boolean wrapsModels() {
        return drawing && (keepBlockSize || ReplacementCache.hasShaped());
    }

    /** The texture a fence, wall or pane cosmetic block is drawn with at this position, or null. */
    public static @Nullable BlockState shapedTextureAt(int x, int y, int z) {
        return ReplacementCache.shapedTextureAt(x, y, z);
    }

    /**
     * What a chunk builder draws at a position, given what the world has there ({@code original}) and a lookup of the
     * neighbours as they are drawn; null when nothing changes it. A cosmetic block first, then a block remap, then a
     * real fence or wall joined to a cosmetic neighbour, then Lava as Water.
     */
    public static @Nullable BlockState drawnAt(@Nullable BlockState original, int x, int y, int z, RemapShapes.Neighbours neighbours) {
        BlockState real = original == null ? Blocks.AIR.defaultBlockState() : original;
        BlockState cosmetic = ReplacementCache.replacementAt(x, y, z, real.isAir());
        if (cosmetic != null) {
            // A shaped entry is a fence, wall or pane by choice: it never takes the real block's shape.
            BlockState shaped = ReplacementCache.isShaped(BlockPos.asLong(x, y, z)) || real.isAir() ? cosmetic
                : RemapShapes.apply(real, cosmetic, x, y, z, keepBlockSize, true);
            return RemapShapes.joinNeighbours(shaped, x, y, z, neighbours);
        }
        BlockState remap = GlobalRemap.remapFor(original, x, y, z);
        if (remap != null) {
            BlockState shaped = RemapShapes.apply(real, remap, x, y, z);
            return RemapShapes.connect(real, shaped, x, y, z, neighbours);
        }
        if (!drawing) return null;
        Block block = real.getBlock();
        if ((block instanceof CrossCollisionBlock || block instanceof WallBlock) && ReplacementCache.hasAdjacent(x, y, z)) {
            BlockState joined = RemapShapes.joinNeighbours(real, x, y, z, neighbours);
            return joined == real ? null : joined;
        }
        return lavaAsWater ? waterFor(real) : null;
    }

    private static @Nullable BlockState waterFor(BlockState state) {
        if (!(state.getBlock() instanceof LiquidBlock) || !state.getFluidState().is(Fluids.LAVA) && !state.getFluidState().is(Fluids.FLOWING_LAVA)) {
            return null;
        }
        return Blocks.WATER.defaultBlockState().setValue(LiquidBlock.LEVEL, state.getValue(LiquidBlock.LEVEL));
    }

    /** What block sounds and particles at a position use: the cosmetic block there, else the remap of the real one. */
    public static BlockState effectState(BlockPos pos, BlockState original) {
        BlockState cosmetic = ReplacementCache.replacementAt(pos.getX(), pos.getY(), pos.getZ(), false);
        return cosmetic != null ? cosmetic : GlobalRemap.effectState(pos, original);
    }

    /** The water colour Custom Water Color draws instead of the biome's, or null for the biome's. Render thread. */
    public static @Nullable Integer waterColor() {
        // Opaque: without Sodium the game takes the opacity from here too.
        return drawing && settings.customWaterColor.get() ? 0xFF000000 | settings.waterColor.get() : null;
    }

    // ==================== Input ====================

    /**
     * A mouse button pressed in the world while a tool is on. A tool's press is used here and taken away from vanilla,
     * so it never attacks, uses or picks anything (nothing is sent for it); the freecam takes every press. Releases
     * always reach vanilla, so it never thinks a button is still held. Button numbers are SDL's (26.3).
     */
    public static boolean onMouseButton(int button, int action) {
        if (action != InputConstants.PRESS) return false;
        Minecraft mc = Minecraft.getInstance();
        if (mc.gui.screen() != null || mc.gui.overlay() != null) return false;
        boolean tools = settings.isEnabled() && (EditMode.editing() || WorldEditMode.active() || Ruler.active());
        if (!tools && !Freecam.active()) return false;
        if (!mc.mouseHandler.isMouseGrabbed()) {
            // The cursor was let go (alt-tab without pausing); taking the press would also skip vanilla's re-grab.
            mc.mouseHandler.grabMouse();
            return true;
        }
        // A mouse button set for one of cb's keys still reaches it, or a freecam on a side button could not be turned off.
        boolean used = Freecam.active() && !Keys.usesMouse(button);
        if (tools) {
            boolean left = button == InputConstants.MOUSE_BUTTON_LEFT, right = button == InputConstants.MOUSE_BUTTON_RIGHT;
            boolean middle = button == InputConstants.MOUSE_BUTTON_MIDDLE;
            if (EditMode.editing() && (left || right || middle)) {
                if (left) EditMode.onLeftClick();
                else if (right) EditMode.onRightClick();
                else EditMode.onMiddleClick();
                used = true;
            }
            if (WorldEditMode.active() && (left || right)) {
                if (left) WorldEditMode.onLeftClick();
                else WorldEditMode.onRightClick();
                used = true;
            }
            if (Ruler.active() && (left || right)) {
                if (left) Ruler.onLeftClick();
                else Ruler.onRightClick();
                used = true;
            }
        }
        return used;
    }

    /** Vanilla's pick block: over a cosmetic block (Edit Mode off) the brush becomes it and vanilla's pick is skipped. */
    public static boolean onPickBlock() {
        return EditMode.pickCosmeticAtCrosshair();
    }

    /** The scroll wheel in the world: the freecam's speed, or the ruler's reach. True when it was used. */
    public static boolean onScroll(double amount) {
        if (Minecraft.getInstance().gui.screen() != null) return false;
        if (Freecam.active()) {
            Freecam.scroll(amount);
            return true;
        }
        return settings.isEnabled() && Ruler.onScroll(amount);
    }

    /**
     * cb's keys. Edit Mode and the freecam work with the feature off: Edit Mode turns it on, as in cosmetic-blocks. A
     * press of another key while it is off is forgotten rather than kept for later.
     */
    private static void pollKeys(Minecraft client) {
        if (Keys.pressed(Keys.EDIT_MODE)) EditMode.toggle();
        if (Keys.pressed(Keys.FREECAM)) Freecam.toggle();
        boolean place = Keys.pressed(Keys.PLACE_MODE), worldEdit = Keys.pressed(Keys.WORLD_EDIT), ruler = Keys.pressed(Keys.RULER);
        boolean selector = Keys.pressed(Keys.BLOCK_SELECTOR), wheel = Keys.pressed(Keys.BLOCK_WHEEL);
        if (!settings.isEnabled()) return;
        if (place) togglePlaceMode();
        if (worldEdit) WorldEditMode.toggle();
        if (ruler) Ruler.toggle();
        if (selector) client.setScreenAndShow(new BlockSelectorScreen(null));
        else if (wheel) client.setScreenAndShow(new BlockWheelScreen());
    }

    public static void togglePlaceMode() {
        settings.placeMode.flip();
        ChatUtil.send(settings.placeMode.get() ? "place mode on" : "place mode off");
    }

    // ==================== Lifecycle ====================

    /** The saves, read once the game's blocks and the settings (the config in use) are there. */
    public static void ensureLoaded() {
        if (loaded) return;
        loaded = true;
        if (!CosmeticFiles.isValidName(settings.activeConfig.get())) settings.activeConfig.set("default");
        Favorites.load();
        CosmeticSaves.loadRooms();
        CosmeticSaves.loadFrom(CosmeticFiles.configFile(settings.activeConfig.get()));
    }

    private static void tick() {
        ensureLoaded();
        Minecraft mc = Minecraft.getInstance();
        inDungeon = Dungeon.inDungeon();
        boolean wasDrawing = drawing, keptBlockSize = keepBlockSize, hadLavaAsWater = lavaAsWater;
        drawing = settings.isEnabled() && (!settings.onlyInDungeons.get() || inDungeon);
        keepBlockSize = settings.keepBlockSize.get();
        lavaAsWater = drawing && settings.lavaAsWater.get();
        Integer waterColor = waterColor();
        // Only what looks different is redrawn: a dungeon is recognised after its chunks are there, and redrawing the
        // whole world then would make it vanish and load again.
        if (drawing != wasDrawing || drawing && keepBlockSize != keptBlockSize) {
            ReplacementCache.forgetShapes();
            DirtySections.markAllCached();
        }
        if (lavaAsWater != hadLavaAsWater || !Objects.equals(waterColor, lastWaterColor)) DirtySections.markFluids();
        lastWaterColor = waterColor;
        if (mc.level == null) return;
        pollKeys(mc);
        if (settings.roomScanning.get() && inDungeon) RoomStore.tick();
        else if (RoomStore.scanned() != null) RoomStore.unload();
        DirtySections.drain();
        CosmeticSaves.tick();
        Freecam.tick();
        Ruler.tick();
        CosmeticRenderer.tick();
    }

    private static void onWorldChange() {
        if (!loaded) return;
        CosmeticSaves.flush();
        Freecam.disable();
        WorldEditMode.stop();
        Ruler.stop();
        RoomStore.unload();
        // The store is by dimension: the new world's blocks replace the old one's.
        ReplacementCache.rebuild();
    }

    static void onDisable() {
        EditMode.stop();
        WorldEditMode.stop();
        Ruler.stop();
        Freecam.disable();
        if (loaded) CosmeticSaves.flush();
    }
}
