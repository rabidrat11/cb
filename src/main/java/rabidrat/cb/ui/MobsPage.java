package rabidrat.cb.ui;

import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.phys.EntityHitResult;
import org.jspecify.annotations.Nullable;
import rabidrat.cb.mobs.CosmeticMobs;
import rabidrat.cb.mobs.CosmeticMobsSettings;
import rabidrat.cb.ui.kit.Canvas;
import rabidrat.cb.ui.kit.Field;
import rabidrat.cb.ui.kit.Icon;
import rabidrat.cb.ui.kit.Palette;
import rabidrat.cb.ui.kit.Type;
import rabidrat.cb.ui.kit.Ui;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Cosmetic Mobs: every kind of mob on the left, the swapped ones first, and on the right the picked one beside what it
 * is drawn as, with every kind to choose from.
 */
final class MobsPage extends Page {
    private static final float ROW = 36f;
    private static final float CELL = 40f;
    private static final float PICTURE = 128f;
    private static final String LIST = "mobs.list";
    private static final String GRID = "mobs.as";

    private static final CosmeticMobsSettings settings = CosmeticMobsSettings.INSTANCE;

    private final Field search = new Field(64);
    private final Field asSearch = new Field(64);
    private final MobPicture real = new MobPicture();
    private final MobPicture drawn = new MobPicture();
    private @Nullable EntityType<?> picked;
    /** The swapped mobs as listed last, so one just swapped doesn't jump to the top under the mouse. */
    private List<EntityType<?>> onTop = List.of();
    private String asQuery = "";

    MobsPage() {
        super(settings);
    }

    @Override
    void opened() {
        onTop = settings.swapped();
        if (picked == null && !onTop.isEmpty()) picked = onTop.getFirst();
    }

    @Override
    void draw(Ui ui, float x, float y, float w, float h) {
        float gap = ui.u(GAP), left = Math.round((w - gap) * 0.43f);
        panel(ui, x, y, left, h);
        drawMobs(ui, x, y, left, h);
        panel(ui, x + left + gap, y, w - left - gap, h);
        drawPicked(ui, x + left + gap, y, w - left - gap, h);
    }

    // ==================== The mobs ====================

    private void drawMobs(Ui ui, float x, float y, float w, float h) {
        float pad = ui.u(GAP), control = ui.u(CONTROL);
        ui.field("mobs.search", x + pad, y + pad, w - pad * 2 - control - ui.u(6), control, search, Icon.SEARCH, "Search mobs");
        float target = x + w - pad - control;
        if (ui.button("mobs.crosshair", target, y + pad, control, control, Icon.TARGET, "", Ui.Look.PLAIN)) pickCrosshair(ui);
        if (ui.hovers(target, y + pad, control, control)) ui.tip("Pick the mob you are looking at");

        String query = search.text().strip().toLowerCase(Locale.ROOT);
        List<EntityType<?>> shown = new ArrayList<>(onTop);
        for (EntityType<?> kind : CosmeticMobs.kinds()) {
            if (!onTop.contains(kind)) shown.add(kind);
        }
        shown.removeIf(kind -> !matches(kind, query));
        float top = ui.canvas().clipLine(y + pad * 1.8f + control), room = ui.canvas().clipLine(y + h - ui.u(4)) - top;
        if (shown.isEmpty()) {
            ui.canvas().textCentred(Type.BODY, x + w / 2, top + ui.u(24), Palette.FAINT, "No mob called that");
            return;
        }
        float row = ui.u(ROW), listX = x + ui.u(6), listW = w - ui.u(8);
        float at = top - ui.beginScroll(LIST, listX, top, listW, room), from = at;
        for (EntityType<?> kind : shown) {
            if (at + row > top && at < top + room) drawMob(ui, kind, listX, at, listW - ui.u(8), row);
            at += row;
        }
        ui.endScroll(LIST, listX, top, listW, room, at - from);
    }

