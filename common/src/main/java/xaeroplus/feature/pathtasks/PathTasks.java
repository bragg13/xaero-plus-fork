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
        // TODO: call loadTask2Data(), loadTask3Data() when provided

        // Register tick listener
        XaeroPlus.EVENT_BUS.registerConsumer(e -> onClientTick(), ClientTickEvent.Pre.class);
    }

    private static void syncSettingsFromScoreboard(Player player) {
        try {
            var level = player.level();
            if (level == null) return;
            Scoreboard sb = level.getScoreboard();
            if (sb == null) return;
            String pname = player.getScoreboardName();

            // xp_minimap: 1 disables minimap, 0 enables
            Objective miniObj = sb.getObjective("xp_minimap");
            if (miniObj != null) {
                Score ps = sb.getOrCreatePlayerScore(pname, miniObj);
                boolean disabled = ps.getScore() >= 1;
                if (xaeroplus.Globals.minimapDisabled != disabled) {
                    xaeroplus.Globals.minimapDisabled = disabled;
                }
            }

            // xp_pathmode: 0 = TBT, 1 = LF
            Objective modeObj = sb.getObjective("xp_pathmode");
            if (modeObj != null) {
                Score ps = sb.getOrCreatePlayerScore(pname, modeObj);
                Mode desired = ps.getScore() >= 1 ? Mode.LF : Mode.TBT;
                if (desired != currentMode) {
                    currentMode = desired;
                }
            }
        } catch (Exception ignored) {}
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
                    player.displayClientMessage(Component.literal(p.msg()), true);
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
                // task 1
                new TbtPoint(-83, 71, 222, "go ⬆, then turn ➡"),
                new TbtPoint(-78, 72, 213, "go ⬆, then turn ⬅"),
                new TbtPoint(-55, 75, 207, "turn ⬅, then turn ➡"),
                new TbtPoint(-38, 83, 199, "turn ⬅, then go ⬆"),
                new TbtPoint(-35, 83, 172, "turn ⬅, then go ⬆"),
                new TbtPoint(-69, 71, 157, "turn ➡, then go ⬆"),
                new TbtPoint(-77, 67, 136, "turn ⬅, then go ⬆"),
                new TbtPoint(-140, 70, 123, "turn ➡, then turn ⬅"),
                new TbtPoint(-154, 70, 108, "go ↖, then go ⬆"),
                new TbtPoint(-180, 71, 120, "turn ⬅, then go ⬆, then ✅"),
                // task 2
                new TbtPoint(-131, 68, 255, "go ⬆, then turn ⬅"),
                new TbtPoint(-143, 69, 263, "go ↗"),
                new TbtPoint(-147, 67, 293, "go ⬆, then turn ⬅"),
                new TbtPoint(-137, 67, 311, "go ⬆, then turn ➡"),
                new TbtPoint(-116, 71, 331, "go ⬆, then turn ⬅"),
                new TbtPoint(-100, 75, 356, "continue ⬆"),
                new TbtPoint(-64, 75, 356, "continue ⬆"),
                new TbtPoint(-34, 75, 356, "go ⬆, then turn ➡"),
                new TbtPoint(-15, 74, 363, "go ↗, then turn ⬅"),
                new TbtPoint(-15, 67, 390, "go ⬆, then turn ➡"),
                new TbtPoint(1, 64, 399, "turn ⬅, then turn ➡"),
                new TbtPoint(16, 66, 410, "turn ⬅, then go ⬆"),
                new TbtPoint(34, 64, 416, "continue ⬆"),
                new TbtPoint(54, 64, 412, "continue ⬆"),
                new TbtPoint(80, 64, 412, "go ⬆, then turn ⬅, then ✅"),
                // task 3
                new TbtPoint(163, 67, 86, "go ⬆, then turn ⬅"),
                new TbtPoint(145, 68, 96, "turn ➡"),
                new TbtPoint(132, 68, 110, "go ⬆, then turn ⬅"),
                new TbtPoint(117, 71, 129, "continue ⬆"),
                new TbtPoint(121, 64, 169, "continue ⬆"),
                new TbtPoint(125, 70, 204, "continue ⬆"),
                new TbtPoint(126, 76, 239, "go ⬆, then turn ➡"),
                new TbtPoint(100, 70, 268, "continue ⬆"),
                new TbtPoint(60, 70, 268, "go ⬆, then turn ➡"),
                new TbtPoint(34, 70, 243, "go ⬆, then turn ⬅"),
                new TbtPoint(18, 71, 212, "go ⬆, then turn ➡"),
                new TbtPoint(-2, 72, 206, "turn ➡"),
                new TbtPoint(7, 72, 192, "turn ⬅, then ✅")
            )
        );

        TBT_POINTS.put(2, List.of());

        TBT_POINTS.put(3, List.of());

        // LF mode (wpanimate names)
        LF_POINTS.put(
            1,
            List.of(
                new LfPoint(-82, 71, 233, "library"),
                new LfPoint(-82, 71, 221, "zen garden"),
                new LfPoint(-76, 72, 211, "fountain"),
                new LfPoint(-48, 77, 199, "restaurant sky"),
                new LfPoint(-34, 82, 193, "shop one"),
                new LfPoint(-34, 82, 162, "cactus shop"),
                new LfPoint(-68, 71, 157, "bnb tower"),
                new LfPoint(-77, 63, 149, "tower"),
                new LfPoint(-85, 66, 128, "freedom bridge"),
                new LfPoint(-127, 72, 123, "airport"),
                new LfPoint(-147, 69, 109, "oakville"),
                new LfPoint(-185, 70, 120, "goal task green")
            )
        );

        // TODO: Replace placeholder coordinates/names for Task 2 with real data
        LF_POINTS.put(2, List.of(new LfPoint(0, 70, 0, "t2 poi 1"), new LfPoint(5, 70, 5, "t2 poi 2"), new LfPoint(10, 70, 10, "t2 poi 3")));

        // TODO: Replace placeholder coordinates/names for Task 3 with real data
        LF_POINTS.put(3, List.of(new LfPoint(0, 70, 0, "t3 poi 1"), new LfPoint(-5, 70, -5, "t3 poi 2"), new LfPoint(-10, 70, -10, "t3 poi 3")));
    }
}
