package xaeroplus.module.impl;

import net.lenni0451.lambdaevents.EventHandler;
import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.player.Player;
import xaeroplus.event.ClientTickEvent;
import xaeroplus.module.Module;

/**
 * Navigation module: follows the currently loaded HardcodedPaths polyline and computes
 * an arrow heading for UI overlays.
 */
public class Navigation extends Module {
    private volatile boolean active = false;
    private volatile int[][] points = new int[0][0];
    private volatile int segmentIndex = 0; // current segment i -> i+1
    private volatile float arrowAngleRad = 0f; // desired segment direction (radians, world-space)

    public boolean isActive() { return active; }
    public float getArrowAngleRad() { return arrowAngleRad; }

    public void startFollowingCurrentPath() {
        var pathMod = xaeroplus.module.ModuleManager.getModule(HardcodedPaths.class);
        if (pathMod == null) return;
        this.points = copyPoints(pathMod);
        if (this.points.length < 2) {
            stop();
            return;
        }

        this.segmentIndex = findNearestSegmentToPlayer();
        this.active = true;
    }

    public void stop() {
        this.active = false;
        this.points = new int[0][0];
        this.segmentIndex = 0;
    }

    @EventHandler
    public void onClientTick(ClientTickEvent.Post e) {
        if (!active) return;
        if (points.length < 2) { stop(); return; }
        Player p = Minecraft.getInstance().player;
        if (p == null) return;
        double px = p.getX();
        double pz = p.getZ();

        if (segmentIndex < 0) segmentIndex = 0;
        if (segmentIndex >= points.length - 1) segmentIndex = points.length - 2;

        int[] a = points[segmentIndex];
        int[] b = points[segmentIndex + 1];

        double dx = b[0] - a[0];
        double dz = b[1] - a[1];
        double len2 = dx*dx + dz*dz;
        if (len2 < 1e-6) {
            if (segmentIndex < points.length - 2) segmentIndex++;
            return;
        }

        // Project player onto current segment and point arrow from player toward projection
        double apx = px - a[0];
        double apz = pz - a[1];
        double t = (apx * dx + apz * dz) / len2;
        double tClamped = Math.max(0.0, Math.min(1.0, t));
        double cx = a[0] + tClamped * dx;
        double cz = a[1] + tClamped * dz;
        double dirx = cx - px;
        double dirz = cz - pz;
        if (Math.hypot(dirx, dirz) < 1e-6) { // if exactly on the line, use segment direction
            dirx = dx; dirz = dz;
        }
        this.arrowAngleRad = (float) Math.atan2(dirz, dirx);

        // Advance if we've passed the end; snap forward if clearly closer to next segment
        if (t > 1.15 && segmentIndex < points.length - 2) {
            segmentIndex++;
            return;
        }
        if (segmentIndex < points.length - 2) {
            double distCur = distanceToSegment(px, pz, a[0], a[1], b[0], b[1]);
            int[] nb = points[segmentIndex + 2];
            double distNext = distanceToSegment(px, pz, b[0], b[1], nb[0], nb[1]);
            if (distNext + 1.0 < distCur) {
                segmentIndex++;
            }
        }
    }

    private int findNearestSegmentToPlayer() {
        Player p = Minecraft.getInstance().player;
        if (p == null) return 0;
        double px = p.getX();
        double pz = p.getZ();
        int best = 0;
        double bestDist2 = Double.MAX_VALUE;
        for (int i = 0; i < points.length - 1; i++) {
            int[] a = points[i];
            int[] b = points[i+1];
            double dx = b[0] - a[0];
            double dz = b[1] - a[1];
            double len2 = dx*dx + dz*dz;
            if (len2 < 1e-6) continue;
            double t = ((px - a[0]) * dx + (pz - a[1]) * dz) / len2;
            t = Math.max(0, Math.min(1, t));
            double cx = a[0] + t * dx;
            double cz = a[1] + t * dz;
            double d2 = (px - cx)*(px - cx) + (pz - cz)*(pz - cz);
            if (d2 < bestDist2) { bestDist2 = d2; best = i; }
        }
        return best;
    }

    private static int[][] copyPoints(HardcodedPaths paths) {
        try {
            var cls = HardcodedPaths.class;
            var f = cls.getDeclaredField("points");
            f.setAccessible(true);
            int[][] src = (int[][]) f.get(paths);
            int[][] out = new int[src.length][2];
            for (int i = 0; i < src.length; i++) { out[i][0] = src[i][0]; out[i][1] = src[i][1]; }
            return out;
        } catch (Throwable t) {
            return new int[0][0];
        }
    }

    private static double distanceToSegment(double px, double pz, double ax, double az, double bx, double bz) {
        double vx = bx - ax; double vz = bz - az;
        double len2 = vx*vx + vz*vz;
        if (len2 < 1e-6) return Math.hypot(px - ax, pz - az);
        double t = ((px - ax) * vx + (pz - az) * vz) / len2;
        t = Math.max(0.0, Math.min(1.0, t));
        double cx = ax + t * vx;
        double cz = az + t * vz;
        return Math.hypot(px - cx, pz - cz);
    }
}
