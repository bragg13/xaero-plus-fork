package xaeroplus.feature.waypoint;

import com.google.gson.Gson;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.Level;
import xaero.hud.minimap.waypoint.WaypointColor;
import xaero.hud.minimap.waypoint.set.WaypointSet;
import xaero.map.platform.Services;
import xaeroplus.Globals;
import xaeroplus.XaeroPlus;
import xaeroplus.feature.extensions.SyncedWaypoint;

import java.io.BufferedReader;
import java.nio.file.Files;
import java.nio.file.Path;

import static xaeroplus.feature.waypoint.WaypointAPI.getMinimapWorld;
import static xaeroplus.feature.waypoint.WaypointAPI.getOrCreateWaypointSetInWorld;

public class LandmarkManager {
    public static final String LANDMARKS_SET_ID = "xaeroplus_landmarks";
    private static final Gson gson = new Gson();
    private static volatile int lastLoadCount = 0;

    private static Path configDir() {
        return Services.PLATFORM.getConfigDir().resolve("xaeroplus-landmarks");
    }

    public static boolean loadById(int id) {
        try {
            Files.createDirectories(configDir());
        } catch (Exception ignored) {}
        Path file = configDir().resolve("landmarks" + id + ".json");
        return loadFromFile(file, Globals.getCurrentDimensionId());
    }

    public static boolean loadFromFile(Path file, ResourceKey<Level> dim) {
        try {
            if (!Files.exists(file)) return false;
            try (BufferedReader br = Files.newBufferedReader(file)) {
                JsonElement root = gson.fromJson(br, JsonElement.class);
                if (root == null || !root.isJsonArray()) return false;
                var world = getMinimapWorld(dim);
                if (world == null) return false;
                WaypointSet set = getOrCreateWaypointSetInWorld(world, LANDMARKS_SET_ID);
                set.clear();
                JsonArray arr = root.getAsJsonArray();
                int added = 0;
                for (JsonElement el : arr) {
                    if (!el.isJsonObject()) continue;
                    JsonObject o = el.getAsJsonObject();
                    int x = o.get("x").getAsInt();
                    int z = o.get("z").getAsInt();
                    String name = o.has("name") ? o.get("name").getAsString() : "Landmark";
                    String icon = o.has("icon") ? o.get("icon").getAsString() : null;
                    if (icon != null && !icon.isEmpty()) {
                        name = name + " [icon:" + icon.toLowerCase() + "]";
                    }
                    WaypointColor color = mapIconToColor(icon);
                    // Create as NON-TEMPORARY so they show up in the GUI list and persist
                    var wp = new SyncedWaypoint(x, 0, z, name, "L", color, xaero.hud.minimap.waypoint.WaypointPurpose.NORMAL, false, false);
                    set.add(wp);
                    added++;
                }
                lastLoadCount = added;
                // Make the set active so it shows in the Waypoints GUI immediately
                world.setCurrentWaypointSetId(LANDMARKS_SET_ID);
                return true;
            }
        } catch (Exception e) {
            XaeroPlus.LOGGER.error("Failed loading landmarks from {}", file, e);
            return false;
        }
    }

    private static WaypointColor mapIconToColor(String icon) {
        if (icon == null) return WaypointColor.WHITE;
        return switch (icon.toLowerCase()) {
            case "restaurant" -> WaypointColor.RED;
            case "cinema" -> WaypointColor.PURPLE;
            case "park" -> WaypointColor.GREEN;
            case "shop" -> WaypointColor.YELLOW;
            case "office" -> WaypointColor.GRAY;
            case "barber" -> WaypointColor.PURPLE;
            case "river" -> WaypointColor.BLUE;
            default -> WaypointColor.WHITE;
        };
    }

    public static void clear(ResourceKey<Level> dim) {
        try {
            var world = getMinimapWorld(dim);
            if (world == null) return;
            var set = world.getWaypointSet(LANDMARKS_SET_ID);
            if (set != null) set.clear();
        } catch (Exception e) {
            XaeroPlus.LOGGER.error("Failed clearing landmarks", e);
        }
    }

    public static int getLastLoadCount() {
        return lastLoadCount;
    }
}
