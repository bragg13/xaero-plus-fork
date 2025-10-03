package xaeroplus.module.impl;

import com.google.gson.Gson;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.Level;
import xaero.map.platform.Services;
import xaeroplus.Globals;
import xaeroplus.feature.render.DrawFeature;
import xaeroplus.feature.render.DrawFeatureFactory;
import xaeroplus.feature.render.line.Line;
import xaeroplus.module.Module;
import xaeroplus.util.ColorHelper;

import java.io.BufferedReader;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

import static net.minecraft.world.level.Level.OVERWORLD;

/**
 * Experimental module to draw hardcoded paths on the minimap/worldmap.
 *
 * To change the path, edit the POINTS array below.
 */
public class HardcodedPaths extends Module {
    // Define your path as a sequence of (x, z) points in block coordinates.
    // Consecutive points will be connected with line segments.
    // Initialized with a default polyline; can be replaced by loading JSON files.
    private volatile int[][] points = new int[][]{
        {-225, 2102},
        {-248, 2102},
        {-248, 2056},
        {-265, 2056}
    };

    // Optional: restrict rendering to a specific dimension
    private static final ResourceKey<Level> DIMENSION_FILTER = OVERWORLD; // set to null to render in all dimensions

    // Appearance
    private static final int COLOR_RGBA = ColorHelper.getColorWithAlpha(ColorHelper.HighlightColor.BLUE.getColor(), 180);
    private static final float DEFAULT_LINE_WIDTH = 0.7f;
    private volatile float lineWidth = DEFAULT_LINE_WIDTH;
    private static final int REFRESH_MS = 1000; // lines are static; larger refresh is fine
    private final Gson gson = new Gson();

    @Override
    protected void onEnable() {
        Globals.drawManager.registry().register(
            DrawFeatureFactory.lines(
                "Experiment-hardcoded-paths",
                this::getPathLines,
                () -> COLOR_RGBA,
                () -> lineWidth,
                REFRESH_MS
            )
        );
    }

    private List<Line> getPathLines(final int windowRegionX, final int windowRegionZ, final int windowRegionSize, final ResourceKey<Level> dimension) {
        if (DIMENSION_FILTER != null && dimension != DIMENSION_FILTER) return Collections.emptyList();
        var pts = points;
        if (pts.length < 2) return Collections.emptyList();
        List<Line> lines = new ArrayList<>(pts.length - 1);
        for (int i = 0; i < pts.length - 1; i++) {
            int x1 = pts[i][0];
            int z1 = pts[i][1];
            int x2 = pts[i + 1][0];
            int z2 = pts[i + 1][1];
            lines.add(new Line(x1, z1, x2, z2));
        }
        return lines;
    }

    // Public API for commands: loads path{id}.json from the config directory
    public synchronized boolean loadPathById(int id) {
        Path dir = getPathsConfigDir();
        try {
            Files.createDirectories(dir);
        } catch (Exception ignored) {}
        Path file = dir.resolve("path" + id + ".json");
        return loadPathFromFile(file);
    }

    private Path getPathsConfigDir() {
        // e.g. <config>/xaeroplus-paths
        return Services.PLATFORM.getConfigDir().resolve("xaeroplus-paths");
    }

    private synchronized boolean loadPathFromFile(Path file) {
        try {
            if (!Files.exists(file)) {
                return false;
            }
            try (BufferedReader br = Files.newBufferedReader(file)) {
                JsonElement root = gson.fromJson(br, JsonElement.class);
                List<int[]> parsed = parsePoints(root);
                if (parsed == null || parsed.size() < 2) return false;
                int[][] newPoints = new int[parsed.size()][2];
                for (int i = 0; i < parsed.size(); i++) newPoints[i] = parsed.get(i);
                this.points = newPoints;
                invalidateRenderCache();
                return true;
            }
        } catch (Exception e) {
            return false;
        }
    }

    private List<int[]> parsePoints(JsonElement root) {
        if (root == null || !root.isJsonArray()) return null;
        JsonArray arr = root.getAsJsonArray();
        List<int[]> out = new ArrayList<>();
        for (JsonElement el : arr) {
            if (el.isJsonArray()) {
                JsonArray a = el.getAsJsonArray();
                if (a.size() >= 2) {
                    int x = a.get(0).getAsInt();
                    int z = a.get(1).getAsInt();
                    out.add(new int[]{x, z});
                }
            } else if (el.isJsonObject()) {
                JsonObject o = el.getAsJsonObject();
                if (o.has("x") && o.has("z")) {
                    int x = o.get("x").getAsInt();
                    int z = o.get("z").getAsInt();
                    out.add(new int[]{x, z});
                }
            }
        }
        return out;
    }

    public void invalidateRenderCache() {
        Globals.drawManager.registry().forEach(DrawFeature::invalidateCache);
    }

    // Clear current path points and refresh rendering
    public synchronized void clearPath() {
        this.points = new int[0][0];
        invalidateRenderCache();
    }

    // Allow commands to adjust line width dynamically
    public void setLineWidth(float width) {
        this.lineWidth = Math.max(0.1f, width);
        invalidateRenderCache();
    }

    public float getDefaultLineWidth() {
        return DEFAULT_LINE_WIDTH;
    }
}
