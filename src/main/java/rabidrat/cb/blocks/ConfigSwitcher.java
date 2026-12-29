package rabidrat.cb.blocks;

import rabidrat.cb.Cb;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

/**
 * Named cosmetic layouts, ported from cosmetic-blocks (cosmetic/ConfigSwitcher.kt): each config is its own file, one
 * is in use at a time (the hidden Active Config setting), and switching saves the one left before loading the next.
 * Room blocks are shared by every config, as in cosmetic-blocks. Main thread only.
 */
public final class ConfigSwitcher {
    private ConfigSwitcher() {}

    public static String active() {
        return CosmeticBlocksSettings.INSTANCE.activeConfig.get();
    }

    public static List<String> list() {
        return CosmeticFiles.configNames();
    }

    /** Creates an empty config; false when the name is unusable or taken. */
    public static boolean create(String name) {
        if (!CosmeticFiles.isValidName(name)) return false;
        Path file = CosmeticFiles.configFile(name);
        if (Files.exists(file)) return false;
        try {
            CosmeticFiles.writeText(file, "{}");
            return true;
        } catch (IOException e) {
            Cb.LOGGER.warn("Could not create cosmetic config {}", name, e);
            return false;
        }
    }

    /** Switches to config {@code name}, saving the one in use first; false when it doesn't exist. */
    public static boolean load(String name) {
        if (!CosmeticFiles.isValidName(name)) return false;
        if (name.equals(active())) return true;
        Path file = CosmeticFiles.configFile(name);
        if (!Files.exists(file) && !name.equals("default")) return false;
        CosmeticSaves.awaitPending();
        CosmeticSaves.saveSync(CosmeticFiles.configFile(active()));
        DirtySections.markAllCached();
        CosmeticBlocksSettings.INSTANCE.activeConfig.set(name);
        CosmeticSaves.loadFrom(file);
        DirtySections.markAllCached();
        return true;
    }

    /** Deletes config {@code name}; never {@code default}. Deleting the one in use goes back to {@code default}. */
    public static boolean delete(String name) {
        if (name.equals("default") || !CosmeticFiles.isValidName(name)) return false;
        Path file = CosmeticFiles.configFile(name);
        if (!Files.exists(file)) return false;
        CosmeticSaves.awaitPending();
        boolean inUse = name.equals(active());
        if (inUse) CosmeticSaves.dropPendingSave();
        try {
            Files.delete(file);
        } catch (IOException e) {
            Cb.LOGGER.warn("Could not delete cosmetic config {}", name, e);
            return false;
        }
        if (inUse) {
            DirtySections.markAllCached();
            CosmeticBlocksSettings.INSTANCE.activeConfig.set("default");
            CosmeticSaves.loadFrom(CosmeticFiles.configFile("default"));
            DirtySections.markAllCached();
        }
        return true;
    }

    /** Reloads the config in use from its file, after every queued write has landed. */
    static void reload() {
        CosmeticSaves.flushAll();
        CosmeticSaves.loadFrom(CosmeticFiles.configFile(active()));
        DirtySections.markAllCached();
    }
}
