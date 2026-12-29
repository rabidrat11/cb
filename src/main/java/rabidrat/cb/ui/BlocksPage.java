package rabidrat.cb.ui;

import net.minecraft.client.KeyMapping;
import org.jspecify.annotations.Nullable;
import rabidrat.cb.blocks.ConfigSwitcher;
import rabidrat.cb.blocks.CosmeticBlocks;
import rabidrat.cb.blocks.CosmeticBlocksSettings;
import rabidrat.cb.blocks.CosmeticCommands;
import rabidrat.cb.blocks.CosmeticFiles;
import rabidrat.cb.blocks.EditMode;
import rabidrat.cb.blocks.Freecam;
import rabidrat.cb.blocks.ReplacementStore;
import rabidrat.cb.blocks.Ruler;
import rabidrat.cb.blocks.WorldEditMode;
import rabidrat.cb.settings.ColorSetting;
import rabidrat.cb.settings.Keys;
import rabidrat.cb.settings.NumberSetting;
import rabidrat.cb.settings.Setting;
import rabidrat.cb.settings.Toggle;
import rabidrat.cb.ui.kit.Canvas;
import rabidrat.cb.ui.kit.Icon;
import rabidrat.cb.ui.kit.Palette;
import rabidrat.cb.ui.kit.Popover;
import rabidrat.cb.ui.kit.Type;
import rabidrat.cb.ui.kit.Ui;

import java.util.List;
import java.util.Locale;
import java.util.function.BooleanSupplier;

/**
 * Cosmetic Blocks: the config in use on top, the brush and the tools with their keys on the left, and the settings on
 * the right.
 */
final class BlocksPage extends Page {
    private static final float ROW = 34f;
    private static final float HEADING = 26f;

    private static final CosmeticBlocksSettings settings = CosmeticBlocksSettings.INSTANCE;

    /** A tool with a key; {@code on} is null for one that opens something instead of staying on. */
    private record Tool(String name, String about, @Nullable KeyMapping key, @Nullable BooleanSupplier on, Runnable use) {}

    private static final List<Tool> TOOLS = List.of(
        new Tool("Edit", "Right click draws a block as the brush, left click takes it away, middle click picks a brush", Keys.EDIT_MODE,
            EditMode::editing, EditMode::toggle),
        new Tool("Place in the air", "The brush goes against the face you look at instead of over the block", Keys.PLACE_MODE,
            settings.placeMode::get, CosmeticBlocks::togglePlaceMode),
        new Tool("Fill connected", "A click fills every connected block of the same type", null, EditMode::fillMode, EditMode::toggleFillMode),
        new Tool("World Edit", "Left and right click set the corners of an area; then /cb fill, replace, copy, paste or undo", Keys.WORLD_EDIT,
            WorldEditMode::active, WorldEditMode::toggle),
        new Tool("Ruler", "Right click the start, then the end, to place a straight line of the brush", Keys.RULER, Ruler::active, Ruler::toggle),
        new Tool("Freecam", "Fly the camera alone and build from it; you stay where you are", Keys.FREECAM, Freecam::active, Freecam::toggle));

    /** The keys that open something. */
    private record Opener(String name, String about, KeyMapping key) {}

    private static final List<Opener> OPENERS = List.of(
        new Opener("Block selector", "Every block, to pick a brush from", Keys.BLOCK_SELECTOR),
        new Opener("Block wheel", "Hold it to pick a brush from your favourites", Keys.BLOCK_WHEEL),
        new Opener("This menu", "", Keys.MENU));

    private static final List<String> SHAPES = List.of("Block", "Fence", "Wall", "Pane");

    /** The settings under a heading. */
    private record Group(String name, List<Setting<?>> settings) {}

    private static final List<Group> GROUPS = List.of(
        new Group("Blocks", List.of(settings.onlyInDungeons, settings.roomScanning, settings.keepBlockSize)),
        new Group("Tools", List.of(settings.fillModeLimit, settings.fillOnClick, settings.freecamSpeed)),
        new Group("Outlines", List.of(settings.showReplacedBlocks, settings.overlayColor, settings.overlayRange)),
        new Group("Water and lava", List.of(settings.lavaAsWater, settings.customWaterColor, settings.waterColor)));

    BlocksPage() {
        super(settings);
    }

    @Override
    void opened() {
        CosmeticBlocks.ensureLoaded();
    }

    @Override
    void draw(Ui ui, float x, float y, float w, float h) {
        float control = ui.u(CONTROL), gap = ui.u(GAP), left = Math.round((w - gap) * 0.48f);
        drawTop(ui, x, y, w, left, control);
        float top = y + control + gap, height = h - control - gap;
        panel(ui, x, top, left, height);
        drawTools(ui, x, top, left, height);
        panel(ui, x + left + gap, top, w - left - gap, height);
        drawSettings(ui, x + left + gap, top, w - left - gap, height);
    }

    // ==================== The config ====================

