package rabidrat.cb.blocks;

import rabidrat.cb.Cb;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * Saving cosmetic blocks without stutter, ported from cosmetic-blocks (SaveScheduler.kt, ReplacementIO.kt): edits only
 * mark the config or the rooms as changed; once no edit has come for {@link #DELAY_MS} (or {@link #MAX_INTERVAL_MS} at
 * the latest), the main thread copies the data and a background thread writes it. A save asked for while one is being
 * written runs after it. Leaving the world, edit mode, switching configs and closing the game flush at once.
 */
final class CosmeticSaves {
    private CosmeticSaves() {}

    /** Quiet time after the last edit before a save. */
    private static final long DELAY_MS = 2000L;
    /** The longest a stream of edits goes unsaved. */
    private static final long MAX_INTERVAL_MS = 10000L;

    private static final ExecutorService EXECUTOR = Executors.newSingleThreadExecutor(runnable -> {
        Thread thread = new Thread(runnable, "cb-save");
        thread.setDaemon(true);
        return thread;
    });

    private static boolean needsSave;
    private static long lastEdit;
    private static long lastSave;
    private static volatile boolean inFlight;
    private static volatile boolean again;

    private static boolean needsRoomSave;
    private static long lastRoomEdit;
    private static long lastRoomSave;

    static void scheduleSave() {
        needsSave = true;
        lastEdit = System.currentTimeMillis();
    }

    static void scheduleRoomSave() {
        needsRoomSave = true;
        lastRoomEdit = System.currentTimeMillis();
    }

    /** Per tick: writes whatever is due. */
    static void tick() {
        long now = System.currentTimeMillis();
        if (needsSave && (now - lastEdit >= DELAY_MS || now - lastSave >= MAX_INTERVAL_MS)) save();
        if (needsRoomSave && (now - lastRoomEdit >= DELAY_MS || now - lastRoomSave >= MAX_INTERVAL_MS)) saveRoomsNow();
    }

    /** Writes the active config in the background now (or right after the save being written). */
    static void save() {
        if (inFlight) {
            again = true;
            return;
        }
        needsSave = false;
        lastSave = System.currentTimeMillis();
        Map<String, Map<String, String>> snapshot = ReplacementStore.snapshot();
        Path file = CosmeticFiles.configFile(ConfigSwitcher.active());
        inFlight = true;
        EXECUTOR.execute(() -> {
            try {
                CosmeticFiles.writeNested(file, snapshot);
            } catch (Exception e) {
                Cb.LOGGER.warn("Could not save cosmetic blocks to {}", file, e);
            } finally {
                inFlight = false;
                if (again) {
                    again = false;
                    // The copy must be taken on the main thread, so the tick loop saves again.
                    needsSave = true;
                    lastEdit = 0L;
                }
            }
        });
    }

    /** Writes the stored blocks to {@code file} and waits, before another config replaces them. */
    static void saveSync(Path file) {
        needsSave = false;
        lastSave = System.currentTimeMillis();
        try {
            CosmeticFiles.writeNested(file, ReplacementStore.snapshot());
        } catch (Exception e) {
            Cb.LOGGER.warn("Could not save cosmetic blocks to {}", file, e);
        }
    }

    static void saveRoomsNow() {
        needsRoomSave = false;
        lastRoomSave = System.currentTimeMillis();
        Map<String, Map<String, String>> snapshot = RoomStore.snapshot();
        EXECUTOR.execute(() -> {
            try {
                CosmeticFiles.writeNested(CosmeticFiles.ROOMS, snapshot);
            } catch (Exception e) {
                Cb.LOGGER.warn("Could not save cosmetic room blocks", e);
            }
        });
    }

    static void saveFavorites(List<String> favorites) {
        String text = String.join("\n", favorites);
        EXECUTOR.execute(() -> {
            try {
                CosmeticFiles.writeText(CosmeticFiles.FAVORITES, text);
            } catch (Exception e) {
                Cb.LOGGER.warn("Could not save cosmetic favourites", e);
            }
        });
    }

    /** Whatever is waiting, written now (in the background). */
    static void flush() {
        if (needsSave) save();
        if (needsRoomSave) saveRoomsNow();
    }

    /** Every pending save written, waiting for it: on game close, nothing may be lost. */
    static void flushAll() {
        awaitPending();
        flush();
        awaitPending();
    }

    /** Waits for every queued background write. */
    static void awaitPending() {
        try {
            EXECUTOR.submit(() -> {}).get();
        } catch (Exception e) {
            Cb.LOGGER.warn("Waiting for cosmetic saves failed", e);
        }
    }

    /** Forgets a pending save of the active config (it is being deleted). */
    static void dropPendingSave() {
        needsSave = false;
    }

    // ==================== Loading ====================

    /** Loads config {@code name}'s file into the store and rebuilds the caches. */
    static void loadFrom(Path file) {
        ReplacementStore.replacements.clear();
        Map<String, Map<String, String>> loaded = CosmeticFiles.readNested(file);
        if (loaded != null) ReplacementStore.replacements.putAll(loaded);
        else if (Files.exists(file)) Cb.LOGGER.warn("Could not load cosmetic blocks from {}", file);
        ReplacementCache.rebuild();
    }

    static void loadRooms() {
        Map<String, Map<String, String>> loaded = CosmeticFiles.readNested(CosmeticFiles.ROOMS);
        RoomStore.load(loaded == null ? Map.of() : loaded);
    }
}
