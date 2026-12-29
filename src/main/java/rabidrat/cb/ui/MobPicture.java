package rabidrat.cb.ui;

import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.client.renderer.entity.state.LivingEntityRenderState;
import net.minecraft.client.renderer.texture.MissingTextureAtlasSprite;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.core.Holder;
import net.minecraft.data.AtlasIds;
import net.minecraft.world.entity.EntityDimensions;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.SpawnEggItem;
import org.joml.Quaternionf;
import org.joml.Vector3f;
import org.jspecify.annotations.Nullable;
import rabidrat.cb.mobs.CosmeticMobs;
import rabidrat.cb.mobs.CosmeticMobsSettings;
import rabidrat.cb.ui.kit.Canvas;
import rabidrat.cb.ui.kit.Palette;
import rabidrat.cb.ui.kit.Type;

import java.util.HashMap;
import java.util.Map;

/** Pictures of mobs: a small one (the spawn egg), and the mob itself, turning its head to the mouse. */
final class MobPicture {
    private static final int FULL_LIGHT = 0xF000F0;
    /** How far it is turned to the side, so its length shows too. */
    private static final float SIDEWAYS = 28f;
    /** How much of the box the mob's hitbox fills; the rest is for wings and legs. */
    private static final float FILLS = 0.5f;

    private static final Map<EntityType<?>, ItemStack> eggs = new HashMap<>();
    /** The mob being shown: in no world, and made anew when another is picked. */
    private @Nullable LivingEntity mob;

    /**
     * Draws the kind's spawn egg; a player's head for players, and the first letter of the few others without one. Before
     * there are items to draw, the egg's texture stands in.
     */
    static void egg(Canvas canvas, EntityType<?> type, float centreX, float centreY, float size) {
        if (!BlockIcons.itemsAreReady()) {
            TextureAtlasSprite texture = Minecraft.getInstance().getAtlasManager().getAtlasOrThrow(AtlasIds.ITEMS)
                .getSprite(EntityType.getKey(type).withPath(name -> "item/" + name + "_spawn_egg"));
            if (texture.contents().name().equals(MissingTextureAtlasSprite.getLocation())) letter(canvas, type, centreX, centreY);
            else canvas.sprite(texture, 0xFFFFFFFF, centreX, centreY, size);
            return;
        }
        ItemStack egg = eggs.computeIfAbsent(type, kind -> SpawnEggItem.byId(kind).map(Holder::value).map(ItemStack::new).orElse(ItemStack.EMPTY));
        if (!egg.isEmpty()) canvas.item(egg, centreX, centreY, size);
        else if (type == EntityTypes.PLAYER) canvas.item(new ItemStack(Items.PLAYER_HEAD), centreX, centreY, size);
        else letter(canvas, type, centreX, centreY);
    }

    private static void letter(Canvas canvas, EntityType<?> type, float centreX, float centreY) {
        canvas.textCentred(Type.STRONG, centreX, centreY, Palette.DIM, CosmeticMobs.name(type).substring(0, 1));
    }

    /**
     * Draws a {@code type} in the box, as itself or as {@code swap} has it, both at the size that fits the real one's
     * hitbox, so the two can be compared. False when there is no world to take one from.
     */
    boolean draw(Canvas canvas, EntityType<?> type, CosmeticMobsSettings.@Nullable Swap swap, float x, float y, float w, float h, float mouseX, float mouseY) {
        LivingEntity shown = mob(type);
        if (shown == null) return false;
        shown.tickCount = (int) (System.nanoTime() / 50_000_000L % 100_000L);
        float partialTick = System.nanoTime() % 50_000_000L / 50_000_000f;
        EntityRenderState read = Minecraft.getInstance().getEntityRenderDispatcher().getRenderer(shown).createRenderState(shown, partialTick);
        if (!(read instanceof LivingEntityRenderState state)) return false;
        state.shadowPieces.clear();
        state.outlineColor = 0;
        state.nameTag = null;
        state.scoreText = null;
        state.lightCoords = FULL_LIGHT;
        float turn = (float) Math.atan((x + w / 2 - mouseX) / w) * 20f;
        float nod = (float) Math.atan((y + h / 2 - mouseY) / h) * 20f;
        state.bodyRot = 180f + SIDEWAYS + turn;
        state.yRot = turn;
        state.xRot = -nod;
        if (swap != null) {
            LivingEntityRenderState swapped = CosmeticMobs.drawnAs(shown, state, swap, partialTick);
            if (swapped == null) return false;
            state = swapped;
        }
        EntityDimensions hitbox = shown.getDimensions(Pose.STANDING);
        float scale = canvas.guiScale();
        float perBlock = Math.min(w / hitbox.width(), h / hitbox.height()) * FILLS / scale;
        Quaternionf upright = new Quaternionf().rotateZ((float) Math.PI);
        canvas.graphics().entity(state, perBlock, new Vector3f(0, hitbox.height() / 2, 0), upright, new Quaternionf(),
            (int) Math.ceil(x / scale), (int) Math.ceil(y / scale), (int) ((x + w) / scale), (int) ((y + h) / scale));
        return true;
    }

    private @Nullable LivingEntity mob(EntityType<?> type) {
        Minecraft client = Minecraft.getInstance();
        if (client.level == null) return null;
        if (type == EntityTypes.PLAYER) return client.player;
        if (mob == null || mob.getType() != type || mob.level() != client.level) {
            mob = type.create(client.level, EntitySpawnReason.LOAD) instanceof LivingEntity made ? made : null;
            // Worlds give mobs their ids and renderers ask for one, to seed how some items look. No real mob has this one.
            if (mob != null) mob.setId(-1);
        }
        return mob;
    }
}
