package rabidrat.cb.mobs;

import rabidrat.cb.util.Worlds;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.entity.HumanoidMobRenderer;
import net.minecraft.client.renderer.entity.LivingEntityRenderer;
import net.minecraft.client.renderer.entity.state.ArmedEntityRenderState;
import net.minecraft.client.renderer.entity.state.AxolotlRenderState;
import net.minecraft.client.renderer.entity.state.BatRenderState;
import net.minecraft.client.renderer.entity.state.BeeRenderState;
import net.minecraft.client.renderer.entity.state.BreezeRenderState;
import net.minecraft.client.renderer.entity.state.ChickenRenderState;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.client.renderer.entity.state.GuardianRenderState;
import net.minecraft.client.renderer.entity.state.HoglinRenderState;
import net.minecraft.client.renderer.entity.state.HumanoidRenderState;
import net.minecraft.client.renderer.entity.state.LivingEntityRenderState;
import net.minecraft.client.renderer.entity.state.ParrotRenderState;
import net.minecraft.client.renderer.entity.state.PiglinRenderState;
import net.minecraft.client.renderer.entity.state.RabbitRenderState;
import net.minecraft.client.renderer.entity.state.ShulkerRenderState;
import net.minecraft.client.renderer.entity.state.SquidRenderState;
import net.minecraft.client.renderer.item.ItemModelResolver;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityDimensions;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.entity.animal.fish.AbstractFish;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Mobs drawn as other mobs. The game draws a mob in two steps: it reads it into a render state (where it is, how it
 * turns, what it holds), then has the renderer of the state's type draw that. {@link #swapped} gives it a state of the
 * other type in place of the mob's own, so the other mob's model, textures and animations are the game's own.
 *
 * <p>The state is read from a stand-in: a mob of the other type that is in no world and never ticks, made to do what
 * the real one does. It is drawn as big as the real one's hitbox, and in it ({@link MobLook}). It only draws: the real
 * mob, its hitbox and everything sent stay as they are.
 */
public final class CosmeticMobs {
    private CosmeticMobs() {}

    /** A mob to read a type's look from, and how big that type is drawn. */
    private record StandIn(Mob mob, MobLook look) {}

    /** What a mob holds and wears. */
    private static final EquipmentSlot[] EQUIPMENT = {EquipmentSlot.MAINHAND, EquipmentSlot.OFFHAND, EquipmentSlot.HEAD,
        EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET};
    /** The version of the UUIDs Hypixel gives its player-shaped mobs and NPCs; people have 4, or 1 when nicked. */
    private static final int NPC_UUID = 2;

    private static final CosmeticMobsSettings settings = CosmeticMobsSettings.INSTANCE;

    /** One for every type in use, filled in anew for each mob it stands in for. They belong to the world they were made in. */
    private static final Map<EntityType<?>, StandIn> standIns = new HashMap<>();
    private static @Nullable List<EntityType<?>> kinds;

    public static void register() {
        Worlds.onChange(standIns::clear);
    }

    /** Every kind of mob that can be drawn as another, by name. */
    public static List<EntityType<?>> kinds() {
        if (kinds == null) {
            List<EntityType<?>> found = new ArrayList<>();
            // Armour stands are what Hypixel builds name tags and custom models from, not mobs.
            Minecraft.getInstance().getEntityRenderDispatcher().renderers.forEach((type, renderer) -> {
                if (renderer instanceof LivingEntityRenderer && type != EntityTypes.ARMOR_STAND) found.add(type);
            });
            found.add(EntityTypes.PLAYER);
            found.sort(Comparator.comparing(CosmeticMobs::name));
            kinds = List.copyOf(found);
        }
        return kinds;
    }

    /** Whether a mob can be drawn as {@code type}: a player has no look without a skin. */
    public static boolean canStandIn(EntityType<?> type) {
        return type != EntityTypes.PLAYER;
    }

    public static String name(EntityType<?> type) {
        return type == EntityTypes.PLAYER ? "Player (NPCs only)" : type.getDescription().getString();
    }

    /** The state to draw {@code entity} from: {@code real}, its own, or another mob's that matches it. */
    public static EntityRenderState swapped(Entity entity, EntityRenderState real, float partialTick) {
        if (!settings.isEnabled() || !(entity instanceof LivingEntity mob) || !(real instanceof LivingEntityRenderState from)) return real;
        CosmeticMobsSettings.Swap swap = settings.swapFor(mob.getType());
        // An invisible mob is left alone: another type could show armour or eyes that the real one doesn't.
        if (swap == null || from.isInvisible || isPerson(mob)) return real;
        LivingEntityRenderState drawn = drawnAs(mob, from, swap, partialTick);
        return drawn == null ? real : drawn;
    }

