package xaeroplus.feature.pathtasks;

import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Player;
import xaeroplus.XaeroPlus;
import xaeroplus.event.ClientTickEvent;
import xaeroplus.module.impl.TickTaskExecutor;
import xaeroplus.feature.waypoint.WaypointAPI;
import xaero.common.minimap.waypoints.Waypoint;
import xaeroplus.mixin.client.AccessorWaypointSet;
import xaero.hud.minimap.waypoint.set.WaypointSet;
import xaero.hud.minimap.waypoint.WaypointColor;
import net.minecraft.world.scores.Objective;
import net.minecraft.world.scores.Score;
import net.minecraft.world.scores.Scoreboard;

import java.util.*;

/**
 * Client-side proximity triggers for path tasks with two modes:
 * - TBT: shows actionbar messages
 * - LF: animates waypoints by name (same effect as the /wpanimate command)
 */
public final class PathTasks {
    public enum Mode { LF, TBT }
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
        } catch (Exception ignored) { }
    }

    public static void setMode(Mode mode) {
        currentMode = mode;
        // optional feedback
        var mc = Minecraft.getInstance();
        if (mc != null && mc.player != null) {
            mc.player.displayClientMessage(Component.literal("Path mode set to " + mode), true);
        }
    }

    public static Mode getMode() { return currentMode; }

    public static void reset() { triggered.clear(); }

    private static void onClientTick() {
        final Minecraft mc = Minecraft.getInstance();
        final Player player = mc != null ? mc.player : null;
        if (player == null) return;

        // Sync from scoreboard if present
        syncSettingsFromScoreboard(player);

        final int taskId = 1; // TODO: make selectable; currently task 1 only
        if (currentMode == Mode.TBT) {
            List<TbtPoint> pts = TBT_POINTS.get(taskId);
            if (pts == null) return;
            for (int i = 0; i < pts.size(); i++) {
                String key = taskId + ":tbt:loc" + (i+1);
                if (triggered.contains(key)) continue;
                TbtPoint p = pts.get(i);
                if (isWithin(player.getX(), player.getY(), player.getZ(), p.x(), p.y(), p.z(), 3.0001)) {
                    // actionbar message
                    player.displayClientMessage(Component.literal(p.msg()), true);
                    triggered.add(key);
                }
            }
        } else { // LF
            // Animations disabled for now
            return;
        }
    }

    private static boolean isWithin(double px, double py, double pz, double x, double y, double z, double radius) {
        double dx = px - x;
        double dy = py - y;
        double dz = pz - z;
        return (dx*dx + dy*dy + dz*dz) <= radius * radius;
    }

    private static void loadTask1Data() {
        // TBT mode (actionbar arrows)
        TBT_POINTS.put(1, List.of(
            new TbtPoint(-83,71,222, "⬆, then ➡"),
            new TbtPoint(-78,72,213, "⬆, then ⬅"),
            new TbtPoint(-55,75,207, "⬅, then ➡"),
            new TbtPoint(-38,83,199, "⬅, then ⬆"),
            new TbtPoint(-35,83,172, "⬅, then ⬆"),
            new TbtPoint(-69,71,157, "➡, then ⬆"),
            new TbtPoint(-77,67,136, "⬅, then ⬆"),
            new TbtPoint(-140,70,123, "➡, then ⬅"),
            new TbtPoint(-154,70,108, "↖, then ⬆"),
            new TbtPoint(-180,71,120, "⬅, then ⬆, then ✅")
        ));

        // LF mode (wpanimate names)
        LF_POINTS.put(1, List.of(
            new LfPoint(-82,71,233, "library"),
            new LfPoint(-82,71,221, "zen garden"),
            new LfPoint(-76,72,211, "fountain"),
            new LfPoint(-48,77,199, "restaurant sky"),
            new LfPoint(-34,82,193, "shop one"),
            new LfPoint(-34,82,162, "cactus shop"),
            new LfPoint(-68,71,157, "bnb tower"),
            new LfPoint(-77,63,149, "tower"),
            new LfPoint(-85,66,128, "freedom bridge"),
            new LfPoint(-127,72,123, "airport"),
            new LfPoint(-147,69,109, "oakville"),
            new LfPoint(-185,70,120, "goal task green")
        ));
    }

    // Copy of wpanimate logic from XPCommandManager but callable as a utility
    private static void animateWaypointByName(String nameArg) {
        TickTaskExecutor.INSTANCE.submit(() -> {
            class Entry { final WaypointSet set; final int index; final WaypointColor original; Entry(WaypointSet s,int i,WaypointColor o){set=s;index=i;original=o;} }
            List<Entry> targets = new ArrayList<>();

            WaypointAPI.forEachWaypointSetInAllMinimapWorlds(set -> {
                var list = ((AccessorWaypointSet) set).getList();
                for (int i = 0; i < list.size(); i++) {
                    Waypoint wp = list.get(i);
                    if (wp.getName().equals(nameArg)) {
                        targets.add(new Entry(set, i, wp.getWaypointColor()));
                        xaeroplus.feature.extensions.SyncedWaypoint replacement = new xaeroplus.feature.extensions.SyncedWaypoint(
                            wp.getX(), wp.getY(), wp.getZ(),
                            wp.getName(), wp.getInitials(),
                            WaypointColor.WHITE, wp.getPurpose(),
                            wp.isTemporary(), wp.isYIncluded()
                        );
                        list.set(i, replacement);
                    }
                }
            });

            if (targets.isEmpty()) {
                var mc = Minecraft.getInstance();
                if (mc != null && mc.player != null) {
                    mc.player.displayClientMessage(Component.literal("No waypoint found: '" + nameArg + "'"), true);
                }
                return;
            }

            new Thread(() -> {
                try {
                    final long delayMs = 500L;
                    for (int blink = 0; blink < 3; blink++) {
                        Thread.sleep(delayMs);
                        TickTaskExecutor.INSTANCE.submit(() -> {
                            for (Entry e : targets) {
                                var list = ((AccessorWaypointSet) e.set).getList();
                                int idx = e.index;
                                if (idx < 0 || idx >= list.size() || !list.get(idx).getName().equals(nameArg)) {
                                    idx = -1;
                                    for (int i = 0; i < list.size(); i++) {
                                        if (list.get(i).getName().equals(nameArg)) { idx = i; break; }
                                    }
                                }
                                if (idx >= 0) {
                                    Waypoint wp = list.get(idx);
                                    xaeroplus.feature.extensions.SyncedWaypoint restored = new xaeroplus.feature.extensions.SyncedWaypoint(
                                        wp.getX(), wp.getY(), wp.getZ(),
                                        wp.getName(), wp.getInitials(),
                                        e.original, wp.getPurpose(),
                                        wp.isTemporary(), wp.isYIncluded()
                                    );
                                    list.set(idx, restored);
                                }
                            }
                        }).join();

                        if (blink < 2) {
                            Thread.sleep(delayMs);
                            TickTaskExecutor.INSTANCE.submit(() -> {
                                for (Entry e : targets) {
                                    var list = ((AccessorWaypointSet) e.set).getList();
                                    int idx = e.index;
                                    if (idx < 0 || idx >= list.size() || !list.get(idx).getName().equals(nameArg)) {
                                        idx = -1;
                                        for (int i = 0; i < list.size(); i++) {
                                            if (list.get(i).getName().equals(nameArg)) { idx = i; break; }
                                        }
                                    }
                                    if (idx >= 0) {
                                        Waypoint wp = list.get(idx);
                                        xaeroplus.feature.extensions.SyncedWaypoint whiteAgain = new xaeroplus.feature.extensions.SyncedWaypoint(
                                            wp.getX(), wp.getY(), wp.getZ(),
                                            wp.getName(), wp.getInitials(),
                                            WaypointColor.WHITE, wp.getPurpose(),
                                            wp.isTemporary(), wp.isYIncluded()
                                        );
                                        list.set(idx, whiteAgain);
                                    }
                                }
                            }).join();
                        }
                    }
                } catch (InterruptedException ignored) {}
            }, "wpanimate-restore").start();
        });
    }
}