    private void drawMob(Ui ui, EntityType<?> kind, float x, float y, float w, float h) {
        Canvas canvas = ui.canvas();
        String id = LIST + "." + EntityType.getKey(kind);
        CosmeticMobsSettings.Swap swap = settings.swapFor(kind);
        boolean isPicked = kind == picked;
        float middle = y + h / 2, right = x + w - ui.u(10);
        ui.row(id, x, y, w, h, isPicked);
        MobPicture.egg(canvas, kind, x + ui.u(20), middle, ui.u(20));
        if (swap != null) {
            if (ui.hovers(x, y, w, h)) {
                if (ui.icon(id + ".remove", right - ui.u(6), middle, Icon.CROSS, Palette.FAINT, "Draw it as itself again")) settings.remove(kind);
                right -= ui.u(24);
            }
            MobPicture.egg(canvas, swap.as, right - ui.u(10), middle, ui.u(20));
            Icon.ARROW.draw(canvas, right - ui.u(32), middle, ui.u(11), Palette.FAINT);
            right -= ui.u(44);
        }
        float text = x + ui.u(38);
        canvas.text(Type.BODY, text, middle, isPicked || swap != null ? Palette.TEXT : Palette.DIM, Type.BODY.fit(CosmeticMobs.name(kind), right - text));
        if (ui.clicked(x, y, w, h)) {
            ui.click();
            pick(ui, kind);
        }
    }

    private void pickCrosshair(Ui ui) {
        EntityType<?> kind = Minecraft.getInstance().hitResult instanceof EntityHitResult hit ? hit.getEntity().getType() : null;
        if (kind == null) {
            ui.say("You aren't looking at a mob");
        } else if (!CosmeticMobs.kinds().contains(kind)) {
            ui.say(CosmeticMobs.name(kind) + " can't be drawn as something else");
        } else {
            search.set("");
            pick(ui, kind);
            showInList(ui, kind);
        }
    }

    private void showInList(Ui ui, EntityType<?> kind) {
        List<EntityType<?>> listed = new ArrayList<>(onTop);
        for (EntityType<?> each : CosmeticMobs.kinds()) {
            if (!onTop.contains(each)) listed.add(each);
        }
        float row = ui.u(ROW);
        ui.scrollTo(LIST, listed.indexOf(kind) * row, (listed.indexOf(kind) + 1) * row, row * 8);
    }

    private void pick(Ui ui, EntityType<?> kind) {
        if (kind == picked) return;
        picked = kind;
        asSearch.set("");
        ui.scrollToTop(GRID);
    }

    // ==================== What the picked one is drawn as ====================

    private void drawPicked(Ui ui, float x, float y, float w, float h) {
        EntityType<?> kind = picked;
        if (kind == null) {
            empty(ui, x, y, w, h, "Pick a mob on the left", "Every mob of its kind is drawn as the one you choose here, on your screen only.");
            return;
        }
        Canvas canvas = ui.canvas();
        CosmeticMobsSettings.Swap swap = settings.swapFor(kind);
        float pad = ui.u(INSET), left = x + pad, inner = w - pad * 2, at = y + pad;
        float arrow = ui.u(30), box = Math.round((inner - arrow) / 2), boxH = ui.u(PICTURE);
        drawPicture(ui, real, kind, null, kind, "", left, at, box, boxH);
        Icon.ARROW.draw(canvas, left + box + arrow / 2, at + boxH / 2, ui.u(16), swap == null ? Palette.HOVER : Palette.ACCENT);
        drawPicture(ui, drawn, kind, swap, swap == null ? null : swap.as, "Itself, for now", left + box + arrow, at, inner - box - arrow, boxH);
        at += boxH + ui.u(8);

        if (swap != null) {
            float control = ui.u(26), middle = at + control / 2, field = ui.u(52);
            canvas.text(Type.BODY, left, middle, Palette.DIM, "Size");
            float slider = left + ui.u(40);
            ui.slider("mobs.size", slider, middle, inner - ui.u(40) - field - ui.u(12), swap.size.fraction(), swap.size::setFraction);
            ui.value("mobs.size.value", left + inner - field, middle - ui.u(12), field, ui.u(24), swap.size.shown(), swap.size::type);
            if (ui.hovers(left, at, slider - left, control)) ui.tip(swap.size.about());
            at += control + ui.u(8);
        }

        float control = ui.u(CONTROL);
        ui.field("mobs.as.search", left, at, inner, control, asSearch, Icon.SEARCH, "Draw it as");
        at = canvas.clipLine(at + control + ui.u(8));
        drawKinds(ui, kind, swap, left, at, inner, canvas.clipLine(y + h - ui.u(8)) - at);
    }

