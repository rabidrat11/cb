package rabidrat.cb.ui;

import net.minecraft.util.Mth;
import rabidrat.cb.settings.ColorSetting;
import rabidrat.cb.ui.kit.Canvas;
import rabidrat.cb.ui.kit.Palette;
import rabidrat.cb.ui.kit.Popover;
import rabidrat.cb.ui.kit.Type;
import rabidrat.cb.ui.kit.Ui;

/** Sets a colour: a square of its shades, a bar of hues, and its code to type. */
final class ColorPicker extends Popover {
    private static final int OPAQUE = 0xFF000000;

    private final ColorSetting setting;
    private float hue;
    private float saturation;
    private float brightness;
    /** The colour the three above were read from or gave: another one means it was typed or reset. */
    private int known;

    ColorPicker(ColorSetting setting) {
        this.setting = setting;
        read();
    }

    @Override
    protected float width() {
        return 220f;
    }

    @Override
    protected float height() {
        return 216f;
    }

    @Override
    protected void draw(Ui ui, float x, float y, float w, float h) {
        if (setting.get() != known) read();
        Canvas canvas = ui.canvas();
        float pad = ui.u(12), left = x + pad, inner = w - pad * 2, top = y + pad;
        float square = ui.u(126), radius = ui.u(5);
        int full = OPAQUE | Mth.hsvToRgb(hue, 1, 1);
        canvas.box(left, top, inner, square, radius, 0xFFFFFFFF, full, 0xFFFFFFFF, full);
        canvas.box(left, top, inner, square, radius, 0, 0, OPAQUE, OPAQUE);
        if (ui.drags("color.shade", left, top, inner, square)) {
            saturation = Math.clamp((ui.mouseX() - left) / inner, 0f, 1f);
            brightness = 1 - Math.clamp((ui.mouseY() - top) / square, 0f, 1f);
            write();
        }
        knob(ui, left + saturation * inner, top + (1 - brightness) * square, OPAQUE | known);

        float bar = ui.u(12), barY = top + square + ui.u(12), part = inner / 6;
        for (int i = 0; i < 6; i++) {
            int from = OPAQUE | Mth.hsvToRgb(i / 6f, 1, 1), to = OPAQUE | Mth.hsvToRgb((i + 1) % 6 / 6f, 1, 1);
            float x0 = Math.round(left + part * i), x1 = Math.round(left + part * (i + 1));
            canvas.box(x0, barY, x1 - x0, bar, 0, from, to, from, to);
        }
        if (ui.drags("color.hue", left, barY - ui.u(3), inner, bar + ui.u(6))) {
            // Not all the way round: the last hue is the first again.
            hue = Math.clamp((ui.mouseX() - left) / inner, 0f, 0.9999f);
            write();
        }
        knob(ui, left + hue * inner, barY + bar / 2, full);

        float row = y + h - pad - ui.u(26);
        ui.value("color.code", left, row, ui.u(92), ui.u(26), setting.hex(), typed -> {
            Integer color = ColorSetting.parse(typed);
            if (color != null) setting.set(color);
            return color != null;
        });
        float reset = ui.buttonWidth(null, "Reset");
        if (ui.button("color.reset", left + inner - reset, row, reset, ui.u(26), "Reset", Ui.Look.QUIET)) setting.reset();
    }

    private static void knob(Ui ui, float x, float y, int color) {
        ui.canvas().circle(x, y, ui.u(7), 0x66000000);
        ui.canvas().circle(x, y, ui.u(6), 0xFFFFFFFF);
        ui.canvas().circle(x, y, ui.u(4), color);
    }

    private void write() {
        known = Mth.hsvToRgb(hue, saturation, brightness) & 0xFFFFFF;
        setting.set(known);
    }

    private void read() {
        known = setting.get();
        float red = (known >> 16 & 255) / 255f, green = (known >> 8 & 255) / 255f, blue = (known & 255) / 255f;
        float most = Math.max(red, Math.max(green, blue)), spread = most - Math.min(red, Math.min(green, blue));
        brightness = most;
        saturation = most == 0 ? 0 : spread / most;
        // A grey has no hue of its own: the bar stays where it was.
        if (spread == 0) return;
        float sixths = most == red ? (green - blue) / spread : most == green ? 2 + (blue - red) / spread : 4 + (red - green) / spread;
        hue = (sixths + 6) % 6 / 6;
    }

    /** The setting's colour as a swatch that opens this. */
    static void swatch(Ui ui, ColorSetting setting, float right, float middle) {
        float w = ui.u(48), h = ui.u(22), x = right - w, y = middle - h / 2;
        boolean over = ui.hovers(x, y, w, h);
        ui.canvas().box(x, y, w, h, ui.u(5), OPAQUE | setting.get());
        ui.canvas().outline(x, y, w, h, ui.u(5), ui.hair(), over ? Palette.TEXT : Palette.HOVER);
        ui.canvas().textRight(Type.SMALL, x - ui.u(8), middle, Palette.FAINT, setting.hex());
        if (over) ui.pointer();
        if (ui.clicked(x, y, w, h)) {
            ui.click();
            ui.open(new ColorPicker(setting), right - ui.u(220), y + h + ui.u(6));
        }
    }
}
