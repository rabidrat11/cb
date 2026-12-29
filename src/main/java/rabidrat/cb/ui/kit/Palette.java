package rabidrat.cb.ui.kit;

/** The menu's colours: warm graphite, with one copper accent for what is on, picked or the main thing to press. */
public final class Palette {
    private Palette() {}

    /** The window, and the panels, controls and hovered controls on it, each a step lighter. */
    public static final int WINDOW = 0xFF151618;
    public static final int PANEL = 0xFF1B1D20;
    public static final int RAISED = 0xFF26292D;
    public static final int HOVER = 0xFF31353A;
    /** The row of a list that is picked. */
    public static final int PICKED = 0xFF2C3034;
    /** What is sunk into a panel: text fields, slider tracks, block slots. */
    public static final int SUNK = 0xFF111214;
    public static final int LINE = 0xFF2A2D31;

    public static final int TEXT = 0xFFECEAE6;
    public static final int DIM = 0xFFA9ABB0;
    public static final int FAINT = 0xFF7F8288;

    public static final int ACCENT = 0xFFE8833A;
    public static final int ACCENT_HOVER = 0xFFF29550;
    /** Text and marks on the accent. */
    public static final int ON_ACCENT = 0xFF1C1108;
    public static final int DANGER = 0xFFE4604E;

    /** What darkens the world behind the window: light, so the blocks being changed stay in view. */
    public static final int SCRIM = 0x59000000;
    public static final int SHADOW = 0x8C000000;

    /** {@code color} with its alpha multiplied by {@code by}. */
    public static int fade(int color, float by) {
        return Math.round((color >>> 24) * Math.clamp(by, 0f, 1f)) << 24 | color & 0xFFFFFF;
    }

    /** From {@code a} (0) to {@code b} (1). */
    public static int mix(int a, int b, float t) {
        float k = Math.clamp(t, 0f, 1f);
        int out = 0;
        for (int shift = 0; shift < 32; shift += 8) {
            float from = a >>> shift & 0xFF, to = b >>> shift & 0xFF;
            out |= Math.round(from + (to - from) * k) << shift;
        }
        return out;
    }
}
