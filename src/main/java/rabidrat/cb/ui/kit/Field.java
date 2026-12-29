package rabidrat.cb.ui.kit;

import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.input.CharacterEvent;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.network.chat.Component;

/**
 * A line of text being typed. The game's own text box does the editing, so the keys, the selection and the clipboard
 * work as they do everywhere else; {@link Ui#field} draws it.
 */
public final class Field {
    /** The text box, never drawn: so wide that it never scrolls by itself, and telling where its selection starts. */
    private static final class Box extends EditBox {
        private int anchor;

        private Box(int longest) {
            super(Type.font(), 0, 0, 1 << 20, 20, Component.empty());
            setMaxLength(longest);
        }

        @Override
        public void setHighlightPos(int position) {
            super.setHighlightPos(position);
            anchor = Math.clamp(position, 0, getValue().length());
        }
    }

    private final Box box;
    /** How far the text is moved left, in pixels, to keep the caret in view. */
    float scroll;
    /** Whether Enter was pressed since the last frame. */
    private boolean entered;
    /** When the caret last moved: it is solid for a moment after. */
    long moved;

    public Field(int longest) {
        box = new Box(longest);
    }

    public String text() {
        return box.getValue();
    }

    public void set(String text) {
        box.setValue(text);
        scroll = 0;
    }

    public void selectAll() {
        box.moveCursorToEnd(false);
        box.setHighlightPos(0);
    }

    public boolean isFocused() {
        return box.isFocused();
    }

    /** Whether Enter was pressed in it this frame. */
    public boolean takeEnter() {
        boolean was = entered;
        entered = false;
        return was;
    }

    void setFocused(boolean focused) {
        if (box.isFocused() == focused) return;
        box.setFocused(focused);
        entered = false;
        moved = System.nanoTime();
        if (!focused) box.setHighlightPos(box.getCursorPosition());
    }

    boolean keyPressed(KeyEvent event) {
        moved = System.nanoTime();
        if (event.isConfirmation()) {
            entered = true;
            return true;
        }
        return box.keyPressed(event);
    }

    boolean charTyped(CharacterEvent event) {
        moved = System.nanoTime();
        return box.charTyped(event);
    }

    int caret() {
        return box.getCursorPosition();
    }

    int anchor() {
        return box.anchor;
    }

    void moveCaret(int position, boolean select) {
        moved = System.nanoTime();
        box.moveCursorTo(position, select);
    }

    /** Selects the word around {@code position}. */
    void selectWord(int position) {
        String text = text();
        int start = Math.min(position, text.length()), end = start;
        while (start > 0 && isWord(text.charAt(start - 1))) start--;
        while (end < text.length() && isWord(text.charAt(end))) end++;
        box.moveCursorTo(end, false);
        box.setHighlightPos(start);
        moved = System.nanoTime();
    }

    private static boolean isWord(char c) {
        return Character.isLetterOrDigit(c) || c == '_';
    }
}