    /** One of the two mobs, in a sunken box with its name under it; {@code none} in its place when there is none. */
    private static void drawPicture(Ui ui, MobPicture picture, EntityType<?> kind, CosmeticMobsSettings.@Nullable Swap swap, @Nullable EntityType<?> named,
                                    String none, float x, float y, float w, float h) {
        Canvas canvas = ui.canvas();
        canvas.box(x, y, w, h, ui.u(8), Palette.SUNK);
        float name = ui.u(24);
        if (named == null) {
            canvas.textCentred(Type.SMALL, x + w / 2, y + h / 2, Palette.FAINT, none);
            return;
        }
        if (!picture.draw(canvas, kind, swap, x + ui.u(2), y + ui.u(2), w - ui.u(4), h - name, ui.mouseX(), ui.mouseY())) {
            MobPicture.egg(canvas, named, x + w / 2, y + (h - name) / 2, ui.u(48));
        }
        canvas.textCentred(Type.SMALL, x + w / 2, y + h - name / 2 - ui.u(1), Palette.DIM, Type.SMALL.fit(CosmeticMobs.name(named), w - ui.u(12)));
    }

    /** Every kind it can be drawn as, as spawn eggs. */
    private void drawKinds(Ui ui, EntityType<?> kind, CosmeticMobsSettings.@Nullable Swap swap, float x, float y, float w, float h) {
        if (h <= 0) return;
        Canvas canvas = ui.canvas();
        String query = asSearch.text().strip().toLowerCase(Locale.ROOT);
        if (!query.equals(asQuery)) {
            asQuery = query;
            ui.scrollToTop(GRID);
        }
        List<EntityType<?>> shown = new ArrayList<>(CosmeticMobs.kinds());
        shown.removeIf(each -> each == kind || !CosmeticMobs.canStandIn(each) || !matches(each, query));
        if (shown.isEmpty()) {
            canvas.textCentred(Type.BODY, x + w / 2, y + ui.u(24), Palette.FAINT, "No mob called that");
            return;
        }
        if (asSearch.takeEnter() && !query.isEmpty()) settings.swap(kind, shown.getFirst());
        float cell = ui.u(CELL), inner = w - ui.u(8);
        int columns = Math.max(1, (int) (inner / cell)), rows = (shown.size() + columns - 1) / columns;
        float step = columns == 1 ? cell : (inner - cell) / (columns - 1);
        float top = y - ui.beginScroll(GRID, x, y, w, h);
        for (int i = 0; i < shown.size(); i++) {
            float cellX = Math.round(x + i % columns * step), cellY = top + i / columns * cell;
            if (cellY + cell <= y || cellY >= y + h) continue;
            EntityType<?> as = shown.get(i);
            boolean inUse = swap != null && swap.as == as;
            if (inUse) canvas.box(cellX, cellY, cell, cell, ui.u(6), Palette.fade(Palette.ACCENT, 0.22f));
            if (ui.hovers(cellX, cellY, cell, cell)) {
                if (!inUse) canvas.box(cellX, cellY, cell, cell, ui.u(6), Palette.HOVER);
                ui.tip(CosmeticMobs.name(as));
                ui.pointer();
            }
            if (inUse) canvas.outline(cellX, cellY, cell, cell, ui.u(6), ui.hair(), Palette.ACCENT);
            MobPicture.egg(canvas, as, cellX + cell / 2, cellY + cell / 2, ui.u(24));
            if (ui.clicked(cellX, cellY, cell, cell)) {
                ui.click();
                // The size stays when another mob takes its place.
                double size = swap == null ? 1 : swap.size.get();
                settings.swap(kind, as);
                settings.swapFor(kind).size.set(size);
            }
        }
        ui.endScroll(GRID, x, y, w, h, rows * cell);
    }

    private static boolean matches(EntityType<?> kind, String query) {
        return CosmeticMobs.name(kind).toLowerCase(Locale.ROOT).contains(query);
    }
}
