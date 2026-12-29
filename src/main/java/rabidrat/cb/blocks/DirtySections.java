package rabidrat.cb.blocks;

import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;

import java.util.ArrayDeque;
import java.util.Collection;
import java.util.HashSet;
import java.util.Set;

/**
 * Chunk sections to redraw after cosmetic edits, ported from cosmetic-blocks (cosmetic/DirtySections.kt). Marking
 * hundreds of sections at once (a config switch, entering a room) would rebuild them all in one frame, so they are
 * queued and a few are handed to the renderer each tick. Main thread only.
 */
final class DirtySections {
    private DirtySections() {}

    /** Sections handed to the renderer per tick. */
    private static final int PER_TICK = 4;

    private static final ArrayDeque<Long> pending = new ArrayDeque<>();
    private static final Set<Long> pendingSet = new HashSet<>();

    static long sectionKey(int x, int y, int z) {
        return BlockPos.asLong(x >> 4, y >> 4, z >> 4);
    }

    static void queue(Collection<Long> sections) {
        for (long section : sections) {
            if (pendingSet.add(section)) pending.addLast(section);
        }
    }

    /** Every section holding a cosmetic block of the caches, queued. */
    static void markAllCached() {
        if (Minecraft.getInstance().level == null) return;
        Set<Long> sections = new HashSet<>();
        for (long packed : ReplacementCache.active.keySet()) {
            sections.add(sectionKey(BlockPos.getX(packed), BlockPos.getY(packed), BlockPos.getZ(packed)));
        }
        queue(sections);
    }

    /** Hands a few queued sections to the renderer. Per tick. */
    static void drain() {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) {
            pending.clear();
            pendingSet.clear();
            return;
        }
        for (int i = 0; i < PER_TICK && !pending.isEmpty(); i++) {
            long section = pending.removeFirst();
            pendingSet.remove(section);
            mc.levelExtractor.setSectionDirty(BlockPos.getX(section), BlockPos.getY(section), BlockPos.getZ(section));
        }
    }

    /** The sections of a box, with a block of skirt so neighbouring sections re-cull against it. */
    static void markBox(int minX, int minY, int minZ, int maxX, int maxY, int maxZ) {
        if (Minecraft.getInstance().level == null) return;
        Set<Long> sections = new HashSet<>();
        for (int cx = (minX - 1) >> 4; cx <= (maxX + 1) >> 4; cx++) {
            for (int cy = (minY - 1) >> 4; cy <= (maxY + 1) >> 4; cy++) {
                for (int cz = (minZ - 1) >> 4; cz <= (maxZ + 1) >> 4; cz++) sections.add(BlockPos.asLong(cx, cy, cz));
            }
        }
        queue(sections);
    }

    /** Every section holding a block within one of {@code pos}, as vanilla's own block update marks them, queued. */
    static void markDirty(BlockPos pos) {
        if (Minecraft.getInstance().level == null) return;
        queue(around(pos));
    }

    /** As {@link #markDirty}, redrawn at once: a single removal should vanish on the click. */
    static void markDirtyNow(BlockPos pos) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) return;
        for (long section : around(pos)) {
            mc.levelExtractor.setSectionDirty(BlockPos.getX(section), BlockPos.getY(section), BlockPos.getZ(section));
        }
    }

    private static Set<Long> around(BlockPos pos) {
        Set<Long> sections = new HashSet<>(8);
        for (int dx = -1; dx <= 1; dx++) {
            for (int dy = -1; dy <= 1; dy++) {
                for (int dz = -1; dz <= 1; dz++) sections.add(sectionKey(pos.getX() + dx, pos.getY() + dy, pos.getZ() + dz));
            }
        }
        return sections;
    }
}
