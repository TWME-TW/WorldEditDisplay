package dev.twme.worldeditdisplay.display.particle;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.BiConsumer;

import org.bukkit.Bukkit;
import org.bukkit.Color;
import org.bukkit.Location;
import org.bukkit.Particle;
import org.bukkit.entity.Player;

import dev.twme.worldeditdisplay.WorldEditDisplay;
import dev.twme.worldeditdisplay.config.PlayerRenderSettings;
import dev.twme.worldeditdisplay.region.Region;
import dev.twme.worldeditdisplay.region.Vector3;

/**
 * Abstract base class for rendering region selections using Bukkit Particle API.
 * <p>
 * Used by Bedrock players and Java players using the particle fallback.
 * Uses {@link Player#spawnParticle(Particle, double, double, double, int, double, double, double, double)}
 * so that particles are sent to exactly one viewer, preserving per-player visibility.
 * <p>
 * Subclasses implement {@link #renderPoints(Region)} to describe the region as edges. Only the
 * edges are stored; {@link #tick()} works out the particles near each viewer. Memory and packets
 * therefore stay bounded, no matter how large the selection is.
 *
 * @param <T> the region type this renderer handles
 */
public abstract class ParticleRenderer<T extends Region> {

    private static final Particle DUST_PARTICLE = resolveDustParticle();

    /** Upper bound of particles sent to one viewer per update; denser outlines are thinned out. */
    static final int MAX_PARTICLES_PER_UPDATE = 800;
    private static final double MIN_MARKER_DENSITY = 3.0;

    protected final WorldEditDisplay plugin;
    protected final Player player;
    protected final UUID playerUUID;
    protected final PlayerRenderSettings settings;

    private final List<Edge> edges = new ArrayList<>();
    // Viewers that should receive particles (only the owner by default)
    protected final List<UUID> viewers;

    // When non-null, ALL particles use this colour (shared selections via DUST).
    // When null, region edges use FLAME (or their CUI colour) and markers use their own colour.
    protected Color sharedColor;

    /** CUI colour of the region being rendered, or null to use FLAME particles. */
    private Color edgeColor;
    protected double edgeDensity = 1.0;
    private double maxDistance = 64.0;

    protected static final double MIN_SEGMENTS = 12;
    protected static final double MAX_SEGMENTS = 60;

    protected ParticleRenderer(WorldEditDisplay plugin, Player player, PlayerRenderSettings settings) {
        this.plugin = plugin;
        this.player = player;
        this.playerUUID = player.getUniqueId();
        this.settings = settings;
        this.viewers = new ArrayList<>();
        this.viewers.add(playerUUID);
    }

    // ─── Abstract methods ────────────────────────────────────────────────────

    /**
     * Rebuild the particle geometry while retaining the current viewers.
     */
    public final synchronized void render(T region) {
        edges.clear();
        edgeColor = region.getOverrideColor(0);
        renderPoints(region);
    }

    /**
     * Describe the outline of this region with {@link #addEdge}, {@link #addPoint} and the
     * marker helpers.
     */
    protected abstract void renderPoints(T region);

    /**
     * @return the concrete region type this renderer handles
     */
    public abstract Class<T> getRegionType();

    // ─── Tick / send ─────────────────────────────────────────────────────────

    /**
     * Send the particles near each viewer.
     * Call this periodically (e.g. every 5 ticks) via a shared scheduler task.
     */
    public synchronized void tick() {
        if (edges.isEmpty()) return;

        for (UUID viewerId : viewers) {
            Player viewer = Bukkit.getPlayer(viewerId);
            if (viewer == null || !viewer.isOnline()) continue;
            Location location = viewer.getLocation();
            Map<Color, Particle.DustOptions> dustOptions = new HashMap<>();
            forEachVisiblePoint(location.getX(), location.getY(), location.getZ(), (x, y, z, color) -> {
                Color dust = sharedColor != null ? sharedColor : color;
                if (dust == null) {
                    viewer.spawnParticle(Particle.FLAME, x, y, z, 0, 0.0, 0.0, 0.0, 0.0);
                } else {
                    viewer.spawnParticle(DUST_PARTICLE, x, y, z, 0, 0.0, 0.0, 0.0, 0.0,
                            dustOptions.computeIfAbsent(dust, ParticleRenderer::createDustOptions));
                }
            });
        }
    }

