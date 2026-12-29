package rabidrat.cb.settings;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientLifecycleEvents;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import rabidrat.cb.Cb;
import rabidrat.cb.util.SafeFiles;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

/**
 * {@code config/cb/settings.json}: every feature's settings. Written once a second at most, and when the game closes,
 * so dragging a slider doesn't write the file for every step. A section nobody reads is kept as it was.
 */
public final class Config {
    private Config() {}

    private static final Path FILE = Cb.FOLDER.resolve("settings.json");
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().disableHtmlEscaping().create();
    private static final int WRITE_AFTER_TICKS = 20;

    private static List<Feature> features = List.of();
    private static JsonObject root = new JsonObject();
    private static boolean changed;
    private static int waited;

    /** Reads the settings of {@code all} and keeps them saved from now on. */
    public static void load(List<Feature> all) {
        features = List.copyOf(all);
        try {
            if (Files.exists(FILE) && JsonParser.parseString(Files.readString(FILE)) instanceof JsonObject saved) root = saved;
        } catch (Exception e) {
            SafeFiles.keepBroken(FILE, e);
        }
        for (Feature feature : features) {
            JsonElement section = root.get(feature.key());
            if (section instanceof JsonObject json) feature.load(json);
        }
        changed = false;
        ClientTickEvents.END_CLIENT_TICK.register(client -> {
            if (changed && ++waited >= WRITE_AFTER_TICKS) write();
        });
        ClientLifecycleEvents.CLIENT_STOPPING.register(client -> {
            if (changed) write();
        });
    }

    /** Something changed: the file is written soon. */
    public static void save() {
        changed = true;
    }

    private static void write() {
        changed = false;
        waited = 0;
        for (Feature feature : features) root.add(feature.key(), feature.save());
        SafeFiles.write(FILE, GSON.toJson(root));
    }
}
