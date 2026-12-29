package rabidrat.cb.ui.kit;

import com.mojang.blaze3d.platform.InputConstants;
import com.mojang.blaze3d.platform.cursor.CursorType;
import com.mojang.blaze3d.platform.cursor.CursorTypes;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.input.CharacterEvent;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import org.jspecify.annotations.Nullable;
import rabidrat.cb.settings.Keys;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;
import java.util.function.Predicate;

/**
 * The controls of cb's screens, drawn anew every frame: a page calls {@link #button} and the like where it wants them
 * and gets back whether they were used. What must last from one frame to the next (how far a list is scrolled, how lit a
 * hovered button is) is kept here under the control's id. Positions and sizes are screen pixels; {@link #u} turns layout
 * units into them.
 */
public final class Ui {
    /** How a {@link #button} looks: the main one, an ordinary one, one that is only its label, one that destroys. */
    public enum Look { PRIMARY, PLAIN, QUIET, DANGER }

    private static final class Scroll {
        float at;
        float wanted;
        float longest;
        /** Where in the scrollbar's handle it was taken, or -1. */
        float heldAt = -1;
    }

    private static final int BUTTONS = 3;
    private static final float TIP_AFTER = 0.45f;
    private static final float NOTICE_SECONDS = 3f;
    private static final float CLICK_VOLUME = 0.2f;

    private final Map<String, Float> animations = new HashMap<>();
    private final Map<String, Scroll> scrolls = new HashMap<>();

    private Canvas canvas;
    private float unit = 1;
    private float seconds;
    private long lastFrame;

    private float mouseX;
    private float mouseY;
    private final boolean[] pressed = new boolean[BUTTONS];
    private final boolean[] down = new boolean[BUTTONS];
    private boolean doubleClick;
    /** Whether the press of this frame was used by a control: what lies under it doesn't get it too. */
    private boolean taken;
    private float wheel;
    /** Whether what is drawn now can be pointed at: not while a popover is over it. */
    private boolean live;
    /** The control the mouse button went down on; it alone follows the mouse until the button is let go. */
    private @Nullable String held;

    private @Nullable Field focused;
    private boolean fieldClicked;
    /** The value being typed over in place, and the field it is typed in. */
    private @Nullable String editing;
    private final Field editor = new Field(64);
    /** Who gets what is typed in {@link #editor}. */
    private Predicate<String> editTyped = text -> true;

    private @Nullable Popover popover;
    private boolean popoverIsNew;
    /** The key that waits for the button it is to be set to. */
    private @Nullable KeyMapping listening;

    /** What was just done, said at the bottom of the window for a moment. */
    private String notice = "";
    private float noticeFor;

    private @Nullable String tip;
    private @Nullable String lastTip;
    private float tipFor;

    // ==================== Frames ====================

    /** Starts a frame, on a screen where a layout unit is {@code unit} pixels. */
    void begin(GuiGraphicsExtractor graphics, float unit, double guiX, double guiY) {
        int guiScale = Minecraft.getInstance().getWindow().getGuiScale();
        canvas = new Canvas(graphics, guiScale);
        this.unit = unit;
        for (Type type : Type.values()) type.fit(unit);
        long now = System.nanoTime();
        seconds = lastFrame == 0 ? 0 : Math.min((now - lastFrame) / 1e9f, 0.1f);
        lastFrame = now;
        mouseX = (float) (guiX * guiScale);
        mouseY = (float) (guiY * guiScale);
        live = popover == null;
        fieldClicked = false;
        taken = false;
        tip = null;
    }

