package rabidrat.cb.settings;

import com.google.gson.JsonObject;

import java.util.ArrayList;
import java.util.List;

/** One of cb's three features: whether it is on, and its settings. Each is a section of {@code settings.json}. */
public abstract class Feature {
    private final String key;
    private final String name;
    private final List<Setting<?>> settings = new ArrayList<>();
    private boolean enabled;

    protected Feature(String key, String name) {
        this.key = key;
        this.name = name;
    }

    /** Its section in the settings file. */
    final String key() {
        return key;
    }

    public final String name() {
        return name;
    }

    protected final <S extends Setting<?>> S add(S setting) {
        settings.add(setting);
        return setting;
    }

    public final boolean isEnabled() {
        return enabled;
    }

    public final void setEnabled(boolean on) {
        if (enabled == on) return;
        enabled = on;
        onToggle(on);
        Config.save();
    }

    public final void toggle() {
        setEnabled(!enabled);
    }

    /** It was turned on or off (not called for what was saved, when the game starts). */
    protected void onToggle(boolean on) {}

    void load(JsonObject json) {
        enabled = json.has("enabled") && json.get("enabled").isJsonPrimitive() && json.get("enabled").getAsBoolean();
        for (Setting<?> setting : settings) {
            if (json.has(setting.key())) setting.load(json.get(setting.key()));
        }
        loadMore(json);
    }

    JsonObject save() {
        JsonObject json = new JsonObject();
        json.addProperty("enabled", enabled);
        for (Setting<?> setting : settings) json.add(setting.key(), setting.write());
        saveMore(json);
        return json;
    }

    /** Reads what isn't a plain setting. */
    protected void loadMore(JsonObject json) {}

    protected void saveMore(JsonObject json) {}
}
