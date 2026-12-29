package rabidrat.cb.ui.kit;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.FontDescription;
import net.minecraft.network.chat.Style;
import rabidrat.cb.Cb;

import java.util.ArrayList;
import java.util.List;

/**
 * The menu's text sizes, all in Figtree. The game draws a font file sharply only at the size it was loaded for, so there
 * is a font definition for every size in screen pixels ({@code assets/cb/font/ui}), and a size here picks the one that
 * fits the screen. Text with letters Figtree doesn't have is drawn in the game's own font, scaled to match.
 */
public enum Type {
    TITLE("semibold", 15f),
    STRONG("semibold", 12f),
    BODY("medium", 12f),
    SMALL("medium", 10.5f);

    /** How tall Figtree's capitals are, and the game's, for each pixel of size. */
    private static final float CAPS = 0.7f;
    private static final int GAME_FONT_CAPS = 7;
    private static final int SMALLEST = 9;
    private static final int LARGEST = 60;

    private final String weight;
    private final float units;
    /** For the screen size it was last asked for. */
    private int pixels;
    private Style style = Style.EMPTY;

    Type(String weight, float units) {
        this.weight = weight;
        this.units = units;
    }

    /** Picks the font for a screen where one layout unit is {@code unit} pixels. */
    void fit(float unit) {
        int wanted = Math.clamp(Math.round(units * unit), SMALLEST, LARGEST);
        // Above 28 there is one for every other size.
        if (wanted > 28) wanted &= ~1;
        if (wanted == pixels) return;
        pixels = wanted;
        style = Style.EMPTY.withFont(new FontDescription.Resource(Cb.id("ui/" + weight + "_" + wanted)));
    }

    int pixels() {
        return pixels;
    }

    float capHeight() {
        return pixels * CAPS;
    }

    /** How far apart lines of this size are. */
    public float line() {
        return Math.round(pixels * 1.4f);
    }

    Component component(String text) {
        return has(text) ? Component.literal(text).withStyle(style) : Component.literal(text);
    }

    /** How much bigger than itself {@code text} is drawn: 1, but for the game's own font. */
    int scale(String text) {
        return has(text) ? 1 : Math.max(1, Math.round(capHeight() / GAME_FONT_CAPS));
    }

    public float width(String text) {
        return text.isEmpty() ? 0f : font().width(component(text)) * scale(text);
    }

    /** {@code text}, cut short with an ellipsis when it is wider than {@code width}. */
    public String fit(String text, float width) {
        if (width(text) <= width) return text;
        int low = 0, high = text.length();
        while (low < high) {
            int middle = (low + high + 1) / 2;
            if (width(text.substring(0, middle).stripTrailing() + "…") <= width) low = middle;
            else high = middle - 1;
        }
        return text.substring(0, low).stripTrailing() + "…";
    }

    /** {@code text} in lines no wider than {@code width}, broken between words. */
    public List<String> wrap(String text, float width) {
        List<String> lines = new ArrayList<>();
        StringBuilder line = new StringBuilder();
        for (String word : text.split(" ")) {
            if (!line.isEmpty() && width(line + " " + word) > width) {
                lines.add(line.toString());
                line.setLength(0);
            }
            if (!line.isEmpty()) line.append(' ');
            line.append(word);
        }
        if (!line.isEmpty()) lines.add(line.toString());
        return lines;
    }

    static Font font() {
        return Minecraft.getInstance().font;
    }

    /** Whether Figtree has every letter of {@code text}: the Latin ones, and common punctuation. */
    private static boolean has(String text) {
        for (int i = 0; i < text.length(); i++) {
            char c = text.charAt(i);
            if (c >= 0x20 && c <= 0x7E || c >= 0xA0 && c <= 0x113 && c != 0xAD) continue;
            if ("–—‘’“”•…".indexOf(c) < 0) return false;
        }
        return true;
    }
}
