package rabidrat.cb.ui.kit;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.navigation.ScreenRectangle;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.util.Mth;
import net.minecraft.world.item.ItemStack;
import org.joml.Matrix3x2f;

import java.util.ArrayDeque;
import java.util.Arrays;
import java.util.Deque;

/**
 * Draws one frame of a cb screen, in screen pixels rather than GUI units, so the menu is as big and as sharp whatever
 * the GUI scale is. Everything goes to the game's GUI renderer in the order it is drawn.
 */
public final class Canvas {
    /** Items are drawn at a whole multiple or fraction of their own size, and this much too big before the next smaller. */
    private static final float ITEM_OVERSHOOT = 0.25f;

    private record Clip(float x0, float y0, float x1, float y1) {}

    private final GuiGraphicsExtractor graphics;
    private final int guiScale;
    private final Matrix3x2f toGui;
    private final Deque<Clip> clips = new ArrayDeque<>();
    private Clip clip;

    Canvas(GuiGraphicsExtractor graphics, int guiScale) {
        this.graphics = graphics;
        this.guiScale = guiScale;
        toGui = new Matrix3x2f().scaling(1f / guiScale);
        clip = new Clip(0, 0, graphics.guiWidth() * guiScale, graphics.guiHeight() * guiScale);
    }

    public GuiGraphicsExtractor graphics() {
        return graphics;
    }

    public int guiScale() {
        return guiScale;
    }

    /** From here on, everything is drawn over what there is so far. */
    public void above() {
        graphics.nextStratum();
    }

    // ==================== Clipping ====================

    /** {@code y} on a pixel the game can clip text and items at. The top and bottom of a scrolled list go there. */
    public float clipLine(float y) {
        return Math.round(y / guiScale) * guiScale;
    }

    /** Draws only inside the rectangle, and the one already set, until {@link #popClip}. */
    public void pushClip(float x0, float y0, float x1, float y1) {
        clips.push(clip);
        clip = new Clip(Math.max(clip.x0, x0), Math.max(clip.y0, y0), Math.min(clip.x1, x1), Math.min(clip.y1, y1));
        graphics.enableScissor(Mth.floor(x0 / guiScale), Mth.floor(y0 / guiScale), Mth.ceil(x1 / guiScale), Mth.ceil(y1 / guiScale));
    }

    public void popClip() {
        clip = clips.pop();
        graphics.disableScissor();
    }

    boolean inClip(float x, float y) {
        return x >= clip.x0 && x < clip.x1 && y >= clip.y0 && y < clip.y1;
    }

    // ==================== Shapes ====================

    public void box(float x, float y, float w, float h, float radius, int color) {
        shape(x, y, w, h, radius, 0, 0, color, color, color, color);
    }

    /** A box shaded between its four corners' colours. */
    public void box(float x, float y, float w, float h, float radius, int topLeft, int topRight, int bottomLeft, int bottomRight) {
        shape(x, y, w, h, radius, 0, 0, topLeft, topRight, bottomLeft, bottomRight);
    }

    /** An outline just inside the box, {@code width} pixels wide. */
    public void outline(float x, float y, float w, float h, float radius, float width, int color) {
        shape(x, y, w, h, radius, width, 0, color, color, color, color);
    }

    /** A soft shadow, fading over {@code blur} pixels either side of the box's edge. */
    public void shadow(float x, float y, float w, float h, float radius, float blur, int color) {
        shape(x, y, w, h, radius, 0, blur, color, color, color, color);
    }

    public void circle(float x, float y, float radius, int color) {
        box(x - radius, y - radius, radius * 2, radius * 2, radius, color);
    }

    /** A line with round ends, {@code thickness} pixels thick. */
    public void line(float x0, float y0, float x1, float y1, float thickness, int color) {
        float margin = thickness / 2 + 1;
        add(Math.min(x0, x1) - margin, Math.min(y0, y1) - margin, Math.max(x0, x1) + margin, Math.max(y0, y1) + margin,
            x0, y0, x1 - x0, y1 - y0, thickness / 2, 0, 0, true, new int[] {color, color, color, color});
    }

    private void shape(float x, float y, float w, float h, float radius, float outline, float softness,
                       int topLeft, int topRight, int bottomLeft, int bottomRight) {
        if (w <= 0 || h <= 0) return;
        float margin = softness + 1;
        add(x - margin, y - margin, x + w + margin, y + h + margin, x + w / 2, y + h / 2, w / 2, h / 2,
            Math.min(radius, Math.min(w, h) / 2), outline, softness, false, new int[] {topLeft, bottomLeft, bottomRight, topRight});
    }

