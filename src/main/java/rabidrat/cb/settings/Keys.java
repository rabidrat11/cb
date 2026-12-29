package rabidrat.cb.settings;

import com.mojang.blaze3d.platform.InputConstants;
import net.fabricmc.fabric.api.client.keymapping.v1.KeyMappingHelper;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import org.lwjgl.sdl.SDLMouse;
import rabidrat.cb.Cb;

import java.nio.FloatBuffer;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * cb's keys. They are the game's own key bindings, so they are in Options, Controls too (under "cb") and are saved with
 * the player's other keys. None is set until the player picks one.
 */
public final class Keys {
    private Keys() {}

    private static final KeyMapping.Category CATEGORY = KeyMapping.Category.register(Cb.id("main"));

    public static final KeyMapping MENU = key("menu", 0);
    public static final KeyMapping EDIT_MODE = key("edit_mode", 1);
    public static final KeyMapping PLACE_MODE = key("place_mode", 2);
    public static final KeyMapping WORLD_EDIT = key("world_edit", 3);
    public static final KeyMapping BLOCK_SELECTOR = key("block_selector", 4);
    public static final KeyMapping BLOCK_WHEEL = key("block_wheel", 5);
    public static final KeyMapping RULER = key("ruler", 6);
    public static final KeyMapping FREECAM = key("freecam", 7);

    /** Every one, in the order the menu lists them. */
    public static final List<KeyMapping> ALL = List.of(MENU, EDIT_MODE, PLACE_MODE, WORLD_EDIT, BLOCK_SELECTOR, BLOCK_WHEEL, RULER, FREECAM);

    /** Those that were down when {@link #pressed} last looked. */
    private static final Set<KeyMapping> held = new HashSet<>();

    private static KeyMapping key(String name, int order) {
        return new KeyMapping("key.cb." + name, InputConstants.Type.KEYBOARD, InputConstants.UNKNOWN.getValue(), CATEGORY, order);
    }

    public static void register() {
        ALL.forEach(KeyMappingHelper::registerKeyMapping);
    }

    /**
     * Whether {@code key} was pressed since the last time this was asked. The game counts a held key again and again, as
     * typing does; only the first counts here, or holding a key would keep switching a tool on and off.
     */
    public static boolean pressed(KeyMapping key) {
        boolean clicked = false;
        while (key.consumeClick()) clicked = true;
        boolean before = held.contains(key);
        if (isHeld(key)) held.add(key);
        else held.remove(key);
        return clicked && !before;
    }

    /** Whether mouse button {@code button} is set for one of cb's keys. */
    public static boolean usesMouse(int button) {
        for (KeyMapping key : ALL) {
            if (key.matches(InputConstants.Type.MOUSE.getOrCreate(button))) return true;
        }
        return false;
    }

    /** Whether {@code key}'s button is physically down now, while a screen is open too. */
    public static boolean isHeld(KeyMapping key) {
        if (key.isUnbound()) return false;
        InputConstants.Key bound = KeyMappingHelper.getBoundKeyOf(key);
        if (bound.getType() == InputConstants.Type.MOUSE) {
            int buttons = SDLMouse.SDL_GetMouseState((FloatBuffer) null, (FloatBuffer) null);
            return (buttons & 1 << bound.getValue() - 1) != 0;
        }
        return InputConstants.isKeyDown(bound.getValue());
    }

    /** Sets {@code key} to {@code to} ({@link InputConstants#UNKNOWN} for none), as the Controls screen does. */
    public static void bind(KeyMapping key, InputConstants.Key to) {
        key.setKey(to);
        KeyMapping.resetMapping();
        Minecraft.getInstance().options.save();
    }
}
