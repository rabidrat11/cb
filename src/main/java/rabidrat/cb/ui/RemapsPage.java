package rabidrat.cb.ui;

import net.minecraft.client.Minecraft;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import org.jspecify.annotations.Nullable;
import rabidrat.cb.remap.BlockRemapsSettings;
import rabidrat.cb.remap.GlobalRemap;
import rabidrat.cb.remap.GlobalRemap.Target;
import rabidrat.cb.remap.RemapProfiles;
import rabidrat.cb.ui.kit.Canvas;
import rabidrat.cb.ui.kit.Field;
import rabidrat.cb.ui.kit.Icon;
import rabidrat.cb.ui.kit.Palette;
import rabidrat.cb.ui.kit.Popover;
import rabidrat.cb.ui.kit.Type;
import rabidrat.cb.ui.kit.Ui;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Block Remaps: the profile in use on top, its remapped blocks on the left, and on the right what the picked one is drawn
 * as, with every block to add from.
 */
final class RemapsPage extends Page {
    private static final float ROW = 38f;
    private static final float TARGET_ROW = 34f;
    /** The most targets shown at once; the rest scroll, so the blocks to add from stay in view. */
    private static final float TARGETS_SHOWN = 4.5f;
    /** The most target pictures in a row of the left list. */
    private static final int PICTURES = 3;
    private static final String LIST = "remaps.sources";

    private final Field search = new Field(64);
    private final BlockPicker targets = new BlockPicker("remaps.targets", false, this::add);
    private final Confirm confirm = new Confirm();
    /** The block whose targets are on the right; it may have none yet, and is saved with its first. */
    private @Nullable String picked;
    /** The profile shown last: a block picked in another one isn't picked in this one. */
    private RemapProfiles.@Nullable Profile shown;
    private boolean showPicked;

    RemapsPage() {
        super(BlockRemapsSettings.INSTANCE);
    }

    @Override
    void draw(Ui ui, float x, float y, float w, float h) {
        RemapProfiles.Profile profile = RemapProfiles.store().active();
        if (profile != shown) {
            shown = profile;
            picked = GlobalRemap.sources().isEmpty() ? null : GlobalRemap.sources().getFirst();
            search.set("");
            ui.scrollToTop(LIST);
        }
        float control = ui.u(CONTROL), gap = ui.u(GAP);
        drawTop(ui, profile, x, y, w, control);
        float top = y + control + gap, height = h - control - gap, left = Math.round((w - gap) * 0.43f);
        panel(ui, x, top, left, height);
        drawSources(ui, x, top, left, height);
        panel(ui, x + left + gap, top, w - left - gap, height);
        drawTargets(ui, x + left + gap, top, w - left - gap, height);
    }

    // ==================== The profile ====================

    /** The profile button, the shape switch, and import and export. */
    private void drawTop(Ui ui, RemapProfiles.Profile profile, float x, float y, float w, float h) {
        Canvas canvas = ui.canvas();
        float button = Math.round((w - ui.u(GAP)) * 0.43f);
        boolean over = ui.hovers(x, y, button, h);
        canvas.box(x, y, button, h, ui.u(6), Palette.mix(Palette.RAISED, Palette.HOVER, ui.animate("remaps.profile", over ? 1 : 0, 18)));
        Icon.FOLDER.draw(canvas, x + ui.u(17), y + h / 2, ui.u(14), Palette.ACCENT);
        String folder = profile.folder().isEmpty() ? "" : profile.folder() + "  /  ";
        float text = x + ui.u(32), room = button - ui.u(56);
        String shownFolder = Type.BODY.width(folder) > room * 0.5f ? "" : folder;
        canvas.text(Type.BODY, text, y + h / 2, Palette.FAINT, shownFolder);
        float used = Type.BODY.width(shownFolder);
        canvas.text(Type.STRONG, text + used, y + h / 2, Palette.TEXT, Type.STRONG.fit(profile.name(), room - used));
        Icon.DOWN.draw(canvas, x + button - ui.u(15), y + h / 2, ui.u(11), Palette.DIM);
        if (over) ui.pointer();
        if (ui.clicked(x, y, button, h)) {
            ui.click();
            ui.open(new ProfileMenu(), x, y + h + ui.u(4));
        }

        float right = x + w;
        float exportW = ui.buttonWidth(null, "Export"), importW = ui.buttonWidth(null, "Import");
        right -= exportW;
        if (ui.button("remaps.export", right, y, exportW, h, "Export", Ui.Look.PLAIN)) {
            Minecraft.getInstance().keyboardHandler.setClipboard(GlobalRemap.exportJson());
            ui.say("Copied " + count(GlobalRemap.sources().size()) + " to the clipboard");
        }
        if (ui.hovers(right, y, exportW, h)) ui.tip("Copy this profile's remaps, to send or to keep");
        right -= importW + ui.u(6);
        if (ui.button("remaps.import", right, y, importW, h, "Import", Ui.Look.PLAIN)) paste(ui);
        if (ui.hovers(right, y, importW, h)) ui.tip("Take remaps from the clipboard, into a new profile when this one has any");

        right -= ui.u(16) + ui.switchWidth();
        BlockRemapsSettings settings = BlockRemapsSettings.INSTANCE;
        if (ui.toggle("remaps.shape", right, y + h / 2, settings.keepShape.get())) settings.keepShape.flip();
        String label = "Keep shape";
        float labelX = right - ui.u(8) - Type.BODY.width(label);
        canvas.text(Type.BODY, labelX, y + h / 2, Palette.DIM, label);
        if (ui.hovers(labelX, y, right + ui.switchWidth() - labelX, h)) ui.tip(settings.keepShape.about());
    }

