package rabidrat.cb.ui;

import rabidrat.cb.settings.Feature;
import rabidrat.cb.ui.kit.Canvas;
import rabidrat.cb.ui.kit.Palette;
import rabidrat.cb.ui.kit.Type;
import rabidrat.cb.ui.kit.Ui;

import java.util.List;

/** One tab of the menu, for one feature. Kept while the game runs, so the menu opens as it was left. */
abstract class Page {
    /** How tall buttons and fields are, and the room between things, in layout units. */
    static final float CONTROL = 30f;
    static final float GAP = 10f;
    static final float INSET = 12f;

    final Feature feature;

    Page(Feature feature) {
        this.feature = feature;
    }

    abstract void draw(Ui ui, float x, float y, float w, float h);

    /** The menu was opened, or this tab was. */
    void opened() {}

    static void panel(Ui ui, float x, float y, float w, float h) {
        ui.canvas().box(x, y, w, h, ui.u(8), Palette.PANEL);
    }

    /** What a panel says while there is nothing in it: a line, and smaller lines under it, in its middle. */
    static void empty(Ui ui, float x, float y, float w, float h, String line, String more) {
        Canvas canvas = ui.canvas();
        List<String> lines = Type.SMALL.wrap(more, w - ui.u(48));
        float at = y + h / 2 - lines.size() * Type.SMALL.line() / 2;
        canvas.textCentred(Type.STRONG, x + w / 2, at - ui.u(6), Palette.DIM, line);
        for (String each : lines) {
            at += Type.SMALL.line();
            canvas.textCentred(Type.SMALL, x + w / 2, at, Palette.FAINT, each);
        }
    }
}