    /**
     * Visits the points within {@link #maxDistance} of a position, at most
     * {@link #MAX_PARTICLES_PER_UPDATE} of them. Points keep their place on the edge while the
     * viewer moves, so the outline does not shimmer.
     */
    synchronized void forEachVisiblePoint(double x, double y, double z, PointConsumer consumer) {
        int[] ranges = new int[edges.size() * 2];
        long visible = 0;
        for (int index = 0; index < edges.size(); index++) {
            Edge edge = edges.get(index);
            edge.visibleRange(x, y, z, maxDistance, ranges, index * 2);
            visible += Math.max(0L, (long) ranges[index * 2 + 1] - ranges[index * 2] + 1);
        }

        long stride = Math.max(1L, (visible + MAX_PARTICLES_PER_UPDATE - 1) / MAX_PARTICLES_PER_UPDATE);
        int sent = 0;
        for (int index = 0; index < edges.size(); index++) {
            Edge edge = edges.get(index);
            long first = ranges[index * 2];
            long last = ranges[index * 2 + 1];
            // Offset by the edge index, so that many short edges are thinned out evenly as well.
            first += Math.floorMod(-(first + index), stride);
            for (long step = first; step <= last && sent < MAX_PARTICLES_PER_UPDATE; step += stride, sent++) {
                double progress = edge.segments == 0 ? 0.0 : (double) step / edge.segments;
                consumer.accept(
                        edge.from.getX() + (edge.to.getX() - edge.from.getX()) * progress,
                        edge.from.getY() + (edge.to.getY() - edge.from.getY()) * progress,
                        edge.from.getZ() + (edge.to.getZ() - edge.from.getZ()) * progress,
                        edge.color);
            }
        }
    }

    private static Particle resolveDustParticle() {
        try {
            return Particle.valueOf("DUST");
        } catch (IllegalArgumentException ignored) {
            return Particle.valueOf("REDSTONE");
        }
    }

    private static Particle.DustOptions createDustOptions(Color color) {
        return new Particle.DustOptions(Color.fromRGB(color.getRed(), color.getGreen(), color.getBlue()), 1.0f);
    }

    // ─── Cleanup ─────────────────────────────────────────────────────────────

    /**
     * Clear all cached edges and reset state.
     */
    public synchronized void clear() {
        edges.clear();
        viewers.clear();
    }

    // ─── Viewer management ───────────────────────────────────────────────────

    public synchronized void addViewer(UUID viewerId) {
        if (!viewers.contains(viewerId)) {
            viewers.add(viewerId);
        }
    }

    public synchronized void removeViewer(UUID viewerId) {
        viewers.remove(viewerId);
    }

    public synchronized List<UUID> getViewers() {
        return List.copyOf(viewers);
    }

    // ─── Shared colour ───────────────────────────────────────────────────────

    /**
     * When set, all particles (edges + markers) use REDSTONE with DUST colour.
     * Used for share / viewall modes so each sharer can be distinguished by colour.
     */
    public void setSharedColor(Color color) {
        this.sharedColor = color;
    }

    public Color getSharedColor() {
        return sharedColor;
    }

    // ─── Configuration ───────────────────────────────────────────────────────

    /**
     * Apply global particle fallback settings from the server config.
     * Called once after the renderer is created.
     */
    public void applyServerSettings(dev.twme.worldeditdisplay.config.RenderSettings renderSettings) {
        setEdgeDensity(renderSettings.getParticleEdgeDensity());
        setMaxDistance(renderSettings.getParticleMaxRenderDistance());
    }

