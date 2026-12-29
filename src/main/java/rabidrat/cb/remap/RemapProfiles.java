package rabidrat.cb.remap;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonNull;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import rabidrat.cb.Cb;
import rabidrat.cb.util.Profiles;
import rabidrat.cb.util.SafeFiles;
import org.jspecify.annotations.Nullable;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

/**
 * Block Remaps' profiles: named sets of remaps, one set in use.
 *
 * <p>The set in use lives in {@code global_remaps.json} and is edited, exported and cleared as always. Switching
 * profiles puts the old profile's remaps aside here and puts the new one's in use. The remaps from before profiles
 * become the first profile, "default", and a deleted profile's go to a backup file. Kept in
 * {@code config/cb/remap_profiles.json}: the profile in use is written as it stood at the last profile change, but
 * {@code global_remaps.json} is what counts. Client thread only.
 */
public final class RemapProfiles {
    private RemapProfiles() {}

    public static final class Profile extends Profiles.Named {
        /** The remaps as last put aside, as {@code global_remaps.json} holds them; null for none. */
        private @Nullable JsonElement remaps;

        private Profile(String name, @Nullable JsonElement remaps) {
            this(name, "", remaps);
        }

        private Profile(String name, String folder, @Nullable JsonElement remaps) {
            super(name, folder);
            this.remaps = remaps;
        }
    }

    private static final Path FILE = Cb.FOLDER.resolve("remap_profiles.json");
    private static final Gson GSON = new GsonBuilder().disableHtmlEscaping().create();
    private static final Profiles<Profile> profiles = new Profiles<>("default", name -> new Profile(name, null),
        RemapProfiles::copy, RemapProfiles::onChange);

    /** The profile whose remaps are in use now. */
    private static @Nullable Profile inUse;
    /** The profiles as of the last change, to tell which one a delete took. */
    private static List<Profile> known = List.of();

    public static Profiles<Profile> store() {
        return profiles;
    }

    /** How many source blocks {@code profile} remaps. */
    public static int remapCount(Profile profile) {
        if (profile == inUse) return GlobalRemap.sources().size();
        return profile.remaps != null && profile.remaps.isJsonObject() ? profile.remaps.getAsJsonObject().size() : 0;
    }

    /** A copy of {@code profile}'s remaps under {@code name}; the profile in use is copied as its remaps are now. */
    private static Profile copy(Profile profile, String name) {
        putAside(profile);
        return new Profile(name, profile.remaps == null ? null : profile.remaps.deepCopy());
    }

    /** Copies the remaps in use into {@code profile}, if it's the profile in use. */
    private static void putAside(@Nullable Profile profile) {
        if (profile == null || profile != inUse) return;
        profile.remaps = GlobalRemap.snapshot();
    }

    /** After any change: a deleted profile's remaps are backed up, and a different active profile puts its own in use. */
    private static void onChange() {
        for (Profile profile : known) {
            if (profiles.all().contains(profile)) continue;
            putAside(profile);
            GlobalRemap.backup(profile.remaps);
        }
        known = List.copyOf(profiles.all());
        // First, so the old profile's remaps are on disk here before the new one's replace them in global_remaps.json.
        save();
        Profile active = profiles.active();
        if (active == inUse) return;
        inUse = active;
        GlobalRemap.replaceAll(active.remaps);
    }

    // ==================== Storage ====================

    /** Reads the profiles once the remaps in use are loaded; the active one takes them as they are. */
    static void load() {
        List<Profile> loaded = new ArrayList<>();
        List<String> folders = new ArrayList<>();
        String activeName = null;
        try {
            if (Files.exists(FILE)) {
                JsonObject root = JsonParser.parseString(Files.readString(FILE)).getAsJsonObject();
                for (JsonElement element : root.getAsJsonArray("profiles")) {
                    JsonObject json = element.getAsJsonObject();
                    JsonElement remaps = json.get("remaps");
                    loaded.add(new Profile(json.get("name").getAsString(), json.has("folder") ? json.get("folder").getAsString() : "",
                        remaps == null || remaps.isJsonNull() ? null : remaps));
                }
                if (root.has("folders")) {
                    for (JsonElement folder : root.getAsJsonArray("folders")) folders.add(folder.getAsString());
                }
                if (root.has("active")) activeName = root.get("active").getAsString();
            }
        } catch (Exception e) {
            SafeFiles.keepBroken(FILE, e);
            loaded.clear();
            folders.clear();
        }
        profiles.replace(loaded, folders, activeName);
        inUse = profiles.active();
        known = List.copyOf(profiles.all());
    }

    /**
     * Writes every profile, one line for each: a big collection indented like the other files is three times the size,
     * and it is written on every switch.
     */
    private static void save() {
        putAside(inUse);
        JsonArray folders = new JsonArray();
        for (String folder : profiles.folders()) folders.add(folder);
        StringBuilder text = new StringBuilder("{\n\"active\": ").append(GSON.toJson(profiles.active().name()))
            .append(",\n\"folders\": ").append(GSON.toJson(folders)).append(",\n\"profiles\": [\n");
        List<Profile> all = profiles.all();
        for (int i = 0; i < all.size(); i++) {
            Profile profile = all.get(i);
            JsonObject json = new JsonObject();
            json.addProperty("name", profile.name());
            if (!profile.folder().isEmpty()) json.addProperty("folder", profile.folder());
            json.add("remaps", profile.remaps == null ? JsonNull.INSTANCE : profile.remaps);
            text.append(GSON.toJson(json)).append(i + 1 < all.size() ? ",\n" : "\n");
        }
        text.append("]\n}\n");
        SafeFiles.write(FILE, text.toString());
    }
}
