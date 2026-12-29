package rabidrat.cb.ui;

import com.terraformersmc.modmenu.api.ConfigScreenFactory;
import com.terraformersmc.modmenu.api.ModMenuApi;

/** Has Mod Menu's button for cb open cb's menu. Only loaded when Mod Menu is there. */
public final class ModMenu implements ModMenuApi {
    @Override
    public ConfigScreenFactory<?> getModConfigScreenFactory() {
        return CbScreen::new;
    }
}
