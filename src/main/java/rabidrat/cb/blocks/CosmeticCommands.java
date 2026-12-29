package rabidrat.cb.blocks;

import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.brigadier.suggestion.SuggestionProvider;
import rabidrat.cb.Cb;
import rabidrat.cb.remap.GlobalRemap;
import rabidrat.cb.ui.BlockSelectorScreen;
import rabidrat.cb.ui.CbScreen;
import rabidrat.cb.util.ChatUtil;
import net.fabricmc.fabric.api.client.command.v2.ClientCommands;
import net.fabricmc.fabric.api.client.command.v2.FabricClientCommandSource;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.commands.SharedSuggestionProvider;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.Property;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;

import org.jspecify.annotations.Nullable;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;
import java.util.function.Supplier;

/**
 * {@code /cb ...}: the menu by itself, and every Cosmetic Blocks tool as a command. Ported from cosmetic-blocks
 * (command/CbCommand.kt, with the {@code remove x y z}, {@code clearall}, {@code shape} and {@code room} commands of
 * its CliEngine).
 */
public final class CosmeticCommands {
    private CosmeticCommands() {}

    private static final SuggestionProvider<FabricClientCommandSource> BLOCKS = (context, builder) -> {
        // Greedy arguments: suggest for the last word only, keeping the words before it.
        String remaining = builder.getRemaining();
        int space = remaining.lastIndexOf(' ');
        var last = builder.createOffset(builder.getStart() + space + 1);
        List<String> ids = new ArrayList<>();
        for (String id : GlobalRemap.allBlockIds()) {
            ids.add(id);
            if (id.startsWith("minecraft:")) ids.add(id.substring("minecraft:".length()));
        }
        return SharedSuggestionProvider.suggest(ids, last);
    };
    private static final SuggestionProvider<FabricClientCommandSource> CONFIGS =
        (context, builder) -> SharedSuggestionProvider.suggest(ConfigSwitcher.list(), builder);
    private static final SuggestionProvider<FabricClientCommandSource> FAVORITES =
        (context, builder) -> SharedSuggestionProvider.suggest(Favorites.all(), builder);
    private static final SuggestionProvider<FabricClientCommandSource> PROPERTIES = (context, builder) -> {
        BlockState state = BlockStateCodec.resolve(EditMode.brush());
        List<String> names = new ArrayList<>();
        if (state != null) for (Property<?> property : state.getProperties()) names.add(property.getName());
        return SharedSuggestionProvider.suggest(names, builder);
    };
    private static final SuggestionProvider<FabricClientCommandSource> VALUES = (context, builder) -> {
        BlockState state = BlockStateCodec.resolve(EditMode.brush());
        List<String> values = new ArrayList<>();
        Property<?> property = state == null ? null : state.getBlock().getStateDefinition().getProperty(StringArgumentType.getString(context, "property"));
        if (property != null) values.addAll(List.of(EditMode.valueNames(property).split(", ")));
        return SharedSuggestionProvider.suggest(values, builder);
    };

