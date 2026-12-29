package rabidrat.cb.util;

import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;

/** What cb says in chat, seen only by the player. */
public final class ChatUtil {
    private ChatUtil() {}

    /** Shows {@code text} in chat. Any thread. */
    public static void send(String text) {
        MutableComponent message = Component.literal("cb ").withStyle(ChatFormatting.GOLD)
            .append(Component.literal(text).withStyle(ChatFormatting.GRAY));
        Minecraft client = Minecraft.getInstance();
        client.execute(() -> client.gui.hud.getChat().addClientSystemMessage(message));
    }
}
