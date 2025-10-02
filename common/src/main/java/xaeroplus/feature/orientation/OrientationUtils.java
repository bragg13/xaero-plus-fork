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

        // Minecraft yaw convention: 0 = South (+Z), +90 = West (+X), 180/-180 = North (-Z), -90 = East (-X)
        float yaw = p.getYRot();
        // Normalize to [-180, 180] to preserve sign per user's request
        double yawSigned = (((yaw + 180.0) % 360.0) + 360.0) % 360.0 - 180.0;

        // Angle between facing direction and the North–South line (Z axis), 0..180
        // This equals |yawSigned| with this convention
        double angleNS180 = Math.abs(yawSigned);

        String cardinal = toCardinal8(((yawSigned + 360.0) % 360.0));

        String msg = String.format("angle_NS=%.1f", angleNS180);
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
