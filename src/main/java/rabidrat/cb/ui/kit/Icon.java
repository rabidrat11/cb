package rabidrat.cb.ui.kit;

/** The menu's small line icons, each drawn in a square of 16 by 16. */
public enum Icon {
    PLUS(3, 8, 13, 8, 8, 3, 8, 13),
    MINUS(3, 8, 13, 8),
    CROSS(4, 4, 12, 12, 12, 4, 4, 12),
    DOWN(4, 6, 8, 10, 8, 10, 12, 6),
    RIGHT(6, 4, 10, 8, 10, 8, 6, 12),
    ARROW(2.5f, 8, 13.5f, 8, 9.5f, 4, 13.5f, 8, 13.5f, 8, 9.5f, 12),
    PENCIL(3, 13, 3.8f, 10, 3.8f, 10, 11, 2.8f, 11, 2.8f, 13.2f, 5, 13.2f, 5, 6, 12.2f, 6, 12.2f, 3, 13),
    TRASH(2.5f, 4.5f, 13.5f, 4.5f, 6, 4.5f, 6, 2.5f, 6, 2.5f, 10, 2.5f, 10, 2.5f, 10, 4.5f, 4, 4.5f, 4.7f, 13.5f, 4.7f, 13.5f, 11.3f, 13.5f, 11.3f, 13.5f, 12,
        4.5f),
    COPY(6, 6, 13.5f, 6, 13.5f, 6, 13.5f, 13.5f, 13.5f, 13.5f, 6, 13.5f, 6, 13.5f, 6, 6, 10, 2.5f, 2.5f, 2.5f, 2.5f, 2.5f, 2.5f, 10),
    FOLDER(2, 4, 6, 4, 6, 4, 7.5f, 5.8f, 7.5f, 5.8f, 14, 5.8f, 14, 5.8f, 14, 12.8f, 14, 12.8f, 2, 12.8f, 2, 12.8f, 2, 4),
    TARGET(8, 1.5f, 8, 5, 8, 11, 8, 14.5f, 1.5f, 8, 5, 8, 11, 8, 14.5f, 8),
    SEARCH(10.4f, 10.4f, 13.8f, 13.8f);

    /** Lines, four numbers each: from x, from y, to x, to y. */
    private final float[] lines;

    Icon(float... lines) {
        this.lines = lines;
    }

    /** Draws it {@code size} pixels big, centred on a point. */
    public void draw(Canvas canvas, float centreX, float centreY, float size, int color) {
        float unit = size / 16f;
        float left = centreX - size / 2, top = centreY - size / 2;
        float thickness = Math.max(1.2f, 1.45f * unit);
        for (int i = 0; i < lines.length; i += 4) {
            canvas.line(left + lines[i] * unit, top + lines[i + 1] * unit, left + lines[i + 2] * unit, top + lines[i + 3] * unit, thickness, color);
        }
        if (this == SEARCH) {
            float radius = 4.7f * unit;
            canvas.outline(left + 6.8f * unit - radius, top + 6.8f * unit - radius, radius * 2, radius * 2, radius, thickness, color);
        }
    }
}