    public void setEdgeDensity(double edgeDensity) {
        this.edgeDensity = Math.max(0.25, Math.min(edgeDensity, 4.0));
    }

    public double getEdgeDensity() {
        return edgeDensity;
    }

    public void setMaxDistance(double maxDistance) {
        this.maxDistance = Math.max(1.0, maxDistance);
    }

    // ─── Helpers: describe the outline ───────────────────────────────────────

    /** Adds a region edge, drawn from {@code from} to {@code to} inclusive. */
    protected void addEdge(Vector3 from, Vector3 to) {
        addEdge(from, to, edgeColor, edgeDensity);
    }

    /** Adds a single region point. */
    protected void addPoint(Vector3 point) {
        addEdge(point, point, edgeColor, edgeDensity);
    }

    private void addEdge(Vector3 from, Vector3 to, Color color, double density) {
        // Same rule as Text Display shapes: fully transparent CUI colours draw nothing.
        if (color != null && color.getAlpha() == 0) return;
        double length = from.distance(to);
        if (!Double.isFinite(length)) return;
        int segments = length < 0.001 ? 0 : (int) Math.max(1, Math.ceil(length * density));
        edges.add(new Edge(from, to, segments, color));
    }

    /** Colour of a marker: the CUI colour of this multi-region, or the configured default. */
    protected Color markerColor(Region region, int overrideIndex, Color defaultColor) {
        Color override = region.getOverrideColor(overrideIndex);
        if (override != null) return override;
        return defaultColor != null ? defaultColor : Color.RED;
    }

    /**
     * Compute points along a circle/ellipse ring.
     *
     * @param centerX  centre X
     * @param centerY  centre Y
     * @param centerZ  centre Z
     * @param radiusX  radius along X axis
     * @param radiusZ  radius along Z axis
     * @param yOffset  offset to add to Y (for vertical positioning)
     * @return list of points around the ring
     */
    protected List<Vector3> computeRingPoints(double centerX, double centerY, double centerZ,
                                               double radiusX, double radiusZ, double yOffset) {
        double avgRadius = (radiusX + radiusZ) / 2.0;
        int segments = (int) Math.max(MIN_SEGMENTS,
                Math.min(Math.ceil(Math.PI * avgRadius * edgeDensity), MAX_SEGMENTS));

        List<Vector3> points = new ArrayList<>(segments);
        for (int i = 0; i < segments; i++) {
            double angle = 2.0 * Math.PI * i / segments;
            double dx = radiusX * Math.cos(angle);
            double dz = radiusZ * Math.sin(angle);
            points.add(new Vector3(centerX + dx, centerY + yOffset, centerZ + dz));
        }
        return points;
    }

    /**
     * Renders the 12 edges of an axis-aligned box from {@code min} to {@code max}
     * as coloured edges (DUST). Matches TextDisplay's {@code renderBoxFrame}.
     */
    protected void renderBoxFrame(Vector3 min, Vector3 max, Color color) {
        double density = Math.max(edgeDensity, MIN_MARKER_DENSITY);
        addBoxEdges(min, max, (from, to) -> addEdge(from, to, color, density));
    }