    private void drawTop(Ui ui, float x, float y, float w, float button, float h) {
        Canvas canvas = ui.canvas();
        boolean over = ui.hovers(x, y, button, h);
        canvas.box(x, y, button, h, ui.u(6), Palette.mix(Palette.RAISED, Palette.HOVER, ui.animate("blocks.config", over ? 1 : 0, 18)));
        Icon.FOLDER.draw(canvas, x + ui.u(17), y + h / 2, ui.u(14), Palette.ACCENT);
        int blocks = ReplacementStore.count();
        String count = blocks == 1 ? "1 block here" : blocks + " blocks here";
        float countX = x + button - ui.u(28);
        canvas.textRight(Type.SMALL, countX, y + h / 2, Palette.FAINT, count);
        canvas.text(Type.STRONG, x + ui.u(32), y + h / 2, Palette.TEXT,
            Type.STRONG.fit(ConfigSwitcher.active(), countX - Type.SMALL.width(count) - x - ui.u(42)));
        Icon.DOWN.draw(canvas, x + button - ui.u(15), y + h / 2, ui.u(11), Palette.DIM);
        if (over) ui.pointer();
        if (ui.clicked(x, y, button, h)) {
            ui.click();
            ui.open(new ConfigMenu(), x, y + h + ui.u(4));
        }

        float right = x + w, gap = ui.u(6);
        float commands = ui.buttonWidth(null, "Commands"), backup = ui.buttonWidth(null, "Back up"), take = ui.buttonWidth(null, "Import");
        right -= commands;
        if (ui.button("blocks.commands", right, y, commands, h, "Commands", Ui.Look.PLAIN)) {
            ui.open(new Commands(), right + commands - ui.u(Commands.WIDTH), y + h + ui.u(4));
        }
        right -= backup + gap;
        if (ui.button("blocks.backup", right, y, backup, h, "Back up", Ui.Look.PLAIN)) ui.say(sentence(CosmeticFiles.backup()));
        if (ui.hovers(right, y, backup, h)) ui.tip("Zip every config into config/cb/backups");
        right -= take + gap;
        if (ui.button("blocks.import", right, y, take, h, "Import", Ui.Look.PLAIN)) ui.say(sentence(CosmeticCommands.importCb()));
        if (ui.hovers(right, y, take, h)) ui.tip("Take over what the cosmetic-blocks mod saved. Its files stay as they are");
    }

    private static String sentence(String text) {
        return Character.toUpperCase(text.charAt(0)) + text.substring(1);
    }

    // ==================== The brush and the tools ====================

    private void drawTools(Ui ui, float x, float y, float w, float h) {
        Canvas canvas = ui.canvas();
        float pad = ui.u(INSET), left = x + pad, inner = w - pad * 2;
        float at = y - ui.beginScroll("blocks.tools", x, y, w, h), from = at;
        at += pad;

        float card = ui.u(52), middle = at + card / 2;
        boolean over = ui.hovers(left, at, inner, card);
        canvas.box(left, at, inner, card, ui.u(7), Palette.mix(Palette.RAISED, Palette.HOVER, ui.animate("blocks.brush", over ? 1 : 0, 18)));
        BlockIcons.draw(canvas, EditMode.brush(), left + ui.u(28), middle, ui.u(32));
        float text = left + ui.u(54), change = Type.BODY.width("Change");
        float room = inner - ui.u(54) - change - ui.u(24);
        canvas.text(Type.STRONG, text, middle - ui.u(8), Palette.TEXT, Type.STRONG.fit(BlockIcons.name(EditMode.brush()), room));
        canvas.text(Type.SMALL, text, middle + ui.u(9), Palette.FAINT, Type.SMALL.fit("Brush: " + BlockIcons.shortId(EditMode.brush()), room));
        canvas.textRight(Type.BODY, left + inner - ui.u(12), middle, over ? Palette.TEXT : Palette.DIM, "Change");
        if (over) ui.pointer();
        if (ui.clicked(left, at, inner, card)) {
            ui.click();
            ui.open(new Brushes(ui), left, at + card + ui.u(4));
        }
        at += card + ui.u(8);

        drawShapes(ui, left, at, inner, ui.u(28));
        at += ui.u(28 + 8);

        float row = ui.u(ROW);
        for (Tool tool : TOOLS) {
            drawTool(ui, tool.name, tool.about, tool.key, left, at, inner, row);
            if (tool.on != null && ui.toggle("blocks.tool." + tool.name, left + inner - ui.switchWidth(), at + row / 2, tool.on.getAsBoolean())) tool.use.run();
            at += row;
        }
        at += ui.u(6);
        canvas.box(left, at, inner, ui.hair(), 0, Palette.LINE);
        at += ui.u(6);
        for (Opener opener : OPENERS) {
            drawTool(ui, opener.name, opener.about, opener.key, left, at, inner, row);
            at += row;
        }
        at += ui.u(8);
        ui.endScroll("blocks.tools", x, y, w, h, at - from);
    }