    /** The state that draws {@code mob}, whose own is {@code from}, the way {@code swap} says; null when it can't be. */
    public static @Nullable LivingEntityRenderState drawnAs(LivingEntity mob, LivingEntityRenderState from, CosmeticMobsSettings.Swap swap, float partialTick) {
        StandIn standIn = standIn(swap.as, mob.level());
        if (standIn == null) return null;

        pose(standIn.mob, mob);
        EntityRenderState read = Minecraft.getInstance().getEntityRenderDispatcher().getRenderer(standIn.mob).createRenderState(standIn.mob, partialTick);
        if (!(read instanceof LivingEntityRenderState to)) return null;
        // Standing, whatever it does: one that crouches or dies doesn't get smaller for it.
        EntityDimensions hitbox = mob.getDimensions(Pose.STANDING);
        MobLook look = standIn.look.sizedAs(standIn.mob);
        to.scale *= look.scaleFor(hitbox) * swap.size.asFloat();
        carryOver(from, to);
        lift(to, look.liftFor(hitbox, to.scale), (look.bottom() + look.height()) * to.scale);
        carryArms(mob, from, to, partialTick);
        // Fish out of water lie flapping on their side.
        if (standIn.mob instanceof AbstractFish) to.isInWater = true;
        animate(to, mob.onGround());
        return to;
    }

    private static boolean isPerson(LivingEntity mob) {
        return mob instanceof Player && mob.getUUID().version() != NPC_UUID;
    }

    private static @Nullable StandIn standIn(EntityType<?> type, Level level) {
        StandIn found = standIns.get(type);
        if (found == null && type.create(level, EntitySpawnReason.LOAD) instanceof Mob mob) {
            // Worlds give mobs their ids and renderers ask for one, to seed how some items look. No real mob has this one.
            mob.setId(-1);
            found = new StandIn(mob, MobLook.measure(mob));
            standIns.put(type, found);
        }
        return found;
    }

    /** Has the stand-in do what {@code mob} does, as far as a renderer asks the mob itself. */
    private static void pose(Mob standIn, LivingEntity mob) {
        standIn.snapTo(mob.position(), mob.getYRot(), mob.getXRot());
        standIn.setDeltaMovement(mob.getDeltaMovement());
        standIn.setOnGround(mob.onGround());
        standIn.tickCount = mob.tickCount;
        standIn.setBaby(mob.isBaby());
        standIn.setAggressive(mob instanceof Mob real && real.isAggressive());
        standIn.setLeftHanded(mob.getMainArm() == HumanoidArm.LEFT);
        for (EquipmentSlot slot : EQUIPMENT) standIn.setItemSlot(slot, mob.getItemBySlot(slot));
    }

    /** What stays the real mob's, whatever it is drawn as. */
    private static void carryOver(LivingEntityRenderState from, LivingEntityRenderState to) {
        to.x = from.x;
        to.y = from.y;
        to.z = from.z;
        to.passengerOffset = from.passengerOffset;
        to.distanceToCameraSq = from.distanceToCameraSq;
        to.lightCoords = from.lightCoords;
        to.outlineColor = from.outlineColor;
        to.displayFireAnimation = from.displayFireAnimation;
        to.boundingBoxWidth = from.boundingBoxWidth;
        to.boundingBoxHeight = from.boundingBoxHeight;
        to.eyeHeight = from.eyeHeight;
        to.leashStates = from.leashStates;
        to.shadowRadius = from.shadowRadius;
        to.shadowPieces.clear();
        to.shadowPieces.addAll(from.shadowPieces);

        to.isDiscrete = from.isDiscrete;
        to.scoreText = from.scoreText;
        to.nameTag = from.nameTag;
        to.nameTagAttachment = from.nameTagAttachment;

        to.bodyRot = from.bodyRot;
        to.yRot = from.yRot;
        to.xRot = from.xRot;
        to.pose = from.pose;
        to.bedOrientation = from.bedOrientation;
        to.isUpsideDown = from.isUpsideDown;
        to.isInWater = from.isInWater;
        to.isAutoSpinAttack = from.isAutoSpinAttack;
        to.isFullyFrozen = from.isFullyFrozen;
        to.hasRedOverlay = from.hasRedOverlay;
        to.deathTime = from.deathTime;
        to.ticksSinceKineticHitFeedback = from.ticksSinceKineticHitFeedback;

        // Longer legs take fewer steps. A baby's steps are quick already, for a mob that can only be drawn small.
        float stride = from.isBaby == to.isBaby ? to.scale : 1f;
        to.walkAnimationPos = from.walkAnimationPos / stride;
        to.walkAnimationSpeed = from.walkAnimationSpeed;
        to.wornHeadAnimationPos = from.wornHeadAnimationPos;
    }

