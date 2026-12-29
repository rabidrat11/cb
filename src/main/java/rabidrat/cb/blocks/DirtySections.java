package rabidrat.cb.blocks;

import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.core.SectionPos;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.LevelChunkSection;
import net.minecraft.world.level.chunk.status.ChunkStatus;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * Chunk sections to redraw after cosmetic edits, ported from cosmetic-blocks (cosmetic/DirtySections.kt). Marking
 * hundreds of sections at once (a config switch, entering a room) would rebuild them all in one frame, so they are
 * queued and a few are handed to the renderer each tick. Main thread only.
 */
final class DirtySections {
    private DirtySections() {}

    /** Sections handed to the renderer per tick. */
    private static final int PER_TICK = 16;

    private static final ArrayDeque<Long> pending = new ArrayDeque<>();
    private static final Set<Long> pendingSet = new HashSet<>();

    static void queue(Collection<Long> sections) {
        for (long section : sections) {
            if (pendingSet.add(section)) pending.addLast(section);
        }
    }

    /** {@link #queue}, the sections nearest to the player first. */
    private static void queueNearestFirst(Set<Long> sections) {
        SectionPos center = SectionPos.of(Minecraft.getInstance().gameRenderer.mainCamera().position());
        List<Long> sorted = new ArrayList<>(sections);
        sorted.sort(Comparator.comparingDouble(section -> center.distSqr(BlockPos.of(section))));
        queue(sorted);
    }

    /** Every section holding a block within one of a cosmetic block of the caches, queued. */
    static void markAllCached() {
        if (Minecraft.getInstance().level == null) return;
        Set<Long> sections = new HashSet<>();
        for (long packed : ReplacementCache.active.keySet()) {
            addAround(sections, BlockPos.getX(packed), BlockPos.getY(packed), BlockPos.getZ(packed));
        }
        queueNearestFirst(sections);
    }

    /** Every loaded section with water or lava in it, queued. */
    static void markFluids() {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) return;
        Set<Long> sections = new HashSet<>();
        SectionPos center = SectionPos.of(mc.gameRenderer.mainCamera().position());
        int radius = mc.options.getEffectiveRenderDistance() + 1;
        for (int cx = center.x() - radius; cx <= center.x() + radius; cx++) {
            for (int cz = center.z() - radius; cz <= center.z() + radius; cz++) {
                LevelChunk chunk = mc.level.getChunkSource().getChunk(cx, cz, ChunkStatus.FULL, false);
                if (chunk == null) continue;
                LevelChunkSection[] column = chunk.getSections();
                for (int i = 0; i < column.length; i++) {
                    if (column[i].hasFluid()) sections.add(BlockPos.asLong(cx, chunk.getSectionYFromSectionIndex(i), cz));
                }
            }
        }
        queueNearestFirst(sections);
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
        addAround(sections, pos.getX(), pos.getY(), pos.getZ());
        return sections;
    }

    /** Adds every section holding a block within one of a position: a block on an edge also shows or hides faces across it. */
    static void addAround(Set<Long> sections, int x, int y, int z) {
        for (int cx = (x - 1) >> 4; cx <= (x + 1) >> 4; cx++) {
            for (int cy = (y - 1) >> 4; cy <= (y + 1) >> 4; cy++) {
                for (int cz = (z - 1) >> 4; cz <= (z + 1) >> 4; cz++) sections.add(BlockPos.asLong(cx, cy, cz));
            }
        }
    }
}
