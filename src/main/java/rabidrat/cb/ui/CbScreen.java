package rabidrat.cb.ui;

import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import org.jspecify.annotations.Nullable;
import rabidrat.cb.settings.Keys;
import rabidrat.cb.ui.kit.Canvas;
import rabidrat.cb.ui.kit.Icon;
import rabidrat.cb.ui.kit.KitScreen;
import rabidrat.cb.ui.kit.Palette;
import rabidrat.cb.ui.kit.Type;

import java.util.List;

/**
 * cb's menu: a window over the game with a tab for each feature, and the picked one's switch in the corner. The window is
 * moved by its top bar, to look at what is behind it.
 */
public final class CbScreen extends KitScreen {
    private static final float WIDTH = 790f;
    private static final float HEIGHT = 540f;
    private static final float BAR = 48f;
    private static final float PADDING = 12f;

    private static final List<Page> pages = List.of(new BlocksPage(), new RemapsPage(), new MobsPage());
    private static Page page = pages.getFirst();
    /** How far the window was moved from the middle of the screen, in layout units. */
    private static float movedX;
    private static float movedY;
    /** Where in the window its top bar was taken, in pixels. */
    private float takenX;
    private float takenY;

    public CbScreen() {
        this(null);
    }

    public CbScreen(@Nullable Screen parent) {
        super("cb", parent);
    }

    @Override
    public void added() {
        super.added();
        page.opened();
    }

    @Override
    public boolean keyPressed(KeyEvent event) {
        // The key that opens the menu closes it too, unless it is being typed.
        if (!ui.isTyping() && Keys.MENU.matches(event)) {
            onClose();
            return true;
        }
        return super.keyPressed(event);
    }

    @Override
    protected void draw(Canvas canvas, float screenW, float screenH) {
        float margin = ui.u(8);
        float w = Math.min(ui.u(WIDTH), screenW - margin * 2), h = Math.min(ui.u(HEIGHT), screenH - margin * 2);
        float freeX = screenW - w - margin * 2, freeY = screenH - h - margin * 2;
        float x = Math.round(margin + Math.clamp(freeX / 2 + ui.u(movedX), 0, freeX));
        float y = Math.round(margin + Math.clamp(freeY / 2 + ui.u(movedY), 0, freeY));

        canvas.shadow(x, y + ui.u(8), w, h, ui.u(12), ui.u(24), Palette.SHADOW);
        canvas.box(x, y, w, h, ui.u(12), Palette.WINDOW);
        canvas.outline(x, y, w, h, ui.u(12), ui.hair(), Palette.LINE);
        float bar = ui.u(BAR);
        drawBar(canvas, x, y, w, bar);

        float pad = ui.u(PADDING);
        page.draw(ui, x + pad, y + bar, w - pad * 2, h - bar - pad);
        ui.notices(x + w / 2, y + h - ui.u(20));

        // Last, so everything on the bar takes its click first.
        if (ui.drags("window", x, y, w, bar)) {
            if (takenX == 0 && takenY == 0) {
                takenX = ui.mouseX() - x;
                takenY = ui.mouseY() - y;
            }
            float unit = ui.u(100) / 100f;
            movedX = (Math.clamp(ui.mouseX() - takenX - margin, 0, freeX) - freeX / 2) / unit;
            movedY = (Math.clamp(ui.mouseY() - takenY - margin, 0, freeY) - freeY / 2) / unit;
        } else {
            takenX = 0;
            takenY = 0;
        }
    }

    /** The mark, the tabs, the picked feature's switch and the cross. */
    private void drawBar(Canvas canvas, float x, float y, float w, float h) {
        float middle = y + h / 2;
        float mark = ui.u(18), left = x + ui.u(16);
        // Two blocks, one drawn over the other: what cb does.
        canvas.box(left, middle - mark / 2, mark * 0.68f, mark * 0.68f, ui.u(3), Palette.FAINT);
        canvas.box(left + mark * 0.32f, middle - mark * 0.18f, mark * 0.68f, mark * 0.68f, ui.u(3), Palette.ACCENT);

        float at = left + mark + ui.u(18);
        for (Page each : pages) {
            String name = each.feature.name();
            float tab = Type.STRONG.width(name) + ui.u(34), tabH = ui.u(30);
            boolean over = ui.hovers(at, middle - tabH / 2, tab, tabH);
            float lit = ui.animate("tab." + name, each == page ? 1 : over ? 0.5f : 0, 18);
            canvas.box(at, middle - tabH / 2, tab, tabH, ui.u(7), Palette.fade(Palette.RAISED, lit));
            float on = ui.animate("tab.on." + name, each.feature.isEnabled() ? 1 : 0, 14);
            canvas.circle(at + ui.u(13), middle, ui.u(2.75f), Palette.mix(Palette.HOVER, Palette.ACCENT, on));
            canvas.text(Type.STRONG, at + ui.u(22), middle, Palette.mix(Palette.DIM, Palette.TEXT, lit), name);
            if (over) ui.pointer();
            if (ui.clicked(at, middle - tabH / 2, tab, tabH) && each != page) {
                ui.click();
                page = each;
                page.opened();
            }
            at += tab + ui.u(4);
        }

        float right = x + w - ui.u(24);
        if (ui.icon("close", right, middle, Icon.CROSS, Palette.DIM, "")) onClose();
        right -= ui.u(24) + ui.switchWidth();
        if (ui.toggle("on." + page.feature.name(), right, middle, page.feature.isEnabled())) page.feature.toggle();
        canvas.textRight(Type.BODY, right - ui.u(8), middle, page.feature.isEnabled() ? Palette.TEXT : Palette.DIM, page.feature.isEnabled() ? "On" : "Off");
    }
}