    public static LiteralArgumentBuilder<FabricClientCommandSource> command() {
        return ClientCommands.literal("cb")
            .executes(context -> open(CbScreen::new))
            .then(ClientCommands.literal("status").executes(context -> status()))
            .then(ClientCommands.literal("gui").executes(context -> open(() -> new BlockSelectorScreen(null))))
            .then(run("em", EditMode::toggle))
            .then(run("we", WorldEditMode::toggle))
            .then(run("ruler", Ruler::toggle))
            .then(run("placemode", CosmeticBlocks::togglePlaceMode))
            .then(run("fillmode", EditMode::toggleFillMode))
            .then(run("freecam", Freecam::toggle))
            .then(text("block", "block", BLOCKS, EditMode::setBrush))
            .then(ClientCommands.literal("remove").executes(context -> say(WorldEditMode.remove(null)))
                .then(ClientCommands.argument("what", StringArgumentType.greedyString()).suggests(BLOCKS)
                    .executes(context -> remove(StringArgumentType.getString(context, "what").trim()))))
            .then(run("clear", () -> ChatUtil.send("cleared " + ReplacementStore.clearDimension() + " cosmetic blocks")))
            .then(run("clearall", () -> ChatUtil.send("cleared " + ReplacementStore.clearAll() + " cosmetic blocks in every dimension")))
            .then(run("list", CosmeticCommands::list))
            .then(run("save", () -> {
                CosmeticSaves.save();
                CosmeticSaves.saveRoomsNow();
                ChatUtil.send("cosmetic blocks saved");
            }))
            .then(run("reload", () -> {
                ConfigSwitcher.reload();
                ChatUtil.send("cosmetic blocks reloaded (" + ReplacementStore.count() + " here)");
            }))
            .then(text("create", "name", null, name -> ChatUtil.send(ConfigSwitcher.create(name) ? "config '" + name + "' created"
                : "can't create '" + name + "': it exists or the name isn't usable")))
            .then(word("load", CONFIGS, name -> ChatUtil.send(ConfigSwitcher.load(name) ? "config '" + name + "' loaded (" + ReplacementStore.count() + " here)"
                : "no config '" + name + "'")))
            .then(word("delete", CONFIGS, name -> ChatUtil.send(ConfigSwitcher.delete(name) ? "config '" + name + "' deleted"
                : "can't delete '" + name + "'" + (name.equals("default") ? ": default stays" : ""))))
            .then(run("configs", () -> ChatUtil.send("configs: " + String.join(", ", ConfigSwitcher.list()) + " (in use: " + ConfigSwitcher.active() + ")")))
            .then(corner("pos1", WorldEditMode::setPos1))
            .then(corner("pos2", WorldEditMode::setPos2))
            .then(run("sel", () -> ChatUtil.send(WorldEditMode.selectionInfo())))
            .then(run("clearselection", WorldEditMode::clearSelection))
            .then(text("fill", "blocks", BLOCKS, specs -> ChatUtil.send(WorldEditMode.fill(specs))))
            .then(text("replace", "blocks", BLOCKS, CosmeticCommands::replace))
            .then(run("undo", () -> ChatUtil.send(WorldEditMode.undo())))
            .then(run("copy", () -> ChatUtil.send(WorldEditMode.copy())))
            .then(run("paste", () -> ChatUtil.send(WorldEditMode.paste())))
            .then(ClientCommands.literal("fav").executes(context -> favorites())
                .then(ClientCommands.literal("add").executes(context -> addFavorite(EditMode.brush()))
                    .then(ClientCommands.argument("block", StringArgumentType.greedyString()).suggests(BLOCKS)
                        .executes(context -> addFavorite(StringArgumentType.getString(context, "block").trim()))))
                .then(ClientCommands.literal("remove").then(ClientCommands.argument("block", StringArgumentType.greedyString()).suggests(FAVORITES)
                    .executes(context -> say(Favorites.remove(StringArgumentType.getString(context, "block").trim()) ? "removed from favourites" : "not a favourite"))))
                .then(ClientCommands.literal("list").executes(context -> favorites())))
            .then(run("backup", () -> ChatUtil.send(CosmeticFiles.backup())))
            .then(run("props", EditMode::listProperties))
            .then(ClientCommands.literal("state").then(ClientCommands.argument("property", StringArgumentType.string()).suggests(PROPERTIES)
                .then(ClientCommands.argument("value", StringArgumentType.string()).suggests(VALUES)
                    .executes(context -> {
                        EditMode.setProperty(StringArgumentType.getString(context, "property"), StringArgumentType.getString(context, "value"));
                        return 1;
                    }))))
            .then(ClientCommands.literal("shape").executes(context -> say("shape: " + (EditMode.currentShape() == null ? "none" : EditMode.currentShape())))
                .then(ClientCommands.argument("shape", StringArgumentType.word())
                    .suggests((context, builder) -> SharedSuggestionProvider.suggest(List.of("none", "fence", "wall", "pane"), builder))
                    .executes(context -> shape(StringArgumentType.getString(context, "shape")))))
            .then(ClientCommands.literal("room").executes(context -> {
                    roomInfo();
                    return 1;
                })
                .then(run("info", CosmeticCommands::roomInfo))
                .then(run("list", CosmeticCommands::roomList))
                .then(run("scan", () -> {
                    RoomStore.tick();
                    roomInfo();
                }))
                .then(ClientCommands.literal("clear").executes(context -> clearRoom(null))
                    .then(ClientCommands.argument("room", StringArgumentType.greedyString())
                        .suggests((context, builder) -> SharedSuggestionProvider.suggest(RoomStore.roomNames(), builder))
                        .executes(context -> clearRoom(StringArgumentType.getString(context, "room")))))
                .then(run("clearall", () -> ChatUtil.send("cleared " + RoomStore.clearAllRooms() + " room blocks"))))
            .then(run("importcb", () -> ChatUtil.send(importCb())));
    }

