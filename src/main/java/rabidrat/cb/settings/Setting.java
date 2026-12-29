package rabidrat.cb.settings;

import com.google.gson.JsonElement;

import java.util.Objects;

/**
 * One value a {@link Feature} can be set to, with the name and the line about it the menu shows. Changing it saves the
 * settings file a moment later. Main thread only; a value the chunk builders need is copied into a volatile field by
 * the feature that owns it.
 */
public abstract class Setting<T> {
    private final String key;
    private final String name;
    private final String about;
    private final T defaultValue;
    private T value;
    private Runnable onChange = () -> {};

    protected Setting(String key, String name, String about, T defaultValue) {
        this.key = key;
        this.name = name;
        this.about = about;
        this.defaultValue = defaultValue;
        this.value = defaultValue;
    }

    /** What it is called in the settings file. */
    public final String key() {
        return key;
    }

    public final String name() {
        return name;
    }

    /** One line saying what it does. */
    public final String about() {
        return about;
    }

    public final T get() {
        return value;
    }

    public final void set(T newValue) {
        T fitted = fit(newValue);
        if (Objects.equals(fitted, value)) return;
        value = fitted;
        onChange.run();
        Config.save();
    }

    public final void reset() {
        set(defaultValue);
    }

    /** What to do whenever the value changes. */
    public Setting<T> onChange(Runnable action) {
        onChange = action;
        return this;
    }

    /** {@code value} brought into what the setting allows. */
    protected T fit(T value) {
        return value;
    }

    /** Takes the saved value, without saving it again; one of the wrong kind is left out. */
    public final void load(JsonElement json) {
        try {
            value = fit(read(json));
        } catch (RuntimeException wrongKind) {
            value = defaultValue;
        }
    }

    protected abstract T read(JsonElement json);

    public abstract JsonElement write();
}