    private void paste(Ui ui) {
        int read = GlobalRemap.importJson(Minecraft.getInstance().keyboardHandler.getClipboard());
        if (read < 0) ui.say("There are no remaps in the clipboard");
        else ui.say("Imported " + count(read) + " into " + RemapProfiles.store().active().name());
    }

    private static String count(int remaps) {
        return remaps == 1 ? "1 remap" : remaps + " remaps";
    }

    // ==================== The remapped blocks ====================

    private void drawSources(Ui ui, float x, float y, float w, float h) {
        float pad = ui.u(GAP), control = ui.u(CONTROL);
        List<String> sources = new ArrayList<>(GlobalRemap.sources());
        // One just added shows at once, though it has no targets to save yet.
        if (picked != null && !sources.contains(picked)) sources.addFirst(picked);
        ui.field("remaps.search", x + pad, y + pad, w - pad * 2, control, search, Icon.SEARCH, "Search remapped blocks");
        String query = search.text().strip().toLowerCase(Locale.ROOT);
        if (!query.isEmpty()) sources.removeIf(source -> !matches(source, query));

        float footer = y + h - pad - control;
        drawFooter(ui, x + pad, footer, w - pad * 2, control);
        float top = ui.canvas().clipLine(y + pad * 1.8f + control), bottom = ui.canvas().clipLine(footer - pad * 0.8f), room = bottom - top;
        if (sources.isEmpty()) {
            if (query.isEmpty()) empty(ui, x, top, w, room, "Nothing remapped yet", "Add a block, then pick what it is drawn as.");
            else empty(ui, x, top, w, room, "None of these", "Only blocks this profile remaps are searched here.");
            return;
        }
        float row = ui.u(ROW), listX = x + ui.u(6), listW = w - ui.u(8);
        if (showPicked) {
            showPicked = false;
            int index = sources.indexOf(picked);
            if (index >= 0) ui.scrollTo(LIST, index * row, (index + 1) * row, room);
        }
        float at = top - ui.beginScroll(LIST, listX, top, listW, room), from = at;
        for (String source : sources) {
            if (at + row > top && at < bottom) drawSource(ui, source, listX, at, listW - ui.u(8), row);
            at += row;
        }
        ui.endScroll(LIST, listX, top, listW, room, at - from);
    }

    /** Whether a block or anything it is drawn as is called {@code query}. */
    private static boolean matches(String source, String query) {
        if (named(source, query)) return true;
        for (Target target : GlobalRemap.targetsOf(source)) {
            if (named(target.id(), query)) return true;
        }
        return false;
    }

    private static boolean named(String id, String query) {
        return id.replace('_', ' ').contains(query.replace('_', ' ')) || BlockIcons.name(id).toLowerCase(Locale.ROOT).contains(query);
    }

