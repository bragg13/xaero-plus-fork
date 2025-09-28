package xaeroplus.feature.orientation;

import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Player;

public final class OrientationUtils {
    private OrientationUtils() {}

    public static void captureToChat() {
        Minecraft mc = Minecraft.getInstance();
        Player p = mc != null ? mc.player : null;
        if (p == null) return;

        // Minecraft yaw: 0 = South (+Z), 90 = West (+X), 180/-180 = North (-Z), -90 = East (-X)
        float yaw = p.getYRot();
        double yawNorm = ((yaw % 360) + 360) % 360; // 0..360

        // Angle between facing direction and the North–South line (Z axis)
        // 0 when facing North or South, 180 when facing opposite of those, 90 when East/West.
        // For a line, the minimal angle in 0..90 is common; but the user asked 0..180, so we report that as well.
        double angleNS180 = Math.min(Math.abs(yawNorm - 0.0), Math.abs(yawNorm - 180.0)); // 0..180
        // Also compute the acute version in case it's useful
        double angleNS90 = angleNS180 > 90.0 ? 180.0 - angleNS180 : angleNS180; // 0..90

        String cardinal = toCardinal8(yawNorm);

        String msg = String.format(
            "Orientation captured: yaw=%.1f°, angle_NS(0..180)=%.1f°, angle_NS(0..90)=%.1f°, dir=%s",
            yawNorm, angleNS180, angleNS90, cardinal
        );
        p.displayClientMessage(Component.literal(msg), false);
    }

    private static String toCardinal8(double yawDeg) {
        // Map yaw to 8-way. Using standard MC yaw where 0=South, 90=West, 180=North, 270=East
        // We'll rotate so that 0 corresponds to North for typical cardinal naming
        double northBased = (yawDeg + 180.0) % 360.0; // now 0=North, 90=East, 180=South, 270=West
        String[] names = {"N", "NE", "E", "SE", "S", "SW", "W", "NW"};
        int idx = (int)Math.round(northBased / 45.0) % 8;
        return names[idx];
    }
}
