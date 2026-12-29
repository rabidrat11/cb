package rabidrat.cb.ui;

import rabidrat.cb.blocks.ConfigSwitcher;
import rabidrat.cb.ui.kit.Field;
import rabidrat.cb.ui.kit.Icon;
import rabidrat.cb.ui.kit.Palette;
import rabidrat.cb.ui.kit.Popover;
import rabidrat.cb.ui.kit.Type;
import rabidrat.cb.ui.kit.Ui;

import java.util.List;

/** Cosmetic Blocks' configs, each a set of placed blocks of its own: click one to use it, or name a new one. */
final class ConfigMenu extends Popover {
    private static final float ROW = 32f;
    private static final float SHOWN = 8f;

    private final Field name = new Field(48);
    private final Confirm confirm = new Confirm();
    /** Read when it is opened and after a change: they are files. */
    private List<String> configs = ConfigSwitcher.list();

    @Override
    protected float width() {
        return 290f;
    }

    @Override
    protected float height() {
        return 8 + Math.min(SHOWN, configs.size()) * ROW + 8 + Page.CONTROL + 8;
    }

    @Override
    protected void draw(Ui ui, float x, float y, float w, float h) {
        float pad = ui.u(8), control = ui.u(Page.CONTROL), row = ui.u(ROW);
        float top = ui.canvas().clipLine(y + pad), room = ui.canvas().clipLine(y + h - pad * 2 - control) - top;
        float at = top - ui.beginScroll("configs", x + pad, top, w - pad * 2, room), from = at;
        for (String config : configs) {
            drawConfig(ui, config, x + pad, at, w - pad * 2 - ui.u(6), row);
            at += row;
        }
        ui.endScroll("configs", x + pad, top, w - pad * 2, room, at - from);

        float bottom = y + h - pad - control, add = ui.buttonWidth(null, "Create");
        ui.field("configs.name", x + pad, bottom, w - pad * 2 - add - ui.u(6), control, name, null, "New config");
        if (ui.button("configs.create", x + w - pad - add, bottom, add, control, "Create", Ui.Look.PLAIN) | name.takeEnter()) create(ui);
    }

    private void create(Ui ui) {
        String typed = name.text().strip();
        if (typed.isEmpty()) {
            ui.focus(name);
        } else if (ConfigSwitcher.create(typed)) {
            ConfigSwitcher.load(typed);
            configs = ConfigSwitcher.list();
            name.set("");
        } else {
            ui.say("There is a config called that, or a file can't be");
        }
    }

    private void drawConfig(Ui ui, String config, float x, float y, float w, float h) {
        String id = "config." + config;
        boolean active = config.equals(ConfigSwitcher.active());
        float right = x + w - ui.u(8);
        ui.row(id, x, y, w, h, active);
        // The default one is always there.
        if (!config.equals("default") && ui.hovers(x, y, w, h)) {
            boolean sure = confirm.asks(id);
            String tip = sure ? "Click again to delete" : "Delete it and its blocks";
            if (ui.icon(id + ".delete", right - ui.u(6), y + h / 2, Icon.TRASH, sure ? Palette.DANGER : Palette.FAINT, tip) && confirm.click(id)) {
                ConfigSwitcher.delete(config);
                configs = ConfigSwitcher.list();
            }
            right -= ui.u(26);
        }
        ui.canvas().text(Type.BODY, x + ui.u(12), y + h / 2, active ? Palette.TEXT : Palette.DIM, Type.BODY.fit(config, right - x - ui.u(14)));
        if (ui.clicked(x, y, w, h)) {
            ui.click();
            ConfigSwitcher.load(config);
        }
    }
}
