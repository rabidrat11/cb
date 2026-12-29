package rabidrat.cb.ui;

import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import org.jspecify.annotations.Nullable;
import rabidrat.cb.blocks.CosmeticBlocks;
import rabidrat.cb.blocks.EditMode;
import rabidrat.cb.settings.Keys;
import rabidrat.cb.ui.kit.Canvas;
import rabidrat.cb.ui.kit.KitScreen;
import rabidrat.cb.ui.kit.Palette;
import rabidrat.cb.ui.kit.Type;

/** Every block, to pick the brush from: a click takes one and closes it, a right click makes one a favourite. */
public final class BlockSelectorScreen extends KitScreen {
    private static final float WIDTH = 460f;
    private static final float HEIGHT = 480f;

    private final BlockPicker blocks = new BlockPicker("selector", true, block -> {
        EditMode.setBrush(block);
        onClose();
    });

    public BlockSelectorScreen(@Nullable Screen parent) {
        super("cb block selector", parent);
    }

    @Override
    public void added() {
        super.added();
        CosmeticBlocks.ensureLoaded();
        blocks.focus(ui);
    }

    @Override
    public boolean keyPressed(KeyEvent event) {
        // It opens ready to type, so one Escape closes it, and so does its own key once nothing is typed.
        if (event.isEscape() || !ui.isTyping() && Keys.BLOCK_SELECTOR.matches(event)) {
            onClose();
            return true;
        }
        return super.keyPressed(event);
    }

    @Override
    protected void draw(Canvas canvas, float screenW, float screenH) {
        float margin = ui.u(8);
        float w = Math.min(ui.u(WIDTH), screenW - margin * 2), h = Math.min(ui.u(HEIGHT), screenH - margin * 2);
        float x = Math.round((screenW - w) / 2), y = Math.round((screenH - h) / 2);
        canvas.shadow(x, y + ui.u(8), w, h, ui.u(12), ui.u(24), Palette.SHADOW);
        canvas.box(x, y, w, h, ui.u(12), Palette.WINDOW);
        canvas.outline(x, y, w, h, ui.u(12), ui.hair(), Palette.LINE);
        float pad = ui.u(14), head = ui.u(36), middle = y + pad + head / 2;
        BlockIcons.draw(canvas, EditMode.brush(), x + pad + ui.u(16), middle, ui.u(32));
        canvas.text(Type.STRONG, x + pad + ui.u(42), middle - ui.u(8), Palette.TEXT, Type.STRONG.fit(BlockIcons.name(EditMode.brush()), w - pad * 2 - ui.u(42)));
        canvas.text(Type.SMALL, x + pad + ui.u(42), middle + ui.u(9), Palette.FAINT,
            "Your brush. Click a block to change it, right click to keep it as a favourite");
        float top = y + pad + head + ui.u(12);
        blocks.draw(ui, x + pad, top, w - pad * 2, y + h - ui.u(10) - top);
    }
}