    /** Draws what is over the page (the popover, the tip) and ends the frame. */
    void end() {
        Popover open = popover;
        if (open != null) {
            canvas.above();
            live = true;
            open.w = u(open.width());
            open.h = u(open.height());
            boolean outside = !(mouseX >= open.x && mouseX < open.x + open.w && mouseY >= open.y && mouseY < open.y + open.h);
            if (popoverIsNew) {
                popoverIsNew = false;
            } else if (outside && (pressed[0] || pressed[1])) {
                closePopover();
                open = null;
            }
        }
        if (open != null) {
            float shown = animate("popover", 1, 22);
            float screenW = canvas.graphics().guiWidth() * canvas.guiScale(), screenH = canvas.graphics().guiHeight() * canvas.guiScale();
            float edge = u(6);
            open.x = Math.round(Math.clamp(open.x, edge, Math.max(edge, screenW - open.w - edge)));
            open.y = Math.round(Math.clamp(open.y, edge, Math.max(edge, screenH - open.h - edge)));
            canvas.shadow(open.x, open.y + u(4), open.w, open.h, u(8), u(14), Palette.fade(Palette.SHADOW, shown));
            canvas.box(open.x, open.y, open.w, open.h, u(8), Palette.PANEL);
            canvas.outline(open.x, open.y, open.w, open.h, u(8), hair(), Palette.HOVER);
            open.draw(this, open.x, open.y, open.w, open.h);
        }
        if (pressed[0] && !fieldClicked) focus(null);
        drawTip();
        if (!down[0] && !pressed[0]) held = null;
        pressed[0] = pressed[1] = pressed[2] = false;
        doubleClick = false;
        wheel = 0;
    }

    /** The screen was closed. */
    void close() {
        closePopover();
        focus(null);
        listening = null;
    }

    // ==================== What the player does ====================

    void mousePressed(int button, boolean twice) {
        int index = index(button);
        if (listening != null) {
            // The left and right buttons are for the menu; any other can be a key.
            if (index != 0 && index != 1) Keys.bind(listening, InputConstants.Type.MOUSE.getOrCreate(button));
            listening = null;
            return;
        }
        if (index < 0) return;
        pressed[index] = true;
        down[index] = true;
        doubleClick = twice && index == 0;
    }

    void mouseReleased(int button) {
        int index = index(button);
        if (index >= 0) down[index] = false;
    }

    /** The game's number for a mouse button as left 0, right 1 and middle 2, or -1 for another. */
    private static int index(int button) {
        if (button == InputConstants.MOUSE_BUTTON_LEFT) return 0;
        if (button == InputConstants.MOUSE_BUTTON_RIGHT) return 1;
        return button == InputConstants.MOUSE_BUTTON_MIDDLE ? 2 : -1;
    }

    void scrolled(double amount) {
        wheel += (float) amount;
    }

    /** A key: for the key being set, the field typed in, or to close what is open. False when nothing wanted it. */
    boolean keyPressed(KeyEvent event) {
        if (listening != null) {
            Keys.bind(listening, event.isEscape() ? InputConstants.UNKNOWN : InputConstants.getKey(event));
            listening = null;
            return true;
        }
        if (focused != null) {
            if (event.isEscape()) {
                // What was typed over a value is dropped with it.
                editing = null;
                focus(null);
                return true;
            }
            if (focused.keyPressed(event)) return true;
        }
        if (popover != null && event.isEscape()) {
            closePopover();
            return true;
        }
        return false;
    }

    boolean charTyped(CharacterEvent event) {
        return focused != null && focused.charTyped(event);
    }

    /** Whether the player is typing or setting a key, so no key means anything else now. */
    public boolean isTyping() {
        return focused != null || listening != null;
    }

    // ==================== Looks ====================

    public Canvas canvas() {
        return canvas;
    }

    /** Layout units as whole pixels. */
    public float u(float units) {
        return Math.round(units * unit);
    }

    /** The width of a hairline. */
    public float hair() {
        return Math.max(1, Math.round(unit * 0.75f));
    }

    /** Moves the number kept as {@code id} toward {@code target}, quicker with a bigger {@code speed}, and returns it. */
    public float animate(String id, float target, float speed) {
        float now = animations.getOrDefault(id, id.equals("popover") ? 0f : target);
        now += (target - now) * (1 - (float) Math.exp(-speed * seconds));
        if (Math.abs(target - now) < 0.002f) now = target;
        animations.put(id, now);
        return now;
    }

    // ==================== The mouse ====================

    public float mouseX() {
        return mouseX;
    }

    public float mouseY() {
        return mouseY;
    }

    public boolean hovers(float x, float y, float w, float h) {
        return live && held == null && inside(x, y, w, h);
    }

