package rabidrat.cb.blocks;

import rabidrat.cb.settings.ColorSetting;
import rabidrat.cb.settings.Feature;
import rabidrat.cb.settings.NumberSetting;
import rabidrat.cb.settings.TextSetting;
import rabidrat.cb.settings.Toggle;

import java.util.Locale;

/** The settings of {@link CosmeticBlocks}. Turning Edit Mode on turns the feature on. */
public final class CosmeticBlocksSettings extends Feature {
    public static final CosmeticBlocksSettings INSTANCE = new CosmeticBlocksSettings();

    /** A cosmetic stair, slab, fence, wall or end portal (frame) placed over one keeps the real block's shape. */
    public final Toggle keepBlockSize = add(new Toggle("keep_block_size", "Keep block size",
        "A block placed over a stair, slab, fence or wall takes its shape", false));
    public final Toggle onlyInDungeons = add(new Toggle("only_in_dungeons", "Only in dungeons",
        "Draw cosmetic blocks only in Hypixel SkyBlock dungeons", false));
    /** Inside a scanned dungeon room, blocks are saved relative to the room, so they come back in every run. */
    public final Toggle roomScanning = add(new Toggle("room_scanning", "Save by dungeon room",
        "Blocks placed in a dungeon room come back in that room every run", true));

    /** A right click puts a block in the air against the face you look at, instead of replacing the block. */
    public final Toggle placeMode = add(new Toggle("place_mode", "Place mode",
        "Put new blocks against the face you look at instead of replacing", false));
    public final Toggle fillOnClick = add(new Toggle("we_fill_on_click", "Fill on second corner",
        "Picking the second World Edit corner fills the area with the brush", false));
    public final NumberSetting fillModeLimit = add(new NumberSetting("fill_mode_limit", "Fill mode limit",
        "The most blocks one fill mode click changes", 256, 1, 8192, 1, true, v -> Integer.toString((int) v)));
    public final NumberSetting freecamSpeed = add(new NumberSetting("freecam_speed", "Freecam speed",
        "Also changed with the scroll wheel while flying", 1, 0.1, 10, 0.1, true, v -> String.format(Locale.ROOT, "%.1f", v)));

    public final Toggle lavaAsWater = add(new Toggle("lava_as_water", "Lava as water", "Draw all lava as water", false));
    public final Toggle customWaterColor = add(new Toggle("custom_water_color", "Custom water color", "One color for all water", false));
    public final ColorSetting waterColor = add(new ColorSetting("water_color", "Water color", "", 0x3F76E4));

    /** Wireframes over the cosmetic blocks inside the world-edit selection. */
    public final Toggle showReplacedBlocks = add(new Toggle("show_replaced_blocks", "Outline cosmetic blocks",
        "Outline them inside the World Edit selection", false));
    public final ColorSetting overlayColor = add(new ColorSetting("overlay_color", "Outline color", "", 0x64C8FF));
    public final NumberSetting overlayRange = add(new NumberSetting("overlay_range", "Outline range",
        "How many blocks away outlines are drawn", 32, 8, 64, 1, false, v -> Integer.toString((int) v)));

    /** The saved layout in use, by name; changed through {@link ConfigSwitcher}. */
    final TextSetting activeConfig = add(new TextSetting("active_config", "default"));

    private CosmeticBlocksSettings() {
        super("cosmetic_blocks", "Blocks");
    }

    @Override
    protected void onToggle(boolean on) {
        if (!on) CosmeticBlocks.onDisable();
    }
}
