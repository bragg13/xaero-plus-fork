package xaeroplus.feature.pathtasks;

import java.util.*;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.toasts.SystemToast;
import net.minecraft.client.gui.components.toasts.SystemToast.SystemToastIds;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.scores.Objective;
import net.minecraft.world.scores.Score;
import net.minecraft.world.scores.Scoreboard;
import xaero.common.minimap.waypoints.Waypoint;
import xaero.hud.minimap.waypoint.WaypointColor;
import xaero.hud.minimap.waypoint.set.WaypointSet;
import xaeroplus.XaeroPlus;
import xaeroplus.event.ClientTickEvent;
import xaeroplus.feature.waypoint.WaypointAPI;
import xaeroplus.mixin.client.AccessorWaypointSet;
import xaeroplus.module.impl.TickTaskExecutor;

/**
 * Client-side proximity triggers for path tasks with two modes:
 * - TBT: shows actionbar messages
 * - LF: animates waypoints by name (same effect as the /wpanimate command)
 */
public final class PathTasks {

    public enum Mode {
        LF,
        TBT,
    }

    private static Mode currentMode = Mode.TBT; // default

    // task -> list of points for TBT (actionbar messages)
    private static final Map<Integer, List<TbtPoint>> TBT_POINTS = new HashMap<>();
    // task -> list of points for LF (waypoint animation by name)
    private static final Map<Integer, List<LfPoint>> LF_POINTS = new HashMap<>();

    // triggered keys to ensure once-only messages, e.g. "1:tbt:loc3"
    private static final Set<String> triggered = new HashSet<>();

    private record TbtPoint(double x, double y, double z, String msg) {}

    private record LfPoint(double x, double y, double z, String wpName) {}

    public static void initialize() {
        loadTask1Data();

        // Register tick listener
        XaeroPlus.EVENT_BUS.registerConsumer(e -> onClientTick(), ClientTickEvent.Pre.class);
    }

    public static void setMode(Mode mode) {
        currentMode = mode;
        // optional feedback
        var mc = Minecraft.getInstance();
        if (mc != null && mc.player != null) {
            mc.player.displayClientMessage(Component.literal("Path mode set to " + mode), true);
        }
    }

    public static Mode getMode() {
        return currentMode;
    }

    public static void reset() {
        triggered.clear();
    }

    private static void onClientTick() {
        final Minecraft mc = Minecraft.getInstance();
        final Player player = mc != null ? mc.player : null;
        if (player == null) return;

        // Sync from scoreboard if present
        // syncSettingsFromScoreboard(player);

        final int taskId = 1;
        if (currentMode == Mode.TBT) {
            List<TbtPoint> pts = TBT_POINTS.get(taskId);
            if (pts == null) return;
            for (int i = 0; i < pts.size(); i++) {
                String key = taskId + ":tbt:loc" + (i + 1);
                if (triggered.contains(key)) continue;
                TbtPoint p = pts.get(i);
                if (isWithin(player.getX(), player.getY(), player.getZ(), p.x(), p.y(), p.z(), 3.0001)) {
                    // actionbar message
                    // player.displayClientMessage(Component.literal(p.msg()), true);
                    mc.getToasts().addToast(new SystemToast(SystemToast.SystemToastIds.NARRATOR_TOGGLE, Component.literal("path"), Component.literal(p.msg())));
                    triggered.add(key);
                }
            }
        }
    }

    private static boolean isWithin(double px, double py, double pz, double x, double y, double z, double radius) {
        double dx = px - x;
        double dy = py - y;
        double dz = pz - z;
        return (dx * dx + dy * dy + dz * dz) <= radius * radius;
    }

    private static void loadTask1Data() {
        TBT_POINTS.put(
            1,
            List.of(
                // task 0
                new TbtPoint(58, 63, -100, "turn ➡"),
                new TbtPoint(84, 63, -122, "turn ⬅"),
                // task 1
                new TbtPoint(282, 71, 827, "turn ➡, then ⬅"),
                new TbtPoint(293, 70, 796, "continue ⬆, then ➡"),
                new TbtPoint(320, 67, 754, "continue ↗, then ⬅"),
                new TbtPoint(350, 66, 745, "turn ➡"),
                // task 2
                new TbtPoint(563, 68, -121, "continue ⬆"),
                new TbtPoint(585, 68, -139, "turn ⬅"),
                new TbtPoint(601, 68, -154, "turn ⬅"),
                new TbtPoint(555, 64, -171, "turn ➡"),
                new TbtPoint(531, 64, -200, "turn ➡"),
                new TbtPoint(561, 66, -235, "turn ⬅"),
                // task 3
                new TbtPoint(-1, 80, -316, "continue ⬆"),
                new TbtPoint(-32, 92, -316, "turn ⬅, then ➡"),
                new TbtPoint(-67, 92, -298, "turn ⬅, then ➡"),
                new TbtPoint(-100, 90, -277, "continue ⬆"),
                // task 4
                new TbtPoint(-37, 69, 435, "turn ➡"),
                new TbtPoint(-48, 68, 456, "turn ⬅, then ➡"),
                new TbtPoint(-77, 68, 461, "turn ➡, then ⬅"),
                new TbtPoint(-122, 72, 446, "turn ⬅")
            )
        );
    }
}
