package rabidrat.cb.mobs;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.EntityModel;
import net.minecraft.client.model.geom.ModelLayers;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.renderer.entity.LivingEntityRenderer;
import net.minecraft.client.renderer.entity.state.LivingEntityRenderState;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.EntityDimensions;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.entity.ambient.Bat;
import net.minecraft.world.entity.animal.bee.Bee;
import net.minecraft.world.entity.animal.feline.Cat;
import net.minecraft.world.entity.animal.feline.Ocelot;
import org.joml.Vector3f;

import java.util.List;
import java.util.Set;

/**
 * How big a mob is drawn, in blocks: its model's height, its width and length averaged, how far above its feet the
 * model begins, and whether it is one that hovers. Its own hitbox doesn't say: a bee's wings and a spider's legs reach
 * far outside theirs.
 */
record MobLook(float width, float height, float bottom, boolean hovers) {
    /** How many times wider than the hitbox a mob may be, at the hitbox's height: a bee's wings may stick out of it. */
    private static final float WIDE = (float) Math.log(2.2);
    /** How many times wider it has to be for its width to count in full. */
    private static final float FAR_TOO_WIDE = (float) Math.log(8);
    /** A model that begins this far up, as a part of its height, hovers: a phantom, an allay. */
    private static final float OFF_THE_GROUND = 0.1f;
    /** The parts of a model that are models of their own: a slime's jelly and a breeze's wind. */
    private static final Set<String> LAYERS = Set.of("main", "outer", "wind");

    /** Measures the model of {@code grown}, a new grown-up mob. */
    @SuppressWarnings({"unchecked", "rawtypes"})
    static MobLook measure(Mob grown) {
        LivingEntityRenderer renderer = (LivingEntityRenderer) Minecraft.getInstance().getEntityRenderDispatcher().getRenderer(grown);
        LivingEntityRenderState state = (LivingEntityRenderState) renderer.createRenderState(grown, 1f);
        // Fish on land are drawn on their side.
        state.isInWater = true;
        // What LivingEntityRenderer.submit does to a model before drawing it, here one that faces along an axis.
        PoseStack pose = new PoseStack();
        renderer.setupRotations(state, pose, 180f, 1f);
        pose.scale(-1f, -1f, 1f);
        renderer.scale(state, pose);
        pose.translate(0f, EntityModel.MODEL_Y_OFFSET, 0f);
        Vector3f min = new Vector3f(Float.POSITIVE_INFINITY);
        Vector3f max = new Vector3f(Float.NEGATIVE_INFINITY);
        for (ModelPart model : models(grown, renderer)) {
            model.getExtentsForGui(pose, corner -> {
                min.min(corner);
                max.max(corner);
            });
        }
        // A cat's tail hangs down into the ground until it is animated. A squid's tentacles really are below its feet.
        float bottom = grown instanceof Cat || grown instanceof Ocelot ? 0f : min.y;
        float height = max.y - bottom;
        boolean hovers = grown instanceof Bee || grown instanceof Bat || bottom > height * OFF_THE_GROUND;
        return new MobLook((max.x - min.x + max.z - min.z) * 0.5f, height, bottom, hovers);
    }

    /**
     * The grown-up model of {@code mob}'s type, standing, in all its {@link #LAYERS}. Not the renderer's, which may be
     * a baby's: it is whichever was drawn last.
     */
    private static List<ModelPart> models(Mob mob, LivingEntityRenderer<?, ?, ?> renderer) {
        Identifier type = EntityType.getKey(mob.getType());
        List<ModelPart> found = ModelLayers.getKnownLocations()
            .filter(layer -> layer.model().equals(type) && LAYERS.contains(layer.layer()))
            .map(Minecraft.getInstance().getEntityModels()::bakeLayer).toList();
        // A few (tropical fish, camel husks) have none under their own name, and no babies either.
        return found.isEmpty() ? List.of(renderer.getModel().root()) : found;
    }

    /** This, measured on a grown-up, for {@code mob} as it is now, which may be a baby. */
    MobLook sizedAs(Mob mob) {
        float size = mob.getDimensions(Pose.STANDING).height() / mob.getType().getHeight();
        return new MobLook(width * size, height * size, bottom * size, hovers);
    }

    /**
     * What to scale it by to fill {@code hitbox}: to its height, wings and legs sticking out at the sides. One far wider
     * than the hitbox at that, as a spider is in a zombie's, is smaller, the more so the wider it is.
     */
    float scaleFor(EntityDimensions hitbox) {
        float byHeight = (float) Math.log(hitbox.height() / height);
        float byWidth = (float) Math.log(hitbox.width() / width);
        float tooWide = Mth.clamp((byHeight - byWidth - WIDE) / (FAR_TOO_WIDE - WIDE), 0f, 1f);
        return (float) Math.exp(Mth.lerp(tooWide * 0.5f, byHeight, byWidth));
    }

    /** How far to raise it, drawn {@code scale} times as big: one that hovers to the hitbox's middle, any other onto its floor. */
    float liftFor(EntityDimensions hitbox, float scale) {
        float over = hovers ? Math.max(hitbox.height() - height * scale, 0f) * 0.5f : 0f;
        return over - bottom * scale;
    }
}