    /** One remapped block: its picture and name, and the pictures of what it is drawn as. */
    private void drawSource(Ui ui, String source, float x, float y, float w, float h) {
        Canvas canvas = ui.canvas();
        String id = LIST + "." + source;
        float middle = y + h / 2, icon = ui.u(24);
        ui.row(id, x, y, w, h, source.equals(picked));
        BlockIcons.draw(canvas, source, x + ui.u(22), middle, icon);

        List<Target> drawnAs = GlobalRemap.targetsOf(source);
        float right = x + w - ui.u(10);
        boolean over = ui.hovers(x, y, w, h);
        if (over) {
            if (ui.icon(id + ".remove", right - ui.u(6), middle, Icon.CROSS, Palette.FAINT, "Stop remapping it")) {
                GlobalRemap.removeSource(source);
                if (source.equals(picked)) picked = null;
            }
            right -= ui.u(24);
        }
        int pictures = Math.min(PICTURES, drawnAs.size());
        if (drawnAs.size() > pictures) {
            String more = "+" + (drawnAs.size() - pictures);
            canvas.textRight(Type.SMALL, right, middle, Palette.FAINT, more);
            right -= Type.SMALL.width(more) + ui.u(5);
        }
        for (int i = pictures - 1; i >= 0; i--) {
            BlockIcons.draw(canvas, drawnAs.get(i).id(), right - ui.u(11), middle, ui.u(20));
            right -= ui.u(23);
        }
        if (pictures > 0) {
            Icon.ARROW.draw(canvas, right - ui.u(9), middle, ui.u(11), Palette.FAINT);
            right -= ui.u(22);
        } else {
            canvas.textRight(Type.SMALL, right, middle, Palette.FAINT, "pick a block");
            right -= Type.SMALL.width("pick a block") + ui.u(8);
        }
        float text = x + ui.u(42);
        canvas.text(Type.BODY, text, middle, source.equals(picked) ? Palette.TEXT : Palette.DIM, Type.BODY.fit(BlockIcons.name(source), right - text));
        if (ui.clicked(x, y, w, h)) {
            ui.click();
            pick(ui, source);
        }
    }

    /** Adding a block, by name or by looking at it, and clearing them all. */
    private void drawFooter(Ui ui, float x, float y, float w, float h) {
        boolean sure = confirm.asks("clear");
        String clear = sure ? "Click again" : "Clear all";
        float clearW = Math.max(ui.buttonWidth(null, "Clear all"), ui.buttonWidth(null, "Click again")), gap = ui.u(6);
        float addW = w - clearW - h - gap * 2;
        if (ui.button("remaps.add", x, y, addW, h, Icon.PLUS, "Add block", Ui.Look.PRIMARY)) {
            ui.open(new AddBlock(ui), x, y - ui.u(AddBlock.HEIGHT) - ui.u(6));
        }
        if (ui.button("remaps.crosshair", x + addW + gap, y, h, h, Icon.TARGET, "", Ui.Look.PLAIN)) addCrosshair(ui);
        if (ui.hovers(x + addW + gap, y, h, h)) ui.tip("Add the block you are looking at");
        if (ui.button("remaps.clear", x + w - clearW, y, clearW, h, clear, sure ? Ui.Look.DANGER : Ui.Look.QUIET) && !GlobalRemap.sources().isEmpty()
            && confirm.click("clear")) {
            GlobalRemap.clear();
            picked = null;
            ui.say("Cleared. The old remaps are in a backup file in config/cb");
        }
    }

    private void addCrosshair(Ui ui) {
        Minecraft client = Minecraft.getInstance();
        BlockState state = client.level != null && client.hitResult instanceof BlockHitResult hit && hit.getType() == HitResult.Type.BLOCK
            ? client.level.getBlockState(hit.getBlockPos()) : null;
        if (state == null || state.isAir()) ui.say("You aren't looking at a block");
        else pick(ui, BuiltInRegistries.BLOCK.getKey(state.getBlock()).toString());
    }

    private void pick(Ui ui, String source) {
        if (source.equals(picked)) return;
        picked = source;
        showPicked = true;
        targets.clear(ui);
        ui.scrollToTop("remaps.drawn_as");
    }

    /** Every block, to add one to the list. */
    private final class AddBlock extends Popover {
        private static final float HEIGHT = 340f;

        private final BlockPicker blocks;

        private AddBlock(Ui ui) {
            blocks = new BlockPicker("remaps.add_block", false, block -> {
                // A whole kind of block is remapped, whatever its state.
                int state = block.indexOf('[');
                search.set("");
                pick(ui, state < 0 ? block : block.substring(0, state));
                ui.closePopover();
            });
        }

        @Override
        protected float width() {
            return 330f;
        }

        @Override
        protected float height() {
            return HEIGHT;
        }

        @Override
        protected void opened(Ui ui) {
            blocks.focus(ui);
        }

        @Override
        protected void draw(Ui ui, float x, float y, float w, float h) {
            float pad = ui.u(10);
            blocks.draw(ui, x + pad, y + pad, w - pad * 2, h - pad * 2);
        }
    }

    // ==================== What the picked one is drawn as ====================