    private boolean inside(float x, float y, float w, float h) {
        return mouseX >= x && mouseX < x + w && mouseY >= y && mouseY < y + h && canvas.inClip(mouseX, mouseY);
    }

    /**
     * Whether the left button was pressed on the rectangle this frame, and not on a control drawn over it before.
     * {@link #click} takes the press.
     */
    public boolean clicked(float x, float y, float w, float h) {
        return pressed[0] && !taken && hovers(x, y, w, h);
    }

    public boolean rightClicked(float x, float y, float w, float h) {
        return pressed[1] && !taken && hovers(x, y, w, h);
    }

    /**
     * Whether the left button was pressed on the rectangle and is still down, wherever the mouse is now. True for the
     * frame of the press in any case: a quick click can be over before it is drawn.
     */
    public boolean drags(String id, float x, float y, float w, float h) {
        if (clicked(x, y, w, h)) held = id;
        return id.equals(held) && (down[0] || pressed[0]);
    }

    /** Whether {@code id} was let go this frame, after {@link #drags}. */
    public boolean dropped(String id) {
        return id.equals(held) && !down[0] && !pressed[0];
    }

    public boolean isHeld(String id) {
        return id.equals(held);
    }

    /** Takes this frame's press, with the game's click sound. */
    public void click() {
        taken = true;
        Minecraft.getInstance().getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.UI_BUTTON_CLICK.value(), 1f, CLICK_VOLUME));
    }

    /** Shows the hand, over something of the page's own that can be clicked. */
    public void pointer() {
        cursor(CursorTypes.POINTING_HAND);
    }

    private void cursor(CursorType type) {
        canvas.graphics().requestCursor(type);
    }

    /** Says {@code text} beside the mouse once it has rested here. */
    public void tip(String text) {
        tip = text;
    }

    /** Says what was just done, at the bottom of the window. */
    public void say(String text) {
        notice = text;
        noticeFor = NOTICE_SECONDS;
    }

    /** Draws what {@link #say} was told, its bottom edge at {@code bottom}. The screen's last thing to draw. */
    public void notices(float centre, float bottom) {
        noticeFor = Math.max(0, noticeFor - seconds);
        float shown = Math.min(1, Math.min(noticeFor, NOTICE_SECONDS - noticeFor + 0.05f) * 6);
        if (noticeFor == 0 || shown <= 0) return;
        float w = Type.BODY.width(notice) + u(28), h = u(30), x = Math.round(centre - w / 2), y = Math.round(bottom - h);
        canvas.above();
        canvas.shadow(x, y + u(3), w, h, u(8), u(10), Palette.fade(Palette.SHADOW, shown));
        canvas.box(x, y, w, h, u(8), Palette.fade(Palette.HOVER, shown));
        canvas.textCentred(Type.BODY, centre, y + h / 2, Palette.fade(Palette.TEXT, shown), notice);
    }

    private void drawTip() {
        tipFor = tip != null && tip.equals(lastTip) ? tipFor + seconds : 0;
        lastTip = tip;
        if (tip == null || tipFor < TIP_AFTER) return;
        List<String> lines = Type.SMALL.wrap(tip, u(240));
        float width = 0;
        for (String line : lines) width = Math.max(width, Type.SMALL.width(line));
        float w = width + u(16), h = lines.size() * Type.SMALL.line() + u(10);
        float screenW = canvas.graphics().guiWidth() * canvas.guiScale(), screenH = canvas.graphics().guiHeight() * canvas.guiScale();
        float x = Math.round(Math.max(u(4), Math.min(mouseX + u(10), screenW - w - u(4))));
        float y = Math.round(mouseY + u(18) + h > screenH ? mouseY - h - u(6) : mouseY + u(18));
        canvas.above();
        canvas.shadow(x, y + u(2), w, h, u(5), u(8), Palette.SHADOW);
        canvas.box(x, y, w, h, u(5), Palette.HOVER);
        for (int i = 0; i < lines.size(); i++) {
            canvas.text(Type.SMALL, x + u(8), y + u(5) + Type.SMALL.line() * (i + 0.5f), Palette.TEXT, lines.get(i));
        }
    }

    // ==================== Popovers ====================

    /** Opens {@code popover} with its top left corner at a point, moved to fit the screen. */
    public void open(Popover popover, float x, float y) {
        closePopover();
        focus(null);
        this.popover = popover;
        popover.x = x;
        popover.y = y;
        popoverIsNew = true;
        animations.put("popover", 0f);
        popover.opened(this);
        // The click that opened it is no click beside its field.
        fieldClicked = true;
    }

    public void closePopover() {
        if (popover == null) return;
        popover = null;
        focus(null);
    }

    // ==================== Buttons ====================

    /** A button with a label. */
    public boolean button(String id, float x, float y, float w, float h, String label, Look look) {
        return button(id, x, y, w, h, null, label, look);
    }

    /** A button with an icon, a label or both. */
    public boolean button(String id, float x, float y, float w, float h, @Nullable Icon icon, String label, Look look) {
        boolean over = hovers(x, y, w, h);
        float lit = animate(id, over ? 1 : 0, 18);
        int back = switch (look) {
            case PRIMARY -> Palette.mix(Palette.ACCENT, Palette.ACCENT_HOVER, lit);
            case PLAIN -> Palette.mix(Palette.RAISED, Palette.HOVER, lit);
            case QUIET -> Palette.fade(Palette.HOVER, lit);
            case DANGER -> Palette.mix(Palette.mix(Palette.RAISED, Palette.DANGER, 0.25f), Palette.DANGER, lit);
        };
        int ink = switch (look) {
            case PRIMARY -> Palette.ON_ACCENT;
            case PLAIN -> Palette.TEXT;
            case QUIET -> Palette.mix(Palette.DIM, Palette.TEXT, lit);
            case DANGER -> Palette.mix(Palette.mix(Palette.DANGER, Palette.TEXT, 0.4f), 0xFFFFFFFF, lit);
        };
        canvas.box(x, y, w, h, u(6), back);
        Type type = look == Look.PRIMARY ? Type.STRONG : Type.BODY;
        float iconSize = icon == null ? 0 : u(13);
        float gap = icon == null || label.isEmpty() ? 0 : u(6);
        String shown = type.fit(label, w - iconSize - gap - u(12));
        float left = x + (w - iconSize - gap - (label.isEmpty() ? 0 : type.width(shown))) / 2;
        if (icon != null) icon.draw(canvas, left + iconSize / 2, y + h / 2, iconSize, ink);
        if (!label.isEmpty()) canvas.text(type, left + iconSize + gap, y + h / 2, ink, shown);
        if (over) cursor(CursorTypes.POINTING_HAND);
        if (!clicked(x, y, w, h)) return false;
        click();
        return true;
    }

    /** How wide a button must be for its label. */
    public float buttonWidth(@Nullable Icon icon, String label) {
        return Type.STRONG.width(label) + (icon == null ? 0 : u(19)) + u(24);
    }

    /** A bare icon to click, its {@code tip} said when the mouse rests on it. */
    public boolean icon(String id, float centreX, float centreY, Icon icon, int color, String tip) {
        float size = u(22), x = centreX - size / 2, y = centreY - size / 2;
        boolean over = hovers(x, y, size, size);
        float lit = animate(id, over ? 1 : 0, 18);
        canvas.box(x, y, size, size, u(5), Palette.fade(Palette.HOVER, lit));
        icon.draw(canvas, centreX, centreY, u(13), Palette.mix(color, color == Palette.DANGER ? color : Palette.TEXT, lit));
        if (over) {
            cursor(CursorTypes.POINTING_HAND);
            if (!tip.isEmpty()) tip(tip);
        }
        if (!clicked(x, y, size, size)) return false;
        click();
        return true;
    }

    /** The back of a list's row: lit when pointed at, and brighter when it is the one picked. See {@link #clicked}. */
    public void row(String id, float x, float y, float w, float h, boolean picked) {
        boolean over = hovers(x, y, w, h);
        float lit = animate(id, picked ? 1 : over ? 0.55f : 0, 20);
        canvas.box(x, y, w, h, u(6), Palette.fade(picked ? Palette.PICKED : Palette.RAISED, lit));
        if (over) cursor(CursorTypes.POINTING_HAND);
    }

    /** An on/off switch, {@link #switchWidth} wide, its middle at {@code middle}. Returns whether it was clicked. */
    public boolean toggle(String id, float x, float middle, boolean on) {
        float w = switchWidth(), h = u(18), y = Math.round(middle - h / 2);
        boolean over = hovers(x, y, w, h);
        float slid = animate(id, on ? 1 : 0, 20);
        float lit = animate(id + ".over", over ? 1 : 0, 18);
        canvas.box(x, y, w, h, h / 2, Palette.mix(Palette.mix(Palette.RAISED, Palette.HOVER, lit), Palette.mix(Palette.ACCENT, Palette.ACCENT_HOVER, lit), slid));
        float radius = h / 2 - u(3);
        canvas.circle(x + h / 2 + (w - h) * slid, y + h / 2, radius, Palette.mix(Palette.DIM, Palette.ON_ACCENT, slid));
        if (over) cursor(CursorTypes.POINTING_HAND);
        if (!clicked(x, y, w, h)) return false;
        click();
        return true;
    }

    public float switchWidth() {
        return u(32);
    }

    /** A slider; {@code changed} is told where it was dragged to, 0 to 1. */
    public void slider(String id, float x, float middle, float w, double fraction, Consumer<Double> changed) {
        float h = u(18), y = middle - h / 2, radius = u(6);
        boolean over = hovers(x, y, w, h);
        double at = fraction;
        if (drags(id, x, y, w, h)) {
            at = Math.clamp((mouseX - x - radius) / (w - radius * 2), 0, 1);
            if (at != fraction) changed.accept(at);
        }
        boolean holding = isHeld(id);
        float lit = animate(id, over || holding ? 1 : 0, 18);
        float track = u(4), knob = x + radius + (w - radius * 2) * (float) at;
        canvas.box(x, middle - track / 2, w, track, track / 2, Palette.SUNK);
        canvas.box(x, middle - track / 2, knob - x, track, track / 2, Palette.ACCENT);
        canvas.circle(knob, middle, radius * (0.85f + 0.15f * lit), Palette.mix(Palette.TEXT, 0xFFFFFFFF, lit));
        if (over || holding) cursor(CursorTypes.POINTING_HAND);
    }

    // ==================== Lists ====================

    /**
     * Starts a list that scrolls when it is longer than its place: everything until {@link #endScroll} is cut to it. Draw
     * the list as far up as the number returned.
     */
    public float beginScroll(String id, float x, float y, float w, float h) {
        Scroll scroll = scrolls.computeIfAbsent(id, key -> new Scroll());
        if (hovers(x, y, w, h) && wheel != 0) {
            scroll.wanted -= wheel * u(54);
            wheel = 0;
        }
        scroll.wanted = Math.clamp(scroll.wanted, 0, scroll.longest);
        scroll.at += (scroll.wanted - scroll.at) * (1 - (float) Math.exp(-24 * seconds));
        if (Math.abs(scroll.wanted - scroll.at) < 0.5f) scroll.at = scroll.wanted;
        canvas.pushClip(x, y, x + w, y + h);
        return Math.round(scroll.at);
    }

    /** Ends the list of {@link #beginScroll}, {@code length} pixels long in all. */
    public void endScroll(String id, float x, float y, float w, float h, float length) {
        canvas.popClip();
        Scroll scroll = scrolls.get(id);
        scroll.longest = Math.max(0, length - h);
        if (scroll.longest == 0) return;
        float width = u(4), handle = Math.max(u(24), h * h / length), left = x + w - width - u(1);
        float room = h - handle, top = y + room * Math.min(1, scroll.at / scroll.longest);
        String bar = id + ".bar";
        if (drags(bar, left - u(3), y, width + u(6), h)) {
            if (scroll.heldAt < 0) scroll.heldAt = mouseY >= top && mouseY < top + handle ? mouseY - top : handle / 2;
            scroll.wanted = Math.clamp((mouseY - scroll.heldAt - y) / Math.max(1, room), 0, 1) * scroll.longest;
            scroll.at = scroll.wanted;
        } else {
            scroll.heldAt = -1;
        }
        float lit = animate(bar, isHeld(bar) || hovers(left - u(3), y, width + u(6), h) ? 1 : 0, 16);
        canvas.box(left, top, width, handle, width / 2, Palette.mix(Palette.RAISED, Palette.FAINT, lit));
    }

    /** Scrolls a list back to its top, or to show what is {@code from} to {@code to} pixels down it. */
    public void scrollTo(String id, float from, float to, float height) {
        Scroll scroll = scrolls.computeIfAbsent(id, key -> new Scroll());
        if (from < scroll.wanted) scroll.wanted = from;
        else if (to > scroll.wanted + height) scroll.wanted = to - height;
    }

    public void scrollToTop(String id) {
        Scroll scroll = scrolls.computeIfAbsent(id, key -> new Scroll());
        scroll.wanted = 0;
        scroll.at = 0;
    }

    // ==================== Typing ====================

    /** Gives {@code field} what is typed from now on; null for nobody. */
    public void focus(@Nullable Field field) {
        if (focused == field) return;
        if (focused != null) focused.setFocused(false);
        focused = field;
        if (field != null) field.setFocused(true);
    }

    /** A text field in a sunken box, with {@code hint} in it while it is empty. */
    public void field(String id, float x, float y, float w, float h, Field field, @Nullable Icon icon, String hint) {
        boolean over = hovers(x, y, w, h);
        float lit = animate(id, field.isFocused() ? 1 : over ? 0.4f : 0, 18);
        canvas.box(x, y, w, h, u(6), Palette.SUNK);
        canvas.outline(x, y, w, h, u(6), hair(), Palette.mix(Palette.LINE, Palette.ACCENT, lit));
        float left = x + u(9);
        if (icon != null) {
            icon.draw(canvas, left + u(6), y + h / 2, u(13), Palette.FAINT);
            left += u(19);
        }
        float right = x + w - u(9);
        if (!field.text().isEmpty() && icon != null) {
            right -= u(16);
            if (icon(id + ".clear", x + w - u(14), y + h / 2, Icon.CROSS, Palette.FAINT, "")) {
                field.set("");
                fieldClicked = true;
                focus(field);
                return;
            }
        }
        type(id, x, y, w, h, left, right, field, hint);
    }

    /** The text, caret and selection of a field, and the mouse in it. */
    private void type(String id, float x, float y, float w, float h, float left, float right, Field field, String hint) {
        Type type = Type.BODY;
        String text = field.text();
        float middle = y + h / 2;
        if (hovers(x, y, w, h)) cursor(CursorTypes.IBEAM);
        boolean started = clicked(x, y, w, h);
        if (drags(id, x, y, w, h) && !started) {
            int at = characterAt(type, text, mouseX - left + field.scroll);
            if (at != field.caret()) field.moveCaret(at, true);
        }
        if (started) {
            fieldClicked = true;
            taken = true;
            focus(field);
            int at = characterAt(type, text, mouseX - left + field.scroll);
            if (doubleClick) {
                field.selectWord(at);
                // The word stays selected: this press doesn't go on to drag the caret.
                held = null;
            } else {
                field.moveCaret(at, Minecraft.getInstance().hasShiftDown());
            }
        }
        canvas.pushClip(left - u(1), y, right + u(1), y + h);
        if (text.isEmpty() && !hint.isEmpty()) canvas.text(type, left, middle, Palette.FAINT, type.fit(hint, right - left));
        float caret = type.width(text.substring(0, field.caret()));
        float width = right - left;
        field.scroll = Math.clamp(field.scroll, Math.max(0, caret - width), caret);
        field.scroll = Math.min(field.scroll, Math.max(0, type.width(text) - width));
        float start = left - field.scroll;
        if (field.isFocused() && field.anchor() != field.caret()) {
            float anchor = type.width(text.substring(0, Math.min(field.anchor(), text.length())));
            canvas.box(start + Math.min(anchor, caret), middle - u(8), Math.abs(caret - anchor), u(16), u(2), Palette.fade(Palette.ACCENT, 0.35f));
        }
        canvas.text(type, start, middle, Palette.TEXT, text);
        if (field.isFocused() && (System.nanoTime() - field.moved) / 500_000_000L % 2 == 0) {
            canvas.box(start + caret, middle - u(7), Math.max(1, u(1)), u(14), 0, Palette.TEXT);
        }
        canvas.popClip();
    }

    private static int characterAt(Type type, String text, float x) {
        int at = 0;
        while (at < text.length() && type.width(text.substring(0, at)) + type.width(text.substring(at, at + 1)) / 2 < x) at++;
        return at;
    }

    /**
     * A value shown as text that turns into a field when it is clicked. {@code typed} gets what was typed when Enter is
     * pressed or something else is clicked; Escape leaves the value as it was. The value is centred, in a sunken box.
     */
    public void value(String id, float x, float y, float w, float h, String shown, Predicate<String> typed) {
        boolean over = hovers(x, y, w, h);
        if (!id.equals(editing)) {
            canvas.box(x, y, w, h, u(5), Palette.SUNK);
            canvas.outline(x, y, w, h, u(5), hair(), Palette.mix(Palette.LINE, Palette.FAINT, animate(id, over ? 1 : 0, 18)));
            canvas.textCentred(Type.BODY, x + w / 2, y + h / 2, Palette.TEXT, Type.BODY.fit(shown, w - u(6)));
            if (over) cursor(CursorTypes.IBEAM);
            if (clicked(x, y, w, h)) {
                taken = true;
                edit(id, shown);
            }
            return;
        }
        editInPlace(id, x, y, w, h, typed);
    }

    /** Turns the value or name {@code id} into a field with {@code text} in it, all of it selected. */
    public void edit(String id, String text) {
        // Something else was being typed: this click ends it, as any other would.
        if (editing != null) editTyped.test(editor.text());
        focus(null);
        editing = id;
        editor.set(text);
        focus(editor);
        editor.selectAll();
        // The click that started it must not put the caret somewhere and undo the selection.
        pressed[0] = false;
    }

    public boolean edits(String id) {
        return id.equals(editing);
    }

    /** The field {@link #edit} turned {@code id} into. */
    public void editInPlace(String id, float x, float y, float w, float h, Predicate<String> typed) {
        editTyped = typed;
        if (editor.takeEnter() || !editor.isFocused()) {
            typed.test(editor.text());
            editing = null;
            focus(null);
            return;
        }
        canvas.box(x, y, w, h, u(5), Palette.SUNK);
        canvas.outline(x, y, w, h, u(5), hair(), Palette.ACCENT);
        type(id, x, y, w, h, x + u(7), x + w - u(7), editor, "");
    }

    // ==================== Keys ====================

    /** The button a key is set to; clicking it sets another. */
    public void key(KeyMapping key, float x, float y, float w, float h) {
        String id = key.getName();
        boolean waiting = key == listening, over = hovers(x, y, w, h);
        float lit = animate(id, over ? 1 : 0, 18);
        canvas.box(x, y, w, h, u(5), waiting ? Palette.fade(Palette.ACCENT, 0.18f) : Palette.SUNK);
        canvas.outline(x, y, w, h, u(5), hair(), waiting ? Palette.ACCENT : Palette.mix(Palette.LINE, Palette.FAINT, lit));
        String label = waiting ? "Press a key" : key.isUnbound() ? "Set key" : key.getTranslatedKeyMessage().getString();
        List<String> shared = waiting || key.isUnbound() ? List.of() : sharedWith(key);
        int ink = waiting ? Palette.ACCENT : key.isUnbound() ? Palette.FAINT : shared.isEmpty() ? Palette.TEXT : Palette.DANGER;
        canvas.textCentred(Type.SMALL, x + w / 2, y + h / 2, ink, Type.SMALL.fit(label, w - u(8)));
        if (over) {
            cursor(CursorTypes.POINTING_HAND);
            tip(waiting ? "Escape: no key" : shared.isEmpty() ? "Click, then press the key you want" : "Also set for " + String.join(", ", shared));
        }
        if (clicked(x, y, w, h)) {
            click();
            listening = key;
        }
    }

    /** The other keys set to the same button. */
    private static List<String> sharedWith(KeyMapping key) {
        List<String> names = new ArrayList<>();
        for (KeyMapping other : Minecraft.getInstance().options.keyMappings) {
            if (other != key && other.same(key)) names.add(Component.translatable(other.getName()).getString());
        }
        return names;
    }
}
