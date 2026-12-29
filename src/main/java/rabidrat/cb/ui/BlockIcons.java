package rabidrat.cb.ui;

import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.LiquidBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.Fluids;
import rabidrat.cb.remap.GlobalRemap;
import rabidrat.cb.ui.kit.Canvas;
import rabidrat.cb.ui.kit.Icon;
import rabidrat.cb.ui.kit.Palette;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/** What the menu shows for a block id (with or without {@code [properties]}): its picture, its name, and finding it. */
final class BlockIcons {
    private BlockIcons() {}

    /** A block as the search looks at it: its id, and its id and shown name in lower case. */
    private record Entry(String id, String path, String name) {}

    private static final int PLAIN_WATER = 0xFF3F76E4;

    /** The item of every block asked for so far; empty for a block without one. */
    private static final Map<Block, ItemStack> items = new HashMap<>();
    /** Every block, in the game's own order, which keeps kinds together. Names are in the language they were made in. */
    private static List<Entry> entries = List.of();
    private static String language = "";

    /** Draws the block about {@code size} pixels big, centred on a point: as its item, or its texture when it has none. */
    static void draw(Canvas canvas, String id, float centreX, float centreY, float size) {
        BlockState state = GlobalRemap.resolveState(id);
        if (state == null) {
            Icon.CROSS.draw(canvas, centreX, centreY, size * 0.6f, Palette.DANGER);
            return;
        }
        ItemStack item = itemsAreReady() ? items.computeIfAbsent(state.getBlock(), block -> new ItemStack(block.asItem())) : ItemStack.EMPTY;
        if (!item.isEmpty()) {
            canvas.item(item, centreX, centreY, size);
            return;
        }
        TextureAtlasSprite sprite = Minecraft.getInstance().getModelManager().getBlockStateModelSet().getParticleMaterial(state).sprite();
        boolean water = state.getBlock() instanceof LiquidBlock && state.getFluidState().is(Fluids.WATER);
        canvas.sprite(sprite, water ? PLAIN_WATER : 0xFFFFFFFF, centreX, centreY, size * 0.8f);
    }

    /** Whether items can be drawn: the game gives them what they need when a world is first joined, not before. */
    static boolean itemsAreReady() {
        return Items.STONE.builtInRegistryHolder().areComponentsBound();
    }

    /** The block's name in the player's language, with the properties the id asks for: "Oak Log, axis x". */
    static String name(String id) {
        BlockState state = GlobalRemap.resolveState(id);
        if (state == null) return shortId(id);
        String name = state.getBlock().getName().getString();
        int bracket = id.indexOf('[');
        if (bracket < 0) return name;
        String properties = id.substring(bracket + 1).replace("]", "").replace('=', ' ').replace(",", ", ").replace('_', ' ');
        return properties.isBlank() ? name : name + ", " + properties;
    }

    /** The id as players type it, without {@code minecraft:}. */
    static String shortId(String id) {
        return id.startsWith("minecraft:") ? id.substring("minecraft:".length()) : id;
    }

    /**
     * The blocks whose id or name has every word of {@code query}, those that start with it first. An empty query finds
     * every block.
     */
    static List<String> search(String query) {
        String selected = Minecraft.getInstance().getLanguageManager().getSelected();
        if (entries.isEmpty() || !selected.equals(language)) {
            language = selected;
            entries = readAll();
        }
        String text = query.strip().toLowerCase(Locale.ROOT);
        int bracket = text.indexOf('[');
        if (bracket >= 0) text = text.substring(0, bracket);
        if (text.startsWith("minecraft:")) text = text.substring("minecraft:".length());
        String[] words = text.replace('_', ' ').split(" +");
        String start = text.replace(' ', '_');
        List<Entry> found = new ArrayList<>();
        for (Entry entry : entries) {
            boolean all = true;
            for (String word : words) all &= entry.path.contains(word) || entry.name.contains(word);
            if (all) found.add(entry);
        }
        if (!start.isEmpty()) found.sort(Comparator.comparingInt(entry -> rank(entry, start)));
        return found.stream().map(Entry::id).toList();
    }

    /** 0 for the block asked for by its whole id, 1 for one that starts with it, 2 for the rest. */
    private static int rank(Entry entry, String start) {
        if (entry.path.equals(start)) return 0;
        return entry.path.startsWith(start) || entry.name.startsWith(start.replace('_', ' ')) ? 1 : 2;
    }

    private static List<Entry> readAll() {
        List<Entry> all = new ArrayList<>();
        for (Block block : BuiltInRegistries.BLOCK) {
            if (block.defaultBlockState().isAir()) continue;
            String id = BuiltInRegistries.BLOCK.getKey(block).toString();
            all.add(new Entry(id, shortId(id), block.getName().getString().toLowerCase(Locale.ROOT)));
        }
        return List.copyOf(all);
    }
}
