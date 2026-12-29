package rabidrat.cb.ui.kit;

import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.renderpearl.api.GpuFormat;
import com.mojang.renderpearl.api.pipeline.BlendFunction;
import com.mojang.renderpearl.api.pipeline.ColorTargetState;
import com.mojang.renderpearl.api.pipeline.PrimitiveTopology;
import com.mojang.renderpearl.api.pipeline.RenderPipeline;
import com.mojang.renderpearl.api.vertex.VertexFormat;
import net.minecraft.client.gui.navigation.ScreenRectangle;
import net.minecraft.client.gui.render.TextureSetup;
import net.minecraft.client.renderer.BindGroupLayouts;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.client.renderer.state.gui.GuiElementRenderState;
import org.joml.Matrix3x2fc;
import org.jspecify.annotations.Nullable;
import rabidrat.cb.Cb;

/**
 * One box, outline, shadow or line on the screen, handed to the game's own GUI renderer, which draws it in its place
 * among text and items. It is a rectangle whose pixels the shader ({@code shaders/ui/shape}) fills by their distance to
 * the shape. Everything is in screen pixels; {@code pose} brings them to GUI units.
 *
 * @param x0       the rectangle drawn: the shape with a margin for its soft edge, cut to the clip
 * @param originX  a box's centre, or where a line starts
 * @param extentX  half a box's size, or where a line ends seen from its start
 * @param radius   a box's corner radius, or half a line's thickness
 * @param outline  the outline's width, or 0 for a filled shape
 * @param softness how far the edge fades either way, or 0 for a sharp one
 * @param colors   top left, bottom left, bottom right and top right of the rectangle drawn
 */
record Shape(Matrix3x2fc pose, ScreenRectangle bounds, float x0, float y0, float x1, float y1, float originX, float originY,
             float extentX, float extentY, float radius, float outline, float softness, boolean line, int[] colors)
    implements GuiElementRenderState {

    private static final VertexFormat FORMAT = VertexFormat.builder(0)
        .addAttribute("Position", GpuFormat.RGB32_FLOAT)
        .addAttribute("Color", GpuFormat.RGBA8_UNORM)
        .addAttribute("UV0", GpuFormat.RG32_FLOAT)
        .addAttribute("UV3", GpuFormat.RG32_FLOAT)
        .addAttribute("Normal", GpuFormat.RGBA8_SNORM)
        .addAttribute("LineWidth", GpuFormat.R32_FLOAT)
        .build();

    private static final RenderPipeline PIPELINE = RenderPipeline.builder(RenderPipelines.GLOBALS_SNIPPET)
        .withLocation(Cb.id("pipeline/ui_shape"))
        .withBindGroupLayout(BindGroupLayouts.PROJECTION)
        .withBindGroupLayout(BindGroupLayouts.DYNAMIC_TRANSFORMS)
        .withVertexShader(Cb.id("ui/shape"))
        .withFragmentShader(Cb.id("ui/shape"))
        .withColorTargetState(new ColorTargetState(BlendFunction.TRANSLUCENT))
        .withVertexBinding(0, FORMAT)
        .withPrimitiveTopology(PrimitiveTopology.QUADS)
        .build();

    @Override
    public void buildVertices(VertexConsumer consumer) {
        corner(consumer, x0, y0, colors[0]);
        corner(consumer, x0, y1, colors[1]);
        corner(consumer, x1, y1, colors[2]);
        corner(consumer, x1, y0, colors[3]);
    }

    private void corner(VertexConsumer consumer, float x, float y, int color) {
        consumer.addVertexWith2DPose(pose, x, y)
            .setColor(color)
            .setUv(x - originX, y - originY)
            .setUv3(extentX, extentY)
            .setNormal(Math.min(outline / 32f, 1f), Math.min(softness / 64f, 1f), line ? 1f : 0f)
            .setLineWidth(radius);
    }

    @Override
    public RenderPipeline pipeline() {
        return PIPELINE;
    }

    @Override
    public TextureSetup textureSetup() {
        return TextureSetup.noTexture();
    }

    /** None: the rectangle is cut to the clip already, to the pixel. */
    @Override
    public @Nullable ScreenRectangle scissorArea() {
        return null;
    }
}
