package rabidrat.cb.mobs;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonPrimitive;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.EntityType;
import org.jspecify.annotations.Nullable;
import rabidrat.cb.settings.Config;
import rabidrat.cb.settings.Feature;
import rabidrat.cb.settings.NumberSetting;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** The settings of {@link CosmeticMobs}: which mobs are drawn as which. */
public final class CosmeticMobsSettings extends Feature {
    public static final CosmeticMobsSettings INSTANCE = new CosmeticMobsSettings();

    private static final String MOBS = "mobs";

    /** What one kind of mob is drawn as. */
    public static final class Swap {
        public final EntityType<?> as;
        /** On top of the size that fills the real mob's hitbox. */
        public final NumberSetting size = new NumberSetting("size", "Size", "100% fills the real mob's hitbox", 1, 0.25, 3, 0.05, false,
            value -> Math.round(value * 100) + "%");

        private Swap(EntityType<?> as) {
            this.as = as;
        }
    }

    /** In the order they were added. Main thread only, which is also where mobs are read for drawing. */
    private final Map<EntityType<?>, Swap> swaps = new LinkedHashMap<>();

    private CosmeticMobsSettings() {
        super("cosmetic_mobs", "Mobs");
    }

    /** The kinds of mob drawn as another. */
    public List<EntityType<?>> swapped() {
        return List.copyOf(swaps.keySet());
    }

    public @Nullable Swap swapFor(EntityType<?> mob) {
        return swaps.get(mob);
    }

    /** Draws every {@code mob} as {@code as}, as big as its hitbox. */
    public void swap(EntityType<?> mob, EntityType<?> as) {
        swaps.put(mob, new Swap(as));
        Config.save();
    }

    /** Draws {@code mob} as itself again. */
    public void remove(EntityType<?> mob) {
        if (swaps.remove(mob) != null) Config.save();
    }

    @Override
    protected void loadMore(JsonObject json) {
        swaps.clear();
        if (!(json.get(MOBS) instanceof JsonArray saved)) return;
        for (JsonElement each : saved) {
            if (!(each instanceof JsonObject entry)) continue;
            EntityType<?> mob = type(entry.get("mob"));
            EntityType<?> as = type(entry.get("as"));
            if (mob == null || as == null) continue;
            Swap swap = new Swap(as);
            if (entry.has("size")) swap.size.load(entry.get("size"));
            swaps.put(mob, swap);
        }
    }

    private static @Nullable EntityType<?> type(@Nullable JsonElement id) {
        Identifier parsed = id instanceof JsonPrimitive text ? Identifier.tryParse(text.getAsString()) : null;
        return parsed == null ? null : BuiltInRegistries.ENTITY_TYPE.getOptional(parsed).orElse(null);
    }

    @Override
    protected void saveMore(JsonObject json) {
        JsonArray saved = new JsonArray();
        swaps.forEach((mob, swap) -> {
            JsonObject each = new JsonObject();
            each.addProperty("mob", EntityType.getKey(mob).toString());
            each.addProperty("as", EntityType.getKey(swap.as).toString());
            each.add("size", swap.size.write());
            saved.add(each);
        });
        json.add(MOBS, saved);
    }
}