    private void drawTargets(Ui ui, float x, float y, float w, float h) {
        String source = picked;
        if (source == null) {
            empty(ui, x, y, w, h, "Pick a block on the left", "Every block of its kind is drawn as what you choose here, on your screen only.");
            return;
        }
        Canvas canvas = ui.canvas();
        float pad = ui.u(INSET), left = x + pad, inner = w - pad * 2;
        float middle = y + pad + ui.u(16);
        BlockIcons.draw(canvas, source, left + ui.u(16), middle, ui.u(32));
        String name = BlockIcons.name(source);
        canvas.text(Type.TITLE, left + ui.u(42), middle - ui.u(8), Palette.TEXT, Type.TITLE.fit(name, inner - ui.u(42)));
        canvas.text(Type.SMALL, left + ui.u(42), middle + ui.u(9), Palette.FAINT, Type.SMALL.fit(BlockIcons.shortId(source), inner - ui.u(42)));

        List<Target> drawnAs = GlobalRemap.targetsOf(source);
        float at = middle + ui.u(28);
        if (!drawnAs.isEmpty()) {
            canvas.text(Type.SMALL, left, at + ui.u(6), Palette.FAINT, drawnAs.size() == 1 ? "Drawn as" : "Drawn as a mix of");
            at += ui.u(18);
            float row = ui.u(TARGET_ROW), top = canvas.clipLine(at), room = canvas.clipLine(top + Math.min(drawnAs.size(), TARGETS_SHOWN) * row) - top;
            float up = ui.beginScroll("remaps.drawn_as", left, top, inner, room);
            boolean scrolls = drawnAs.size() > TARGETS_SHOWN;
            int total = drawnAs.stream().mapToInt(Target::weight).sum();
            for (int i = 0; i < drawnAs.size(); i++) {
                float rowY = top - up + i * row;
                if (rowY + row > top && rowY < top + room) {
                    drawTarget(ui, source, drawnAs.get(i), i, total, drawnAs.size() > 1, left, rowY, inner - (scrolls ? ui.u(8) : 0), row);
                }
            }
            ui.endScroll("remaps.drawn_as", left, top, inner, room, drawnAs.size() * row);
            at = top + room + ui.u(8);
        }
        canvas.text(Type.SMALL, left, at + ui.u(6), Palette.FAINT, drawnAs.isEmpty() ? "Draw it as" : "Mix in another block");
        at += ui.u(18);
        targets.draw(ui, left, at, inner, y + h - pad - at);
    }

    /** One target: its weight and share, when there are others to share with, and taking it out. */
    private void drawTarget(Ui ui, String source, Target target, int index, int total, boolean mixed, float x, float y, float w, float h) {
        Canvas canvas = ui.canvas();
        String id = "remaps.target." + index;
        float middle = y + h / 2;
        BlockIcons.draw(canvas, target.id(), x + ui.u(14), middle, ui.u(24));
        float right = x + w;
        if (ui.icon(id + ".remove", right - ui.u(11), middle, Icon.CROSS, Palette.FAINT, "Take it out")) GlobalRemap.removeTarget(source, index);
        right -= ui.u(28);
        if (mixed) {
            float share = (float) target.weight() / total;
            float bar = ui.u(44), thick = ui.u(4);
            canvas.textRight(Type.SMALL, right, middle, Palette.DIM, Math.round(share * 100) + "%");
            right -= ui.u(32);
            canvas.box(right - bar, middle - thick / 2, bar, thick, thick / 2, Palette.SUNK);
            canvas.box(right - bar, middle - thick / 2, Math.max(thick, bar * ui.animate(id + ".share", share, 16)), thick, thick / 2, Palette.ACCENT);
            right -= bar + ui.u(10);
            float field = ui.u(36), step = ui.u(22);
            if (ui.icon(id + ".more", right - step / 2, middle, Icon.PLUS, Palette.DIM, "")) GlobalRemap.setWeight(source, index, target.weight() + 1);
            right -= step + ui.u(2);
            ui.value(id + ".weight", right - field, middle - ui.u(11), field, ui.u(22), Integer.toString(target.weight()), typed -> weigh(source, index, typed));
            right -= field + ui.u(2);
            if (ui.icon(id + ".less", right - step / 2, middle, Icon.MINUS, Palette.DIM, "")) GlobalRemap.setWeight(source, index, target.weight() - 1);
            right -= step + ui.u(6);
        }
        float text = x + ui.u(34);
        String name = BlockIcons.name(target.id());
        String fitted = Type.BODY.fit(name, right - text);
        canvas.text(Type.BODY, text, middle, Palette.TEXT, fitted);
        if (!fitted.equals(name) && ui.hovers(x, y, right - x, h)) ui.tip(name);
    }

    private static boolean weigh(String source, int index, String typed) {
        try {
            GlobalRemap.setWeight(source, index, Integer.parseInt(typed.strip()));
            return true;
        } catch (NumberFormatException notANumber) {
            return false;
        }
    }

    private void add(String target) {
        if (picked != null) GlobalRemap.addTarget(picked, target);
    }
}
