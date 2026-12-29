package rabidrat.cb;

import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.command.v2.ClientCommandRegistrationCallback;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import rabidrat.cb.blocks.CosmeticBlocks;
import rabidrat.cb.blocks.CosmeticBlocksSettings;
import rabidrat.cb.blocks.CosmeticCommands;
import rabidrat.cb.dungeon.Dungeon;
import rabidrat.cb.mobs.CosmeticMobs;
import rabidrat.cb.mobs.CosmeticMobsSettings;
import rabidrat.cb.remap.BlockRemapsSettings;
import rabidrat.cb.remap.GlobalRemap;
import rabidrat.cb.settings.Config;
import rabidrat.cb.settings.Keys;
import rabidrat.cb.ui.CbScreen;

import java.util.List;

/** Starts cb: its settings, keys, the three features, the menu and the command. */
public final class CbClient implements ClientModInitializer {
    @Override
    public void onInitializeClient() {
        Config.load(List.of(CosmeticBlocksSettings.INSTANCE, BlockRemapsSettings.INSTANCE, CosmeticMobsSettings.INSTANCE));
        Keys.register();
        Dungeon.register();
        GlobalRemap.register();
        CosmeticBlocks.register();
        CosmeticMobs.register();
        ClientCommandRegistrationCallback.EVENT.register((dispatcher, access) -> dispatcher.register(CosmeticCommands.command()));
        ClientTickEvents.END_CLIENT_TICK.register(client -> {
            if (Keys.pressed(Keys.MENU) && client.gui.screen() == null) client.setScreenAndShow(new CbScreen());
        });
    }
}
