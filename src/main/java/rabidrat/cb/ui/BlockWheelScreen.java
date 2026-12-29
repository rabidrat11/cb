package rabidrat.cb.ui;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import rabidrat.cb.blocks.CosmeticBlocks;
import rabidrat.cb.blocks.EditMode;
import rabidrat.cb.blocks.Favorites;
import rabidrat.cb.settings.Keys;
import rabidrat.cb.ui.kit.Canvas;
import rabidrat.cb.ui.kit.KitScreen;
import rabidrat.cb.ui.kit.Palette;
import rabidrat.cb.ui.kit.Type;

import java.util.List;

/** The favourite blocks in a ring while the wheel's key is held: letting go, or a click, makes the one pointed at the brush. */
public final class BlockWheelScreen extends KitScreen {
    /** More would not fit in the ring. */
    private static final int MOST = 12;
    private static final float RING = 104f;
    private static final float SPOT = 24f;
    private static final float HOLE = 46f;

    private List<String> blocks = List.of();
    private boolean done;

    public BlockWheelScreen() {
        super("cb block wheel", null);
    }

    @Override
    public void added() {
        super.added();
        CosmeticBlocks.ensureLoaded();
        List<String> all = Favorites.all();
        blocks = List.copyOf(all.subList(0, Math.min(MOST, all.size())));
    }

    /** The game stays bright behind it: it is only there for a moment. */
    @Override
    public void extractBackground(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float partialTick) {}

    @Override
    protected void draw(Canvas canvas, float screenW, float screenH) {
        if (done) return;
        float x = Math.round(screenW / 2), y = Math.round(screenH / 2);
        float ring = ui.u(RING), spot = ui.u(SPOT), hole = ui.u(HOLE), outer = ring + spot + ui.u(10);
        canvas.shadow(x - outer, y - outer + ui.u(6), outer * 2, outer * 2, outer, ui.u(20), Palette.SHADOW);
        canvas.circle(x, y, outer, Palette.fade(Palette.WINDOW, 0.94f));

        float dx = ui.mouseX() - x, dy = ui.mouseY() - y;
        int pointed = blocks.isEmpty() || Math.hypot(dx, dy) < hole ? -1 : sector(dx, dy);
        for (int i = 0; i < blocks.size(); i++) {
            double angle = 2 * Math.PI * i / blocks.size() - Math.PI / 2;
            float spotX = x + (float) Math.cos(angle) * ring, spotY = y + (float) Math.sin(angle) * ring;
            float lit = ui.animate("wheel." + i, i == pointed ? 1 : 0, 28);
            canvas.circle(spotX, spotY, spot, Palette.mix(Palette.PANEL, Palette.ACCENT, lit));
            BlockIcons.draw(canvas, blocks.get(i), spotX, spotY, ui.u(24));
        }
        canvas.circle(x, y, hole, Palette.PANEL);
        if (blocks.isEmpty()) {
            List<String> lines = Type.SMALL.wrap("Right click blocks in the block selector to keep them here", outer * 1.4f);
            canvas.box(x - outer * 0.8f, y - ui.u(24), outer * 1.6f, ui.u(48), ui.u(8), Palette.PANEL);
            for (int i = 0; i < lines.size(); i++) {
                canvas.textCentred(Type.SMALL, x, y + (i - (lines.size() - 1) / 2f) * Type.SMALL.line(), Palette.DIM, lines.get(i));
            }
        } else {
            String shown = pointed < 0 ? EditMode.brush() : blocks.get(pointed);
            BlockIcons.draw(canvas, shown, x, y - ui.u(8), ui.u(32));
            canvas.textCentred(Type.SMALL, x, y + ui.u(20), Palette.TEXT, Type.SMALL.fit(BlockIcons.name(shown), hole * 1.6f));
        }

        if (!Keys.isHeld(Keys.BLOCK_WHEEL) || ui.clicked(0, 0, screenW, screenH)) {
            done = true;
            if (pointed >= 0) EditMode.setBrush(blocks.get(pointed));
            onClose();
        }
    }

    /** The favourite in a direction from the middle; the first is straight up. */
    private int sector(float dx, float dy) {
        double angle = Math.atan2(dy, dx) + Math.PI / 2;
        return Math.floorMod((int) Math.round(angle / (2 * Math.PI / blocks.size())), blocks.size());
    }
}
