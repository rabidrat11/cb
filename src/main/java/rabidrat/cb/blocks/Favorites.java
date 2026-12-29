package rabidrat.cb.blocks;

import java.util.ArrayList;
import java.util.List;

/**
 * Favourite brush blocks, for the block selector's strip and the block wheel, ported from cosmetic-blocks
 * (cosmetic/Favorites.kt). Kept in {@code favorites.txt}, one id a line. Main thread only.
 */
public final class Favorites {
    private Favorites() {}

    private static final List<String> favorites = new ArrayList<>();

    static void load() {
        favorites.clear();
        favorites.addAll(CosmeticFiles.readLines(CosmeticFiles.FAVORITES));
    }

    /** The list itself, for an import to add to; {@link #save} it after. */
    static List<String> mutable() {
        return favorites;
    }

    static void save() {
        CosmeticSaves.saveFavorites(List.copyOf(favorites));
    }

    public static List<String> all() {
        return List.copyOf(favorites);
    }

    /** Adds a block; false when it doesn't exist or is a favourite already. */
    public static boolean add(String blockId) {
        String id = BlockStateCodec.normalizeId(blockId);
        if (BlockStateCodec.resolve(id) == null || favorites.contains(id)) return false;
        favorites.add(id);
        save();
        return true;
    }

    public static boolean remove(String blockId) {
        boolean removed = favorites.remove(BlockStateCodec.normalizeId(blockId));
        if (removed) save();
        return removed;
    }

    public static boolean contains(String blockId) {
        return favorites.contains(BlockStateCodec.normalizeId(blockId));
    }

    /** Adds it, or takes it out when it is one already. */
    public static void toggle(String blockId) {
        if (contains(blockId)) remove(blockId);
        else add(blockId);
    }
}
