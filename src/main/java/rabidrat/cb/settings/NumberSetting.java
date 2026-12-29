package rabidrat.cb.settings;

import com.google.gson.JsonElement;
import com.google.gson.JsonPrimitive;

import java.util.function.DoubleFunction;

/** A number between two others, in steps, set with a slider or typed. */
public final class NumberSetting extends Setting<Double> {
    private final double min;
    private final double max;
    private final double step;
    /** Whether a slider spends its length on powers rather than sums: for a range like 1 to 8192. */
    private final boolean powers;
    private final DoubleFunction<String> shown;

    public NumberSetting(String key, String name, String about, double defaultValue, double min, double max, double step, boolean powers,
                         DoubleFunction<String> shown) {
        super(key, name, about, defaultValue);
        this.min = min;
        this.max = max;
        this.step = step;
        this.powers = powers;
        this.shown = shown;
    }

    public double min() {
        return min;
    }

    public double max() {
        return max;
    }

    public int asInt() {
        return (int) Math.round(get());
    }

    public float asFloat() {
        return get().floatValue();
    }

    public String shown() {
        return shown.apply(get());
    }

    /** Where the value is between the ends of a slider, 0 to 1. */
    public double fraction() {
        return powers ? Math.log(get() / min) / Math.log(max / min) : (get() - min) / (max - min);
    }

    public void setFraction(double fraction) {
        double f = Math.clamp(fraction, 0, 1);
        set(powers ? min * Math.pow(max / min, f) : min + (max - min) * f);
    }

    /** Takes a typed number, a percentage too when it is shown as one; false when it isn't a number. */
    public boolean type(String text) {
        String number = text.strip().replace(',', '.');
        boolean percent = number.endsWith("%") || shown().endsWith("%");
        if (number.endsWith("%")) number = number.substring(0, number.length() - 1).strip();
        try {
            double value = Double.parseDouble(number);
            if (!Double.isFinite(value)) return false;
            set(percent ? value / 100 : value);
            return true;
        } catch (NumberFormatException notANumber) {
            return false;
        }
    }

    @Override
    protected Double fit(Double value) {
        // Counted from zero in whole steps, so 0.1 steps give 0.3 and not 0.30000000000000004.
        double steps = Math.round(value / step);
        double fitted = step < 1 ? steps / Math.round(1 / step) : steps * step;
        return Math.clamp(fitted, min, max);
    }

    @Override
    protected Double read(JsonElement json) {
        return json.getAsDouble();
    }

    @Override
    public JsonElement write() {
        double value = get();
        return value == Math.rint(value) ? new JsonPrimitive((long) value) : new JsonPrimitive(value);
    }
}
