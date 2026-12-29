package rabidrat.cb.ui;

import rabidrat.cb.blocks.Favorites;
import rabidrat.cb.remap.GlobalRemap;
import rabidrat.cb.ui.kit.Canvas;
import rabidrat.cb.ui.kit.Field;
import rabidrat.cb.ui.kit.Icon;
import rabidrat.cb.ui.kit.Palette;
import rabidrat.cb.ui.kit.Type;
import rabidrat.cb.ui.kit.Ui;

import java.util.List;
import java.util.function.Consumer;

/**
 * Every block as a grid of pictures under a search field; a click picks one. A block's state can be picked too, by
 * typing it whole: {@code oak_log[axis=x]}. With {@code favorites} a right click makes a block a favourite, and with
 * nothing typed the favourites come first.
 */
final class BlockPicker {
    private static final float FIELD = 30f;
    private static final float CELL = 36f;
    private static final float ICON = 24f;

    private final String id;
    private final boolean favorites;
    private final Consumer<String> picked;
    private final Field search = new Field(120);
    /** What was searched for last, and found. */
    private String query;
    private List<String> found = List.of();

    BlockPicker(String id, boolean favorites, Consumer<String> picked) {
        this.id = id;
        this.favorites = favorites;
        this.picked = picked;
    }

    /** Has what is typed go into the search from now on. */
    void focus(Ui ui) {
        ui.focus(search);
    }

    void clear(Ui ui) {
        search.set("");
        ui.scrollToTop(id);
    }

    void draw(Ui ui, float x, float y, float w, float h) {
        ui.field(id + ".search", x, y, w, ui.u(FIELD), search, Icon.SEARCH, "Search blocks");
        if (!search.text().equals(query)) {
            query = search.text();
            found = BlockIcons.search(query);
            ui.scrollToTop(id);
        }
        float top = y + ui.u(FIELD + 8);
        String state = typedState();
        if (search.takeEnter()) {
            if (state != null) pick(state);
            else if (!query.isBlank() && !found.isEmpty()) pick(found.getFirst());
        }
        if (state != null) {
            top = drawState(ui, state, x, top, w);
        }
        List<String> first = favorites && query.isBlank() ? Favorites.all() : List.of();
        top = ui.canvas().clipLine(top);
        float bottom = ui.canvas().clipLine(y + h), room = bottom - top;
        if (room <= 0) return;
        if (found.isEmpty()) {
            if (state == null) ui.canvas().textCentred(Type.BODY, x + w / 2, top + ui.u(24), Palette.FAINT, "No block called that");
            return;
        }
        float cell = ui.u(CELL), inner = w - ui.u(8);
        int columns = Math.max(1, (int) (inner / cell));
        // What is left of the width goes between the columns.
        float step = columns == 1 ? cell : (inner - cell) / (columns - 1);
        float up = ui.beginScroll(id, x, top, w, room);
        float at = top - up;
        if (!first.isEmpty()) {
            at = heading(ui, "Favourites", x, at);
            at = grid(ui, first, x, at, step, cell, columns, top, bottom);
            at = heading(ui, "All blocks", x, at + ui.u(6));
        }
        at = grid(ui, found, x, at, step, cell, columns, top, bottom);
        ui.endScroll(id, x, top, w, room, at - (top - up));
    }

    private static float heading(Ui ui, String text, float x, float y) {
        ui.canvas().text(Type.SMALL, x + ui.u(2), y + ui.u(9), Palette.FAINT, text);
        return y + ui.u(20);
    }

    private float grid(Ui ui, List<String> blocks, float x, float y, float step, float cell, int columns, float top, float bottom) {
        Canvas canvas = ui.canvas();
        int rows = (blocks.size() + columns - 1) / columns;
        for (int row = Math.max(0, (int) ((top - y) / cell)); row < rows; row++) {
            float cellY = y + row * cell;
            if (cellY >= bottom) break;
            for (int column = 0; column < columns && row * columns + column < blocks.size(); column++) {
                String block = blocks.get(row * columns + column);
                float cellX = Math.round(x + column * step);
                boolean over = ui.hovers(cellX, cellY, cell, cell);
                if (over) {
                    canvas.box(cellX, cellY, cell, cell, ui.u(6), Palette.HOVER);
                    ui.tip(BlockIcons.name(block));
                }
                BlockIcons.draw(canvas, block, cellX + cell / 2, cellY + cell / 2, ui.u(ICON));
                if (favorites && Favorites.contains(block)) {
                    canvas.circle(cellX + cell - ui.u(6), cellY + ui.u(6), ui.u(2.5f), Palette.ACCENT);
                }
                if (ui.clicked(cellX, cellY, cell, cell)) {
                    ui.click();
                    pick(block);
                }
                if (favorites && ui.rightClicked(cellX, cellY, cell, cell)) {
                    ui.click();
                    Favorites.toggle(block);
                }
            }
        }
        return y + rows * cell;
    }

    /** The row that picks the block state typed whole. */
    private float drawState(Ui ui, String state, float x, float y, float w) {
        float h = ui.u(34);
        ui.row(id + ".state", x, y, w, h, false);
        if (ui.clicked(x, y, w, h)) {
            ui.click();
            pick(state);
        }
        BlockIcons.draw(ui.canvas(), state, x + ui.u(20), y + h / 2, ui.u(ICON));
        ui.canvas().text(Type.BODY, x + ui.u(40), y + h / 2, Palette.TEXT, Type.BODY.fit("Use " + BlockIcons.name(state), w - ui.u(48)));
        return y + h + ui.u(6);
    }

    /** What is typed, when it is a block with properties, or null. */
    private String typedState() {
        if (query == null || query.indexOf('[') < 0) return null;
        String id = GlobalRemap.normalizeId(query);
        return GlobalRemap.resolveState(id) == null ? null : id;
    }

    private void pick(String block) {
        picked.accept(block);
    }
}
