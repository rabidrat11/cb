package rabidrat.cb.ui.kit;

/**
 * A panel over the window: a list to pick from, a colour picker. While one is open the window under it takes no clicks;
 * a click beside it, or Escape, closes it.
 */
public abstract class Popover {
    /** Where it was drawn this frame, in screen pixels. */
    float x;
    float y;
    float w;
    float h;

    /** Its size, in layout units. */
    protected abstract float width();

    protected abstract float height();

    /** Draws what is in it. Its panel is there already; {@code x}, {@code y}, {@code w} and {@code h} are the panel, in pixels. */
    protected abstract void draw(Ui ui, float x, float y, float w, float h);

    /** It was just opened: the moment to give a field the typing. */
    protected void opened(Ui ui) {}
}
