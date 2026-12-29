package rabidrat.cb.util;

import org.jspecify.annotations.Nullable;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.function.BiFunction;
import java.util.function.Function;

/**
 * Named profiles, one of them active, which the menu switches, adds, copies, renames and deletes. Never empty. Names
 * are unique ignoring case and at most {@link #MAX_NAME} long. Every change runs {@code onChange} (the owner's save).
 * Client thread only.
 *
 * <p>Profiles can be sorted into folders, one level deep. A folder is only a name a profile carries, so a profile's
 * own name stays unique across all of them, and deleting a folder takes its profiles out of it without losing any.
 */
public final class Profiles<P extends Profiles.Named> {
    /** The longest name a profile can be given. */
    public static final int MAX_NAME = 24;

    /** A profile's name, which only its {@link Profiles} changes. */
    public abstract static class Named {
        private String name;
        private String folder;

        /** One in {@code folder}. */
        protected Named(String name, String folder) {
            this.name = name;
            this.folder = folder;
        }

        public String name() {
            return name;
        }

        /** The folder it is in; empty for none. */
        public String folder() {
            return folder;
        }
    }

    private final String defaultName;
    private final Function<String, P> empty;
    private final BiFunction<P, String, P> copy;
    private final Runnable onChange;
    private final List<P> profiles = new ArrayList<>();
    /** Every folder in the order they are shown, the empty ones too. */
    private final List<String> folders = new ArrayList<>();
    /** Always one of {@link #profiles}. */
    private P active;

    /**
     * @param empty a new empty profile with the given name
     * @param copy  a copy of the profile's contents under the given name
     */
    public Profiles(String defaultName, Function<String, P> empty, BiFunction<P, String, P> copy, Runnable onChange) {
        this.defaultName = defaultName;
        this.empty = empty;
        this.copy = copy;
        this.onChange = onChange;
        active = empty.apply(defaultName);
        profiles.add(active);
    }

    public List<P> all() {
        return Collections.unmodifiableList(profiles);
    }

    public P active() {
        return active;
    }

    /** Makes {@code profile} the active one. */
    public void select(P profile) {
        if (profile == active || !profiles.contains(profile)) return;
        active = profile;
        onChange.run();
    }

    /** A new empty profile beside the active one, made active. */
    public P create() {
        return addActive(empty.apply(uniqueName("profile")));
    }

    /** A new profile with a copy of the active one's contents, made active. */
    public P copyActive() {
        return addActive(copy.apply(active, uniqueName(active.name() + " copy")));
    }

    private P addActive(P profile) {
        ((Named) profile).folder = active.folder();
        profiles.add(profile);
        active = profile;
        onChange.run();
        return profile;
    }

    /** Renames {@code profile}; false, changing nothing, when the name is blank, too long or another profile's. */
    public boolean rename(P profile, String name) {
        String trimmed = name.strip();
        if (trimmed.isEmpty() || trimmed.length() > MAX_NAME || taken(trimmed, profile)) return false;
        if (!trimmed.equals(profile.name())) {
            ((Named) profile).name = trimmed;
            onChange.run();
        }
        return true;
    }

    /** Deletes {@code profile}, unless it's the last one; if it was active, its neighbour is. */
    public boolean delete(P profile) {
        int index = profiles.indexOf(profile);
        if (index < 0 || profiles.size() == 1) return false;
        profiles.remove(index);
        if (profile == active) active = profiles.get(Math.min(index, profiles.size() - 1));
        onChange.run();
        return true;
    }

    // ==================== Folders ====================

    public List<String> folders() {
        return Collections.unmodifiableList(folders);
    }

    /** A new empty folder; returns its name. */
    public String createFolder() {
        String name = uniqueFolder("folder");
        folders.add(name);
        onChange.run();
        return name;
    }

    /** Puts {@code profile} in {@code folder}, or in none for an empty one. */
    public void move(P profile, String folder) {
        if (profile.folder().equals(folder) || !folder.isEmpty() && !folders.contains(folder)) return;
        ((Named) profile).folder = folder;
        onChange.run();
    }

    /** Renames {@code folder}, its profiles staying in it; false, changing nothing, when the name is blank, too long or taken. */
    public boolean renameFolder(String folder, String name) {
        String trimmed = name.strip();
        int index = folders.indexOf(folder);
        if (index < 0 || trimmed.isEmpty() || trimmed.length() > MAX_NAME || folderTaken(trimmed, folder)) return false;
        if (trimmed.equals(folder)) return true;
        folders.set(index, trimmed);
        for (P profile : profiles) {
            if (profile.folder().equals(folder)) ((Named) profile).folder = trimmed;
        }
        onChange.run();
        return true;
    }

    /** Removes {@code folder}; its profiles are kept, in no folder. */
    public void deleteFolder(String folder) {
        if (!folders.remove(folder)) return;
        for (P profile : profiles) {
            if (profile.folder().equals(folder)) ((Named) profile).folder = "";
        }
        onChange.run();
    }

    private boolean folderTaken(String name, @Nullable String except) {
        for (String folder : folders) {
            if (!folder.equals(except) && folder.equalsIgnoreCase(name)) return true;
        }
        return false;
    }

    private String uniqueFolder(String base) {
        for (int n = 1; ; n++) {
            String name = n == 1 ? base : base + " " + n;
            if (!folderTaken(name, null)) return name;
        }
    }

    // ==================== Loading ====================

    /**
     * Replaces every profile and folder with what was read from disk (without saving): names are made unique in order,
     * an empty list leaves one default profile, the one named {@code activeName} (else the first) is active, and a
     * folder only a profile names is added.
     */
    public void replace(List<P> loaded, List<String> loadedFolders, @Nullable String activeName) {
        folders.clear();
        for (String folder : loadedFolders) addLoadedFolder(folder);
        profiles.clear();
        for (P profile : loaded) {
            String name = profile.name().strip();
            ((Named) profile).name = uniqueName(name.isEmpty() ? "profile" : name);
            ((Named) profile).folder = addLoadedFolder(profile.folder());
            profiles.add(profile);
        }
        if (profiles.isEmpty()) profiles.add(empty.apply(defaultName));
        active = profiles.getFirst();
        for (P profile : profiles) {
            if (profile.name().equals(activeName)) active = profile;
        }
    }

    /** Adds a folder read from disk, unless it is there; returns it as it is listed, empty for a blank name. */
    private String addLoadedFolder(String folder) {
        String name = folder.strip();
        if (name.length() > MAX_NAME) name = name.substring(0, MAX_NAME).strip();
        if (name.isEmpty()) return "";
        for (String known : folders) {
            if (known.equalsIgnoreCase(name)) return known;
        }
        folders.add(name);
        return name;
    }

    /** Whether a profile other than {@code except} has this name; names are compared ignoring case. */
    private boolean taken(String name, @Nullable P except) {
        for (P profile : profiles) {
            if (profile != except && profile.name().equalsIgnoreCase(name)) return true;
        }
        return false;
    }

    /** {@code base}, or {@code base 2}, {@code base 3}... whichever is free first, within {@link #MAX_NAME}. */
    private String uniqueName(String base) {
        for (int n = 1; ; n++) {
            String suffix = n == 1 ? "" : " " + n;
            String head = base.length() + suffix.length() > MAX_NAME ? base.substring(0, MAX_NAME - suffix.length()).strip() : base;
            if (!taken(head + suffix, null)) return head + suffix;
        }
    }
}