    /**
     * Draws the mob {@code lift} blocks higher. Its shadow and name are drawn from the same place, so they are put back
     * down: the shadow on the ground, and the name where the real mob has it, or on top of a taller one ({@code top}
     * blocks from its feet).
     */
    private static void lift(LivingEntityRenderState state, float lift, float top) {
        Vec3 up = new Vec3(0, lift, 0);
        state.passengerOffset = state.passengerOffset == null ? up : state.passengerOffset.add(up);
        state.shadowPieces.replaceAll(piece -> new EntityRenderState.ShadowPiece(piece.relativeX(), piece.relativeY() - lift,
            piece.relativeZ(), piece.shapeBelow(), piece.alpha()));
        Vec3 tag = state.nameTagAttachment;
        if (tag != null) state.nameTagAttachment = new Vec3(tag.x, Math.max(tag.y - lift, top), tag.z);
    }

    /** What the real mob does with its arms and what is in them, for a stand-in that has arms too. */
    private static void carryArms(LivingEntity mob, LivingEntityRenderState from, LivingEntityRenderState to, float partialTick) {
        ItemModelResolver items = Minecraft.getInstance().getItemModelResolver();
        if (to instanceof HumanoidRenderState humanoid) {
            HumanoidMobRenderer.extractHumanoidRenderState(mob, humanoid, partialTick, items);
            if (from instanceof HumanoidRenderState real && real.isUsingItem) {
                humanoid.rightArmPose = real.rightArmPose;
                humanoid.leftArmPose = real.leftArmPose;
            }
        } else if (to instanceof ArmedEntityRenderState armed) {
            ArmedEntityRenderState.extractArmedEntityRenderState(mob, armed, items, partialTick);
        }
    }

    /**
     * What a mob's own ticks would do, which a stand-in doesn't have: wings, tails and hops run off the real mob's age
     * instead. The numbers are the game's, or close to them.
     */
    private static void animate(LivingEntityRenderState state, boolean onGround) {
        float age = state.ageInTicks;
        switch (state) {
            case BatRenderState bat -> bat.flyAnimationState.start(0);
            case BeeRenderState bee -> bee.isOnGround = false;
            case BreezeRenderState breeze -> breeze.idle.start(0);
            case RabbitRenderState rabbit when rabbit.walkAnimationSpeed > 0.05f -> rabbit.hopAnimationState.start(0);
            case SquidRenderState squid -> squid.tentacleAngle = Math.abs(Mth.sin(age * 0.15f)) * Mth.PI * 0.25f;
            case GuardianRenderState guardian -> guardian.tailAnimation = age * 0.3f;
            case ChickenRenderState chicken when !onGround -> {
                chicken.flap = age * 2f;
                chicken.flapSpeed = 1f;
            }
            case ParrotRenderState parrot when !onGround -> parrot.flapAngle = Mth.sin(age * 2f) + 1f;
            case AxolotlRenderState axolotl -> {
                axolotl.inWaterFactor = axolotl.isInWater ? 1f : 0f;
                axolotl.onGroundFactor = 1f - axolotl.inWaterFactor;
                axolotl.movingFactor = Math.min(axolotl.walkAnimationSpeed * 3f, 1f);
            }
            // These two shake outside the Nether, as they would before they turn into zombies.
            case PiglinRenderState piglin -> piglin.isConverting = false;
            case HoglinRenderState hoglin -> hoglin.isConverting = false;
            // It has an offset of its own, sliding over from where it last stood: here that was another mob's place.
            case ShulkerRenderState shulker when shulker.passengerOffset != null -> shulker.renderOffset = shulker.passengerOffset;
            default -> {}
        }
    }
}