    /** A tool's name, saying what it does when pointed at, and its key. */
    private static void drawTool(Ui ui, String name, String about, @Nullable KeyMapping key, float x, float y, float w, float h) {
        float keyW = ui.u(82), keyX = x + w - ui.switchWidth() - ui.u(10) - keyW;
        ui.canvas().text(Type.BODY, x + ui.u(2), y + h / 2, Palette.TEXT, Type.BODY.fit(name, keyX - x - ui.u(8)));
        if (!about.isEmpty() && ui.hovers(x, y, keyX - x, h)) ui.tip(about);
        if (key != null) ui.key(key, keyX, y + (h - ui.u(22)) / 2, keyW, ui.u(22));
    }

    /** What a placed block is shaped as: itself, or a fence, wall or pane with its texture. */
    private static void drawShapes(Ui ui, float x, float y, float w, float h) {
        Canvas canvas = ui.canvas();
        canvas.box(x, y, w, h, ui.u(6), Palette.SUNK);
        String shape = EditMode.currentShape();
        float part = w / SHAPES.size();
        for (int i = 0; i < SHAPES.size(); i++) {
            String name = SHAPES.get(i), id = name.toLowerCase(Locale.ROOT);
            boolean on = i == 0 ? shape == null : id.equals(shape);
            float partX = x + part * i, inset = ui.u(3);
            boolean over = ui.hovers(partX, y, part, h);
            float lit = ui.animate("blocks.shape." + id, on ? 1 : over ? 0.4f : 0, 20);
            canvas.box(partX + inset, y + inset, part - inset * 2, h - inset * 2, ui.u(4), Palette.fade(Palette.HOVER, lit));
            canvas.textCentred(Type.BODY, partX + part / 2, y + h / 2, on ? Palette.TEXT : Palette.DIM, name);
            if (over) {
                ui.pointer();
                ui.tip(i == 0 ? "Blocks are drawn as they are" : "New blocks are drawn as a " + id + " with the brush's texture");
            }
            if (ui.clicked(partX, y, part, h)) {
                ui.click();
                EditMode.setShape(i == 0 ? null : id);
            }
        }
    }

    /** Every block, to change the brush. */
    private static final class Brushes extends Popover {
        private final BlockPicker blocks;

        private Brushes(Ui ui) {
            blocks = new BlockPicker("blocks.brushes", true, block -> {
                EditMode.setBrush(block);
                ui.closePopover();
            });
        }

        @Override
        protected float width() {
            return 344f;
        }

        @Override
        protected float height() {
            return 340f;
        }

        @Override
        protected void opened(Ui ui) {
            blocks.focus(ui);
        }

        @Override
        protected void draw(Ui ui, float x, float y, float w, float h) {
            float pad = ui.u(10), hint = ui.u(22);
            blocks.draw(ui, x + pad, y + pad, w - pad * 2, h - pad - hint);
            ui.canvas().textCentred(Type.SMALL, x + w / 2, y + h - hint / 2, Palette.FAINT, "Right click a block to keep it as a favourite");
        }
    }

    // ==================== The settings ====================

    private void drawSettings(Ui ui, float x, float y, float w, float h) {
        float pad = ui.u(INSET), left = x + pad, inner = w - pad * 2 - ui.u(4), row = ui.u(ROW);
        float at = y - ui.beginScroll("blocks.settings", x, y, w, h), from = at;
        at += ui.u(8);
        for (Group group : GROUPS) {
            ui.canvas().text(Type.SMALL, left, at + ui.u(HEADING) / 2, Palette.FAINT, group.name);
            at += ui.u(HEADING);
            for (Setting<?> setting : group.settings) {
                drawSetting(ui, setting, left, at, inner, row);
                at += row;
            }
            at += ui.u(6);
        }
        ui.endScroll("blocks.settings", x, y, w, h, at - from);
    }

    private static void drawSetting(Ui ui, Setting<?> setting, float x, float y, float w, float h) {
        float middle = y + h / 2, right = x + w;
        String id = "blocks.setting." + setting.key();
        float free;
        switch (setting) {
            case Toggle toggle -> {
                free = right - ui.switchWidth();
                if (ui.toggle(id, free, middle, toggle.get())) toggle.flip();
            }
            case NumberSetting number -> {
                float value = ui.u(48), slider = ui.u(110);
                ui.value(id + ".value", right - value, middle - ui.u(11), value, ui.u(22), number.shown(), number::type);
                free = right - value - ui.u(10) - slider;
                ui.slider(id, free, middle, slider, number.fraction(), number::setFraction);
            }
            case ColorSetting color -> {
                free = right - ui.u(110);
                ColorPicker.swatch(ui, color, right, middle);
            }
            default -> throw new IllegalStateException("Nothing draws " + setting.key());
        }
        ui.canvas().text(Type.BODY, x, middle, Palette.TEXT, Type.BODY.fit(setting.name(), free - x - ui.u(8)));
        if (!setting.about().isEmpty() && ui.hovers(x, y, free - x, h)) ui.tip(setting.about());
    }
}