    // ==================== Builders ====================

    private interface Action {
        void run();
    }

    private static LiteralArgumentBuilder<FabricClientCommandSource> run(String name, Action action) {
        return ClientCommands.literal(name).executes(context -> {
            CosmeticBlocks.ensureLoaded();
            action.run();
            return 1;
        });
    }

    private static LiteralArgumentBuilder<FabricClientCommandSource> text(String name, String argument,
                                                                          @Nullable SuggestionProvider<FabricClientCommandSource> suggestions, Consumer<String> action) {
        var arg = ClientCommands.argument(argument, StringArgumentType.greedyString());
        if (suggestions != null) arg.suggests(suggestions);
        return ClientCommands.literal(name).then(arg.executes(context -> {
            CosmeticBlocks.ensureLoaded();
            action.accept(StringArgumentType.getString(context, argument).trim());
            return 1;
        }));
    }

    private static LiteralArgumentBuilder<FabricClientCommandSource> word(String name, SuggestionProvider<FabricClientCommandSource> suggestions,
                                                                          Consumer<String> action) {
        return text(name, "name", suggestions, action);
    }

    /** {@code pos1} at the block looked at, or {@code pos1 x y z}. */
    private static LiteralArgumentBuilder<FabricClientCommandSource> corner(String name, Consumer<BlockPos> set) {
        return ClientCommands.literal(name)
            .executes(context -> {
                if (Minecraft.getInstance().hitResult instanceof BlockHitResult hit && hit.getType() == HitResult.Type.BLOCK) set.accept(hit.getBlockPos());
                else ChatUtil.send("look at a block, or /cb " + name + " <x> <y> <z>");
                return 1;
            })
            .then(ClientCommands.argument("coords", StringArgumentType.greedyString()).executes(context -> {
                BlockPos pos = parsePos(StringArgumentType.getString(context, "coords"));
                if (pos != null) set.accept(pos);
                else ChatUtil.send("usage: /cb " + name + " <x> <y> <z>");
                return 1;
            }));
    }

    private static @Nullable BlockPos parsePos(String text) {
        String[] parts = text.trim().split("\\s+");
        if (parts.length != 3) return null;
        try {
            return new BlockPos(Integer.parseInt(parts[0]), Integer.parseInt(parts[1]), Integer.parseInt(parts[2]));
        } catch (NumberFormatException e) {
            return null;
        }
    }

    /** Opens a screen once the chat this was typed in has closed, or that would close the screen instead. */
    private static int open(Supplier<Screen> screen) {
        Minecraft client = Minecraft.getInstance();
        client.schedule(() -> client.setScreenAndShow(screen.get()));
        return 1;
    }

    private static int say(String text) {
        ChatUtil.send(text);
        return 1;
    }

    // ==================== Commands ====================

    private static int status() {
        CosmeticBlocks.ensureLoaded();
        CosmeticBlocksSettings settings = CosmeticBlocksSettings.INSTANCE;
        ChatUtil.send("cosmetic blocks " + (settings.isEnabled() ? "on" : "off") + ", config '" + ConfigSwitcher.active() + "', "
            + ReplacementStore.count() + " here, brush " + EditMode.shortName(EditMode.brush())
            + (EditMode.editing() ? ", edit mode on" : "") + (WorldEditMode.active() ? ", world edit on" : ""));
        ChatUtil.send("/cb em | we | ruler | freecam | block <id> | fill | replace | remove | copy | paste | undo | load <config> | fav | room");
        return 1;
    }