    private void add(float x0, float y0, float x1, float y1, float originX, float originY, float extentX, float extentY,
                     float radius, float outline, float softness, boolean line, int[] colors) {
        if (Arrays.stream(colors).allMatch(color -> color >>> 24 == 0)) return;
        float left = Math.max(x0, clip.x0), top = Math.max(y0, clip.y0), right = Math.min(x1, clip.x1), bottom = Math.min(y1, clip.y1);
        if (left >= right || top >= bottom) return;
        int[] shaded = colors;
        if (colors[0] != colors[1] || colors[0] != colors[3] || colors[0] != colors[2]) {
            // The corners' colours belong to the whole rectangle: a cut one takes them from where it was cut.
            shaded = new int[] {at(colors, left, top, x0, y0, x1, y1), at(colors, left, bottom, x0, y0, x1, y1),
                at(colors, right, bottom, x0, y0, x1, y1), at(colors, right, top, x0, y0, x1, y1)};
        }
        int guiLeft = Mth.floor(left / guiScale), guiTop = Mth.floor(top / guiScale);
        ScreenRectangle bounds = new ScreenRectangle(guiLeft, guiTop, Mth.ceil(right / guiScale) - guiLeft, Mth.ceil(bottom / guiScale) - guiTop);
        graphics.guiRenderState.addGuiElement(new Shape(toGui, bounds, left, top, right, bottom, originX, originY, extentX, extentY,
            radius, outline, softness, line, shaded));
    }

    private static int at(int[] colors, float x, float y, float x0, float y0, float x1, float y1) {
        float across = (x - x0) / (x1 - x0), down = (y - y0) / (y1 - y0);
        return Palette.mix(Palette.mix(colors[0], colors[3], across), Palette.mix(colors[1], colors[2], across), down);
    }

    // ==================== Text ====================

    /** {@code text} from {@code x}, its capitals centred on {@code middle}. */
    public void text(Type type, float x, float middle, int color, String text) {
        if (text.isEmpty() || color >>> 24 == 0) return;
        int scale = type.scale(text);
        // The game puts a line's baseline seven down from where it is drawn.
        float cap = scale == 1 ? type.capHeight() : 7 * scale;
        int left = Math.round(x), top = Math.round(middle + cap / 2) - 7 * scale;
        graphics.pose().pushMatrix();
        graphics.pose().scale(1f / guiScale);
        graphics.pose().translate(left, top);
        graphics.pose().scale(scale);
        graphics.text(Type.font(), type.component(text), 0, 0, color, false);
        graphics.pose().popMatrix();
    }

    public void textRight(Type type, float right, float middle, int color, String text) {
        text(type, right - type.width(text), middle, color, text);
    }

    public void textCentred(Type type, float centre, float middle, int color, String text) {
        text(type, centre - type.width(text) / 2, middle, color, text);
    }

    // ==================== Pictures ====================

    /** An item about {@code size} pixels big, centred on a point. */
    public void item(ItemStack stack, float centreX, float centreY, float size) {
        float own = 16 * guiScale;
        float times = size / own;
        float scale = times >= 1 ? (float) Math.floor(times + ITEM_OVERSHOOT) : 1f / Math.max(1, Mth.ceil(1 / times - ITEM_OVERSHOOT));
        float drawn = own * scale;
        graphics.pose().pushMatrix();
        graphics.pose().translate(Math.round(centreX - drawn / 2) / (float) guiScale, Math.round(centreY - drawn / 2) / (float) guiScale);
        graphics.pose().scale(scale);
        graphics.item(stack, 0, 0);
        graphics.pose().popMatrix();
    }

    /** A block's texture, {@code size} pixels big, centred on a point. */
    public void sprite(TextureAtlasSprite sprite, int tint, float centreX, float centreY, float size) {
        int whole = Math.round(size);
        graphics.pose().pushMatrix();
        graphics.pose().scale(1f / guiScale);
        graphics.pose().translate(Math.round(centreX - size / 2), Math.round(centreY - size / 2));
        graphics.blitSprite(RenderPipelines.GUI_TEXTURED, sprite, 0, 0, whole, whole, tint);
        graphics.pose().popMatrix();
    }
}
