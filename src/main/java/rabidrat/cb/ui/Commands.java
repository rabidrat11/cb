package rabidrat.cb.ui;

import rabidrat.cb.ui.kit.Palette;
import rabidrat.cb.ui.kit.Popover;
import rabidrat.cb.ui.kit.Type;
import rabidrat.cb.ui.kit.Ui;

/** Cosmetic Blocks' commands, for what the menu has no button for. */
final class Commands extends Popover {
    static final float WIDTH = 420f;
    private static final float ROW = 25f;

    private static final String[][] LINES = {
        {"/cb pos1, /cb pos2", "Set a World Edit corner on the block you look at"},
        {"/cb fill stone:3 andesite", "Fill the area, with a mix if you like"},
        {"/cb replace dirt gold_block", "Replace one block in the area"},
        {"/cb remove [block]", "Take the area's cosmetic blocks away"},
        {"/cb copy, /cb paste", "From and to where you stand"},
        {"/cb undo", "Take back the last fill, replace, remove or paste"},
        {"/cb clearselection", "Forget the corners"},
        {"/cb props, /cb state axis x", "The brush's own properties"},
        {"/cb room", "The dungeon room you are in, and clearing it"},
        {"/cb clear", "Take every cosmetic block here away"},
        {"/cb list", "What is placed here"},
    };

    @Override
    protected float width() {
        return WIDTH;
    }

    @Override
    protected float height() {
        return LINES.length * ROW + 18;
    }

    @Override
    protected void draw(Ui ui, float x, float y, float w, float h) {
        float at = y + ui.u(9), row = ui.u(ROW), left = x + ui.u(14);
        for (String[] line : LINES) {
            ui.canvas().text(Type.BODY, left, at + row / 2, Palette.TEXT, line[0]);
            ui.canvas().text(Type.SMALL, left + ui.u(172), at + row / 2, Palette.DIM, Type.SMALL.fit(line[1], w - ui.u(172 + 26)));
            at += row;
        }
    }
}