    /** {@code remove x y z} takes away one position; {@code remove <block>} those blocks in the selection. */
    private static int remove(String what) {
        CosmeticBlocks.ensureLoaded();
        BlockPos pos = parsePos(what);
        if (pos == null) return say(WorldEditMode.remove(what));
        return say(ReplacementStore.remove(pos) ? "removed at " + pos.getX() + "," + pos.getY() + "," + pos.getZ() : "no cosmetic block there");
    }

    private static void replace(String args) {
        String[] parts = args.split("\\s+", 2);
        if (parts.length < 2) ChatUtil.send("usage: /cb replace <from> <to> [to:weight ...]");
        else ChatUtil.send(WorldEditMode.replace(parts[0], parts[1]));
    }

    private static void list() {
        List<String> list = ReplacementStore.list();
        if (list.isEmpty()) {
            ChatUtil.send("no cosmetic blocks here");
            return;
        }
        ChatUtil.send("cosmetic blocks (" + list.size() + "):");
        for (String line : list.subList(0, Math.min(20, list.size()))) ChatUtil.send("  " + line);
        if (list.size() > 20) ChatUtil.send("  ... and " + (list.size() - 20) + " more");
    }

    private static int favorites() {
        CosmeticBlocks.ensureLoaded();
        List<String> all = Favorites.all();
        return say(all.isEmpty() ? "no favourites yet: /cb fav add <block>"
            : "favourites: " + String.join(", ", all.stream().map(EditMode::shortName).toList()));
    }

    private static int addFavorite(String block) {
        CosmeticBlocks.ensureLoaded();
        return say(Favorites.add(block) ? "added " + EditMode.shortName(BlockStateCodec.normalizeId(block)) + " to favourites"
            : "already a favourite, or not a block");
    }

    private static int shape(String shape) {
        if (shape.equals("none")) {
            EditMode.setShape(null);
            return say("shape: none");
        }
        if (BlockStateCodec.shapeState(shape) == null) return say("shape is none, fence, wall or pane");
        EditMode.setShape(shape);
        return say("shape: " + shape + " (new blocks are drawn as a " + shape + " with the brush's texture)");
    }

    private static void roomInfo() {
        RoomStore.ActiveRoom room = RoomStore.scanned();
        if (!CosmeticBlocks.inDungeon()) ChatUtil.send("not in a dungeon");
        else if (room == null) ChatUtil.send("no room scanned yet");
        else ChatUtil.send("room " + room.name() + " (" + room.rotation() + ", corner " + room.corner().getX() + "," + room.corner().getZ() + "): "
            + RoomStore.blockCount(room.name()) + " blocks" + (RoomStore.current() == null ? " (Save by dungeon room is off)" : ""));
    }

    private static void roomList() {
        List<String> names = RoomStore.roomNames();
        if (names.isEmpty()) {
            ChatUtil.send("no room blocks saved");
            return;
        }
        for (String name : names) ChatUtil.send("  " + name + ": " + RoomStore.blockCount(name));
    }

    private static int clearRoom(@Nullable String name) {
        CosmeticBlocks.ensureLoaded();
        String room = name;
        if (room == null) {
            RoomStore.ActiveRoom scanned = RoomStore.scanned();
            if (scanned == null) return say("no room scanned: /cb room clear <room>");
            room = scanned.name();
        }
        return say("cleared " + RoomStore.clearRoom(room) + " blocks of " + room);
    }

    /** Takes over what the cosmetic-blocks mod saved, and says what it found. */
    public static String importCb() {
        CosmeticBlocks.ensureLoaded();
        List<String> favorites = Favorites.mutable();
        var rooms = RoomStore.roomBlocks;
        try {
            CosmeticFiles.Imported imported = CosmeticFiles.importFromCb(rooms, favorites);
            if (imported == null) {
                return "no cosmetic-blocks saves in config/cb of this game folder";
            }
            Favorites.save();
            RoomStore.resolveAll();
            RoomStore.refreshCachedRoom();
            CosmeticSaves.saveRoomsNow();
            return "imported " + imported.configs() + " configs (" + imported.skippedConfigs() + " already here kept), "
                + imported.rooms() + " rooms and " + imported.favorites() + " favourites from cosmetic-blocks";
        } catch (IOException e) {
            Cb.LOGGER.warn("Could not import cosmetic-blocks' saves", e);
            return "import failed: " + e.getMessage();
        }
    }
}
