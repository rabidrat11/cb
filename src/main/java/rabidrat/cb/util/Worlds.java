package rabidrat.cb.util;

import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientLevelEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;

/** The client joining, leaving or changing worlds. */
public final class Worlds {
    private Worlds() {}

    /** Runs {@code action} on the main thread whenever the world is another one, or there is none any more. */
    public static void onChange(Runnable action) {
        ClientLevelEvents.AFTER_CLIENT_LEVEL_CHANGE.register((client, level) -> action.run());
        ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> client.execute(action));
    }
}
