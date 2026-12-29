package rabidrat.cb.settings;

import com.google.gson.JsonElement;
import com.google.gson.JsonPrimitive;

/** A piece of text the menu doesn't show by itself. */
public final class TextSetting extends Setting<String> {
    public TextSetting(String key, String defaultValue) {
        super(key, "", "", defaultValue);
    }

    @Override
    protected String read(JsonElement json) {
        return json.getAsString();
    }

    @Override
    public JsonElement write() {
        return new JsonPrimitive(get());
    }
}
