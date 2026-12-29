package rabidrat.cb.ui;

/** Something that takes two clicks, so it isn't done by accident: the second within three seconds of the first. */
final class Confirm {
    private static final long NANOS = 3_000_000_000L;

    private String asked = "";
    private long until;

    /** Whether {@code id} was clicked once and waits for the second click. */
    boolean asks(String id) {
        return id.equals(asked) && System.nanoTime() < until;
    }

    /** A click on {@code id}; true when it is the second one. */
    boolean click(String id) {
        if (asks(id)) {
            asked = "";
            return true;
        }
        asked = id;
        until = System.nanoTime() + NANOS;
        return false;
    }
}
