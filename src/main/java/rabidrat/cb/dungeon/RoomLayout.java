package rabidrat.cb.dungeon;

import com.google.gson.Gson;
import com.google.gson.reflect.TypeToken;
import org.jspecify.annotations.Nullable;
import rabidrat.cb.Cb;

import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * One room the dungeon builder can use, from {@code assets/cb/dungeon_rooms.json}: its name, its shape and the
 * signatures of the block columns in the middle of its tiles, which {@link RoomFinder} knows it by. The list is from
 * dtMap and Odin (BSD-3-Clause, see THIRD-PARTY.md).
 */
record RoomLayout(String name, String shape, int[] cores) {
    private static @Nullable Map<Integer, RoomLayout> byCore;

    /** The layout with a tile whose middle column has this signature, or null. */
    static @Nullable RoomLayout of(int core) {
        Map<Integer, RoomLayout> known = byCore;
        if (known == null) byCore = known = load();
        return known.get(core);
    }

    private static Map<Integer, RoomLayout> load() {
        Map<Integer, RoomLayout> known = new HashMap<>();
        try (InputStream file = RoomLayout.class.getResourceAsStream("/assets/cb/dungeon_rooms.json")) {
            if (file == null) throw new IllegalStateException("dungeon_rooms.json is not in the jar");
            List<RoomLayout> all = new Gson().fromJson(new InputStreamReader(file, StandardCharsets.UTF_8), new TypeToken<List<RoomLayout>>() {}.getType());
            for (RoomLayout layout : all) {
                for (int core : layout.cores()) known.put(core, layout);
            }
        } catch (Exception e) {
            Cb.LOGGER.error("Could not read the dungeon rooms: blocks won't be saved by room", e);
        }
        return known;
    }

    /** How many tiles it has; 0 when that isn't known. */
    int tileCount() {
        return switch (shape) {
            case "1x1" -> 1;
            case "1x2" -> 2;
            case "1x3", "L" -> 3;
            case "1x4", "2x2" -> 4;
            default -> 0;
        };
    }

    boolean isL() {
        return shape.equals("L");
    }
}