    /** Visits the 12 edges of an axis-aligned box. */
    protected static void addBoxEdges(Vector3 min, Vector3 max, BiConsumer<Vector3, Vector3> edgeConsumer) {
        Vector3 v000 = new Vector3(min.getX(), min.getY(), min.getZ());
        Vector3 v001 = new Vector3(min.getX(), min.getY(), max.getZ());
        Vector3 v010 = new Vector3(min.getX(), max.getY(), min.getZ());
        Vector3 v011 = new Vector3(min.getX(), max.getY(), max.getZ());
        Vector3 v100 = new Vector3(max.getX(), min.getY(), min.getZ());
        Vector3 v101 = new Vector3(max.getX(), min.getY(), max.getZ());
        Vector3 v110 = new Vector3(max.getX(), max.getY(), min.getZ());
        Vector3 v111 = new Vector3(max.getX(), max.getY(), max.getZ());

        // Bottom face
        edgeConsumer.accept(v000, v001);
        edgeConsumer.accept(v000, v100);
        edgeConsumer.accept(v001, v101);
        edgeConsumer.accept(v100, v101);
        // Top face
        edgeConsumer.accept(v010, v011);
        edgeConsumer.accept(v010, v110);
        edgeConsumer.accept(v011, v111);
        edgeConsumer.accept(v110, v111);
        // Vertical edges
        edgeConsumer.accept(v000, v010);
        edgeConsumer.accept(v001, v011);
        edgeConsumer.accept(v100, v110);
        edgeConsumer.accept(v101, v111);
    }

    /**
     * Adds coloured edge points forming a 1×1×1 box around the given block coordinate,
     * matching the visual style of {@code CuboidRenderer.renderPointMarker()}.
     * The box spans from {@code (x-0.03, y-0.03, z-0.03)} to {@code (x+1.03, y+1.03, z+1.03)}.
     */
    protected void renderPointMarkerBox(Vector3 point, Color color) {
        double padding = 0.03;
        renderBoxFrame(
                new Vector3(point.getX() - padding, point.getY() - padding, point.getZ() - padding),
                new Vector3(point.getX() + 1.0 + padding, point.getY() + 1.0 + padding, point.getZ() + 1.0 + padding),
                color);
    }

    /**
     * Renders a small cube centred at {@code center} with the given {@code size}.
     * Used for polyhedron vertices (matching TextDisplay's {@code renderCube}).
     */
    protected void renderSmallCube(Vector3 center, Color color, double size) {
        double half = Math.max(size, 0.02) / 2.0;
        renderBoxFrame(
                new Vector3(center.getX() - half, center.getY() - half, center.getZ() - half),
                new Vector3(center.getX() + half, center.getY() + half, center.getZ() + half),
                color);
    }

    // ─── Point count ─────────────────────────────────────────────────────────

    /**
     * @return the number of points of the full outline, before distance and count limits
     */
    public synchronized int getPointCount() {
        long count = 0;
        for (Edge edge : edges) count += edge.segments + 1L;
        return (int) Math.min(count, Integer.MAX_VALUE);
    }

    @FunctionalInterface
    interface PointConsumer {
        void accept(double x, double y, double z, Color color);
    }

    /** Evenly spaced points from {@code from} to {@code to}: {@code segments + 1} of them. */
    private record Edge(Vector3 from, Vector3 to, int segments, Color color) {

        /** Stores the first and last visible point index; the range is empty when first > last. */
        private void visibleRange(double x, double y, double z, double distance, int[] ranges, int offset) {
            double dx = to.getX() - from.getX(), dy = to.getY() - from.getY(), dz = to.getZ() - from.getZ();
            double px = from.getX() - x, py = from.getY() - y, pz = from.getZ() - z;
            double a = dx * dx + dy * dy + dz * dz;
            double c = px * px + py * py + pz * pz - distance * distance;
            ranges[offset] = 0;
            ranges[offset + 1] = -1;
            if (segments == 0) {
                if (c <= 0) ranges[offset + 1] = 0;
                return;
            }

            // Where the line enters and leaves the sphere around the viewer: |p + t * d| = distance
            double halfB = px * dx + py * dy + pz * dz;
            double discriminant = halfB * halfB - a * c;
            if (discriminant < 0) return;
            double root = Math.sqrt(discriminant);
            double enter = Math.max(0.0, (-halfB - root) / a);
            double leave = Math.min(1.0, (-halfB + root) / a);
            if (enter > leave) return;
            ranges[offset] = (int) Math.ceil(enter * segments);
            ranges[offset + 1] = (int) Math.floor(leave * segments);
        }
    }
}
