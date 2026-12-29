package rabidrat.cb.ui;

import org.jspecify.annotations.Nullable;
import rabidrat.cb.remap.RemapProfiles;
import rabidrat.cb.remap.RemapProfiles.Profile;
import rabidrat.cb.ui.kit.Canvas;
import rabidrat.cb.ui.kit.Field;
import rabidrat.cb.ui.kit.Icon;
import rabidrat.cb.ui.kit.Palette;
import rabidrat.cb.ui.kit.Popover;
import rabidrat.cb.ui.kit.Type;
import rabidrat.cb.ui.kit.Ui;
import rabidrat.cb.util.Profiles;

import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/**
 * Block Remaps' profiles, in their folders: click one to use it, drag it onto a folder to put it there. What a profile
 * or folder can have done to it shows when it is pointed at.
 */
final class ProfileMenu extends Popover {
    private static final float ROW = 30f;
    private static final float INDENT = 16f;

    private static final Profiles<Profile> store = RemapProfiles.store();
    /** The folders shown open. */
    private static final Set<String> open = new HashSet<>();

    private final Field search = new Field(Profiles.MAX_NAME);
    private final Confirm confirm = new Confirm();
    /** The profile being dragged, and the folder it is over ("" for none), or null when it is over nothing. */
    private @Nullable Profile dragged;
    private float draggedFromX;
    private float draggedFromY;
    private @Nullable String over;
    /** Whether the list has yet to be scrolled to the profile in use. */
    private boolean showActive = true;
    /** The folder just made, which the list has yet to be scrolled to. */
    private @Nullable String showFolder;

    ProfileMenu() {
        String folder = store.active().folder();
        if (!folder.isEmpty()) open.add(folder);
    }

    @Override
    protected float width() {
        return 310f;
    }

    @Override
    protected float height() {
        return 400f;
    }

    @Override
    protected void draw(Ui ui, float x, float y, float w, float h) {
        float pad = ui.u(8), control = ui.u(Page.CONTROL);
        ui.field("profiles.search", x + pad, y + pad, w - pad * 2, control, search, Icon.SEARCH, "Search profiles");
        float listTop = ui.canvas().clipLine(y + pad * 2 + control), listBottom = ui.canvas().clipLine(y + h - pad * 2 - control);
        drawList(ui, x + pad, listTop, w - pad * 2, listBottom - listTop);
        drawActions(ui, x + pad, y + h - pad - control, w - pad * 2, control);
        drawDragged(ui);
    }

    /** New, a copy, and a new folder. */
    private void drawActions(Ui ui, float x, float y, float w, float h) {
        float gap = ui.u(6), third = (w - gap * 2) / 3;
        if (ui.button("profiles.new", x, y, third, h, Icon.PLUS, "New", Ui.Look.PLAIN)) added(ui, store.create());
        if (ui.button("profiles.copy", x + third + gap, y, third, h, Icon.COPY, "Copy", Ui.Look.PLAIN)) added(ui, store.copyActive());
        if (ui.button("profiles.folder", x + (third + gap) * 2, y, third, h, Icon.FOLDER, "Folder", Ui.Look.PLAIN)) {
            String folder = store.createFolder();
            open.add(folder);
            search.set("");
            ui.edit(folderId(folder), folder);
            showFolder = folder;
        }
    }

    /** Shows a profile just made, its name ready to be typed. */
    private void added(Ui ui, Profile profile) {
        search.set("");
        if (!profile.folder().isEmpty()) open.add(profile.folder());
        showActive = true;
        ui.edit(profileId(profile), profile.name());
    }

    private void drawList(Ui ui, float x, float y, float w, float h) {
        String query = search.text().strip().toLowerCase(Locale.ROOT);
        float row = ui.u(ROW);
        float up = ui.beginScroll("profiles", x, y, w, h);
        float inner = w - ui.u(8), at = y - up, from = at;
        over = dragged != null && ui.mouseY() >= y && ui.mouseY() < y + h ? "" : null;
        for (Profile profile : List.copyOf(store.all())) {
            if (!profile.folder().isEmpty() || !matches(profile, query)) continue;
            at = drawProfile(ui, profile, x, at, inner, row, 0, y, h, up);
        }
        for (String folder : List.copyOf(store.folders())) {
            List<Profile> inside = store.all().stream().filter(profile -> profile.folder().equals(folder)).toList();
            // A search looks into every folder, by its name too.
            boolean named = !query.isEmpty() && folder.toLowerCase(Locale.ROOT).contains(query);
            List<Profile> shown = named ? inside : inside.stream().filter(profile -> matches(profile, query)).toList();
            if (!query.isEmpty() && shown.isEmpty() && !named) continue;
            boolean isOpen = !query.isEmpty() || open.contains(folder);
            float top = at;
            at = drawFolder(ui, folder, inside.size(), isOpen, x, at, inner, row, y, h, up);
            if (isOpen) {
                for (Profile profile : shown) at = drawProfile(ui, profile, x, at, inner, row, ui.u(INDENT), y, h, up);
            }
            if (over != null && ui.mouseY() >= top && ui.mouseY() < at) over = folder;
        }
        if (at == from) ui.canvas().textCentred(Type.BODY, x + w / 2, y + ui.u(24), Palette.FAINT, "No profile called that");
        ui.endScroll("profiles", x, y, w, h, at - from);
    }

    private static boolean matches(Profile profile, String query) {
        return profile.name().toLowerCase(Locale.ROOT).contains(query);
    }

