package rabidrat.cb.dungeon;

import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientChunkEvents;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.client.multiplayer.PlayerInfo;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.ClientboundPlayerInfoUpdatePacket;
import org.jspecify.annotations.Nullable;
import rabidrat.cb.util.Worlds;

/**
 * Whether the player is in a Hypixel SkyBlock dungeon, and in which room. The tab list names the place
 * ({@code Dungeon: Catacombs}). After a change of world it may still be the last server's, so it counts once an update
 * of it has come ({@link #onTabList}), or after a few seconds without one. Main thread only.
 */
public final class Dungeon {
    private Dungeon() {}

    private static final int TRUST_TAB_AFTER_TICKS = 60;
    private static final int CHECK_EVERY_TICKS = 20;

    private static boolean inDungeon;
    private static boolean placeKnown;
    private static int ticksInWorld;
    private static boolean newChunks;

    public static void register() {
        Worlds.onChange(() -> {
            inDungeon = false;
            placeKnown = false;
            ticksInWorld = 0;
            RoomFinder.reset();
        });
        ClientChunkEvents.CHUNK_LOAD.register((level, chunk) -> newChunks = true);
        ClientTickEvents.END_LEVEL_TICK.register(level -> {
            if (!placeKnown && ++ticksInWorld >= TRUST_TAB_AFTER_TICKS && ticksInWorld % CHECK_EVERY_TICKS == 0) readTabList();
            if (!inDungeon || !newChunks) return;
            newChunks = false;
            RoomFinder.scan(level);
        });
    }

    public static boolean inDungeon() {
        return inDungeon;
    }

    /** The room the player stands in, once it is recognised and placed; null otherwise. */
    public static @Nullable Room currentRoom() {
        Minecraft client = Minecraft.getInstance();
        return !inDungeon || client.player == null ? null : RoomFinder.at(client.player.blockPosition());
    }

    /** The server changed names in the tab list. */
    public static void onTabList(ClientboundPlayerInfoUpdatePacket packet) {
        if (!packet.actions().contains(ClientboundPlayerInfoUpdatePacket.Action.UPDATE_DISPLAY_NAME)) return;
        for (ClientboundPlayerInfoUpdatePacket.Entry entry : packet.entries()) {
            if (readLine(entry.displayName())) {
                placeKnown = true;
                return;
            }
        }
    }

    private static void readTabList() {
        ClientPacketListener connection = Minecraft.getInstance().getConnection();
        if (connection == null) return;
        for (PlayerInfo player : connection.getListedOnlinePlayers()) {
            if (readLine(player.getTabListDisplayName())) return;
        }
    }

    /** Takes the place from a line of the tab list; false when the line doesn't name one. */
    private static boolean readLine(@Nullable Component line) {
        if (line == null) return false;
        String text = ChatFormatting.stripFormatting(line.getString()).strip();
        boolean dungeon = text.startsWith("Dungeon: ");
        if (!dungeon && !text.startsWith("Area: ")) return false;
        boolean now = text.substring(text.indexOf(' ') + 1).strip().equals("Catacombs");
        // The rooms may all have loaded before the tab list said where this is.
        if (now && !inDungeon) newChunks = true;
        inDungeon = now;
        return true;
    }
}
