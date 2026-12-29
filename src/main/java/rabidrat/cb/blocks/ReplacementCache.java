package rabidrat.cb.blocks;

import rabidrat.cb.remap.RemapShapes;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.state.BlockState;
import org.jspecify.annotations.Nullable;

import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

/**
 * The resolved cosmetic blocks of the current dimension (and dungeon room), keyed by packed position, ported from
 * cosmetic-blocks (cosmetic/ReplacementCache.kt). The main thread writes them from the stored entries; the chunk
 * builders read them from their worker threads, so every map is concurrent and nothing here touches the client.
 *
 * <p>A stored entry is {@code [!]state[|shape=fence|wall|pane]}: {@code !} marks a phantom (a block placed in the air,
 * the only kind drawn where the world has air), and a shape draws the state's texture on a fence, wall or pane.
 */
final class ReplacementCache {
    private ReplacementCache() {}

    /** What each position is drawn as. For a shaped entry, the shape's state (an oak fence). */
    static final Map<Long, BlockState> active = new ConcurrentHashMap<>();
    static final Set<Long> phantoms = ConcurrentHashMap.newKeySet();
    /** Shaped entries: the texture drawn on the shape at each. */
    private static final Map<Long, BlockState> shapedTexture = new ConcurrentHashMap<>();

    /**
     * The cosmetic block at a position, or null. Where the world has air ({@code originalAir}) only a phantom counts,
     * so a block placed over a real one disappears with it. Any thread.
     */
    static @Nullable BlockState replacementAt(int x, int y, int z, boolean originalAir) {
        if (!CosmeticBlocks.drawing() || active.isEmpty()) return null;
        long key = BlockPos.asLong(x, y, z);
        if (originalAir && !phantoms.contains(key)) return null;
        return active.get(key);
    }

    static @Nullable BlockState replacementAt(BlockPos pos) {
        return replacementAt(pos.getX(), pos.getY(), pos.getZ(), false);
    }

    /** Whether the entry at {@code packed} has an explicit shape; its texture is then {@link #shapedTextureAt}. */
    static boolean isShaped(long packed) {
        return !shapedTexture.isEmpty() && shapedTexture.containsKey(packed);
    }

    /** The texture drawn on a shaped entry's fence, wall or pane, or null. Any thread. */
    static @Nullable BlockState shapedTextureAt(int x, int y, int z) {
        if (!CosmeticBlocks.drawing() || shapedTexture.isEmpty()) return null;
        return shapedTexture.get(BlockPos.asLong(x, y, z));
    }

    static boolean hasShaped() {
        return !shapedTexture.isEmpty();
    }

    static boolean hasActive() {
        return !active.isEmpty();
    }

    /** Whether a horizontal neighbour has a cosmetic block, so a real fence there may have to join it. Any thread. */
    static boolean hasAdjacent(int x, int y, int z) {
        return active.containsKey(BlockPos.asLong(x - 1, y, z)) || active.containsKey(BlockPos.asLong(x + 1, y, z))
            || active.containsKey(BlockPos.asLong(x, y, z - 1)) || active.containsKey(BlockPos.asLong(x, y, z + 1));
    }

    /**
     * Every map at one position from a stored entry. The one place stored entries become cache state (single edits,
     * region operations, undo and room entries all come through here), so nothing stale survives an overwrite.
     */
    static void applyEntry(int x, int y, int z, String raw) {
        boolean phantom = raw.startsWith("!");
        String clean = phantom ? raw.substring(1) : raw;
        int shapeAt = clean.indexOf("|shape=");
        if (shapeAt >= 0) {
            BlockState shape = BlockStateCodec.shapeState(clean.substring(shapeAt + "|shape=".length()));
            BlockState texture = BlockStateCodec.resolve(clean.substring(0, shapeAt));
            if (shape != null && texture != null) {
                applyShaped(BlockPos.asLong(x, y, z), shape, texture, phantom);
                return;
            }
        } else {
            BlockState state = BlockStateCodec.resolve(clean);
            if (state != null) {
                applyState(x, y, z, state, phantom);
                return;
            }
        }
        clear(x, y, z);
    }

    /** A plain (unshaped) cosmetic {@code state} at a position, in place of whatever was there. */
    static void applyState(int x, int y, int z, BlockState state, boolean phantom) {
        long packed = BlockPos.asLong(x, y, z);
        active.put(packed, state);
        shapedTexture.remove(packed);
        RemapShapes.forget(packed);
        setPhantom(packed, phantom);
    }

    static void applyShaped(long packed, BlockState shape, BlockState texture, boolean phantom) {
        active.put(packed, shape);
        shapedTexture.put(packed, texture);
        RemapShapes.forget(packed);
        setPhantom(packed, phantom);
    }

    private static void setPhantom(long packed, boolean phantom) {
        if (phantom) phantoms.add(packed);
        else phantoms.remove(packed);
    }

    static void clear(int x, int y, int z) {
        long packed = BlockPos.asLong(x, y, z);
        active.remove(packed);
        phantoms.remove(packed);
        shapedTexture.remove(packed);
        RemapShapes.forget(packed);
    }

    /** Drops what the chunk builders recorded about how to draw each cosmetic position, before they are redrawn. */
    static void forgetShapes() {
        for (long packed : active.keySet()) RemapShapes.forget(packed);
    }

    /** Rebuilds every map from the stored entries of the current dimension, then the current room's. Main thread. */
    static void rebuild() {
        forgetShapes();
        active.clear();
        phantoms.clear();
        shapedTexture.clear();
        Map<String, String> entries = ReplacementStore.currentDimensionEntries();
        if (entries != null) {
            for (Map.Entry<String, String> entry : entries.entrySet()) {
                int[] xyz = ReplacementStore.parseKey(entry.getKey());
                if (xyz != null) applyEntry(xyz[0], xyz[1], xyz[2], entry.getValue());
            }
        }
        RoomStore.refreshCachedRoom();
    }
}
