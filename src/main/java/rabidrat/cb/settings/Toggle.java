package rabidrat.cb.settings;

import com.google.gson.JsonElement;
import com.google.gson.JsonPrimitive;

/** On or off. */
public final class Toggle extends Setting<Boolean> {
    public Toggle(String key, String name, String about, boolean defaultValue) {
        super(key, name, about, defaultValue);
    }

    public void flip() {
        set(!get());
    }

    @Override
    protected Boolean read(JsonElement json) {
        return json.getAsBoolean();
    }

    @Override
    public JsonElement write() {
        return new JsonPrimitive(get());
    }
}