    private float drawFolder(Ui ui, String folder, int size, boolean isOpen, float x, float y, float w, float row, float top, float height, float up) {
        if (folder.equals(showFolder)) {
            showFolder = null;
            ui.scrollTo("profiles", y - top + up, y - top + up + row, height);
        }
        if (y + row <= top || y >= top + height) return y + row;
        Canvas canvas = ui.canvas();
        String id = folderId(folder);
        float middle = y + row / 2;
        if (ui.edits(id)) {
            ui.editInPlace(id, x + ui.u(34), y + ui.u(3), w - ui.u(34), row - ui.u(6), name -> {
                String typed = name.strip();
                if (!store.renameFolder(folder, typed)) return false;
                if (open.remove(folder)) open.add(typed);
                return true;
            });
        } else {
            boolean pointed = ui.hovers(x, y, w, row);
            ui.row(id, x, y, w, row, false);
            if (folder.equals(over)) canvas.outline(x, y, w, row, ui.u(6), ui.hair(), Palette.ACCENT);
            float right = x + w - ui.u(12);
            if (pointed) {
                right = actions(ui, id, right, middle, true, () -> ui.edit(id, folder), () -> store.deleteFolder(folder),
                    "Delete the folder and keep its profiles");
            } else {
                canvas.textRight(Type.SMALL, right, middle, Palette.FAINT, Integer.toString(size));
                right -= ui.u(24);
            }
            if (ui.clicked(x, y, w, row)) {
                ui.click();
                if (!open.remove(folder)) open.add(folder);
            }
            canvas.text(Type.STRONG, x + ui.u(38), middle, Palette.TEXT, Type.STRONG.fit(folder, right - x - ui.u(40)));
        }
        (isOpen ? Icon.DOWN : Icon.RIGHT).draw(canvas, x + ui.u(10), middle, ui.u(10), Palette.FAINT);
        Icon.FOLDER.draw(canvas, x + ui.u(26), middle, ui.u(14), Palette.DIM);
        return y + row;
    }

    private float drawProfile(Ui ui, Profile profile, float x, float y, float w, float row, float indent, float top, float height, float up) {
        boolean active = profile == store.active();
        if (active && showActive) {
            showActive = false;
            ui.scrollTo("profiles", y - top + up - row * 2, y - top + up + row * 3, height);
        }
        if (y + row <= top || y >= top + height) return y + row;
        String id = profileId(profile);
        float left = x + indent, wide = w - indent, middle = y + row / 2;
        if (ui.edits(id)) {
            ui.editInPlace(id, left, y + ui.u(3), wide, row - ui.u(6), name -> store.rename(profile, name));
            return y + row;
        }
        float right = left + wide - ui.u(12);
        ui.row(id, left, y, wide, row, active);
        if (ui.hovers(left, y, wide, row)) {
            boolean last = store.all().size() == 1;
            right = actions(ui, id, right, middle, !last, () -> ui.edit(id, profile.name()), () -> store.delete(profile), "Delete this profile");
        } else {
            ui.canvas().textRight(Type.SMALL, right, middle, Palette.FAINT, Integer.toString(RemapProfiles.remapCount(profile)));
            right -= ui.u(24);
        }
        if (ui.clicked(left, y, wide, row)) {
            draggedFromX = ui.mouseX();
            draggedFromY = ui.mouseY();
        }
        ui.canvas().text(Type.BODY, left + ui.u(12), middle, active ? Palette.TEXT : Palette.DIM, Type.BODY.fit(profile.name(), right - left - ui.u(16)));
        hold(ui, profile, id, left, y, wide, row);
        return y + row;
    }

    /** A press on a profile: a click uses it, a press that moves away drags it. */
    private void hold(Ui ui, Profile profile, String id, float x, float y, float w, float h) {
        if (ui.drags(id, x, y, w, h)) {
            boolean moved = Math.hypot(ui.mouseX() - draggedFromX, ui.mouseY() - draggedFromY) > ui.u(6);
            if (moved && !store.folders().isEmpty()) dragged = profile;
        } else if (ui.dropped(id)) {
            if (dragged == null) {
                ui.click();
                store.select(profile);
            }
        }
    }

    /** The name of what is being dragged, by the mouse; and putting it where it is let go. */
    private void drawDragged(Ui ui) {
        Profile profile = dragged;
        if (profile == null) return;
        String id = profileId(profile);
        if (!ui.isHeld(id) || ui.dropped(id)) {
            if (over != null) {
                store.move(profile, over);
                if (!over.isEmpty()) open.add(over);
            }
            dragged = null;
            return;
        }
        float w = Type.BODY.width(profile.name()) + ui.u(24), h = ui.u(28), x = ui.mouseX() + ui.u(10), y = ui.mouseY() + ui.u(6);
        ui.canvas().above();
        ui.canvas().shadow(x, y + ui.u(2), w, h, ui.u(6), ui.u(8), Palette.SHADOW);
        ui.canvas().box(x, y, w, h, ui.u(6), Palette.HOVER);
        ui.canvas().text(Type.BODY, x + ui.u(12), y + h / 2, Palette.TEXT, profile.name());
    }

    /** The pencil and the bin at the end of a row; returns where they start. */
    private float actions(Ui ui, String id, float right, float middle, boolean canDelete, Runnable rename, Runnable delete, String deleteTip) {
        float at = right;
        if (canDelete) {
            boolean sure = confirm.asks(id);
            if (ui.icon(id + ".delete", at, middle, Icon.TRASH, sure ? Palette.DANGER : Palette.FAINT, sure ? "Click again to delete" : deleteTip)
                && confirm.click(id)) delete.run();
            at -= ui.u(24);
        }
        if (ui.icon(id + ".rename", at, middle, Icon.PENCIL, Palette.FAINT, "Rename")) rename.run();
        return at - ui.u(16);
    }

    private static String profileId(Profile profile) {
        return "profile." + profile.name();
    }

    private static String folderId(String folder) {
        return "folder." + folder;
    }
}
