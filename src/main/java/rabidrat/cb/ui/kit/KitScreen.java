package rabidrat.cb.ui.kit;

import com.mojang.blaze3d.platform.Window;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.CharacterEvent;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;
import org.jspecify.annotations.Nullable;

/** A screen drawn with {@link Ui}. The game goes on behind it, so what is changed in it is seen at once. */
public abstract class KitScreen extends Screen {
    /** The screen the layout is made for: a layout unit is a pixel on one this big, and grows with the window. */
    private static final float BASE_WIDTH = 1100f;
    private static final float BASE_HEIGHT = 720f;
    private static final float LARGEST_UNIT = 4f;

    protected final Ui ui = new Ui();
    private final @Nullable Screen parent;

    /** @param parent what closing it goes back to, or null for the game */
    protected KitScreen(String title, @Nullable Screen parent) {
        super(Component.literal(title));
        this.parent = parent;
    }

    /** Draws the screen, {@code width} by {@code height} pixels. */
    protected abstract void draw(Canvas canvas, float width, float height);

    @Override
    public void extractRenderState(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float partialTick) {
        Window window = minecraft.getWindow();
        float pixelsWide = window.getWidth(), pixelsHigh = window.getHeight();
        float unit = Math.clamp(Math.min(pixelsWide / BASE_WIDTH, pixelsHigh / BASE_HEIGHT), 1f, LARGEST_UNIT);
        ui.begin(graphics, unit, minecraft.mouseHandler.getScaledXPos(window), minecraft.mouseHandler.getScaledYPos(window));
        draw(ui.canvas(), pixelsWide, pixelsHigh);
        ui.end();
    }

    @Override
    public void extractBackground(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float partialTick) {
        if (minecraft.level == null) extractPanorama(graphics, partialTick);
        graphics.fill(0, 0, width, height, Palette.SCRIM);
    }

    @Override
    public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
        ui.mousePressed(event.button(), doubleClick);
        return true;
    }

    @Override
    public boolean mouseReleased(MouseButtonEvent event) {
        ui.mouseReleased(event.button());
        return true;
    }

    @Override
    public boolean mouseScrolled(double x, double y, double across, double down) {
        ui.scrolled(down);
        return true;
    }

    @Override
    public boolean keyPressed(KeyEvent event) {
        return ui.keyPressed(event) || super.keyPressed(event);
    }

    @Override
    public boolean charTyped(CharacterEvent event) {
        return ui.charTyped(event);
    }

    @Override
    public void onClose() {
        minecraft.setScreenAndShow(parent);
    }

    @Override
    public void removed() {
        ui.close();
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }
}
