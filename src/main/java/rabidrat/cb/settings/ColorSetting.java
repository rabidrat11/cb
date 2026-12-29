package rabidrat.cb.settings;

import com.google.gson.JsonElement;
import com.google.gson.JsonPrimitive;
import org.jspecify.annotations.Nullable;

import java.util.Locale;

/** A colour without transparency, saved as {@code "#RRGGBB"}. */
public final class ColorSetting extends Setting<Integer> {
    public ColorSetting(String key, String name, String about, int defaultRgb) {
        super(key, name, about, defaultRgb & 0xFFFFFF);
    }

    public String hex() {
        return String.format(Locale.ROOT, "#%06X", get());
    }

    /** {@code #RRGGBB}, {@code RRGGBB} or {@code RGB} as a colour, or null when it is none of these. */
    public static @Nullable Integer parse(String text) {
        String digits = text.strip();
        if (digits.startsWith("#")) digits = digits.substring(1);
        if (digits.length() == 3) digits = digits.replaceAll("(.)", "$1$1");
        if (!digits.matches("[0-9a-fA-F]{6}")) return null;
        return Integer.parseInt(digits, 16);
    }

    @Override
    protected Integer fit(Integer value) {
        return value & 0xFFFFFF;
    }

    @Override
    protected Integer read(JsonElement json) {
        Integer parsed = parse(json.getAsString());
        if (parsed == null) throw new IllegalArgumentException("Not a colour: " + json);
        return parsed;
    }

    @Override
    public JsonElement write() {
        return new JsonPrimitive(hex());
    }
}
