package dev.twme.worldeditdisplay.display.particle;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import org.bukkit.Color;
import org.bukkit.entity.Player;
import org.junit.jupiter.api.Test;

import dev.twme.worldeditdisplay.config.PlayerRenderSettings;
import dev.twme.worldeditdisplay.region.CuboidRegion;
import dev.twme.worldeditdisplay.region.Vector3;

class ParticleRendererTest {
    @Test
    void cuboidRedrawKeepsViewersUntilRendererIsCleared() {
        UUID ownerId = UUID.randomUUID();
        UUID viewerId = UUID.randomUUID();
        Player owner = (Player) Proxy.newProxyInstance(Player.class.getClassLoader(),
                new Class<?>[] {Player.class}, (proxy, method, args) -> ownerId);
        PlayerRenderSettings settings = new PlayerRenderSettings(null) {
            @Override public Color getParticlePoint1Color() { return Color.GREEN; }
            @Override public Color getParticlePoint2Color() { return Color.BLUE; }
        };
        var renderer = new ParticleCuboidRenderer(null, owner, settings);
        renderer.addViewer(viewerId);

        var selection = new CuboidRegion(null);
        selection.setCuboidPoint(0, 2, 72, 2);
        renderer.render(selection);
        int markerCount = renderer.getPointCount();
        assertTrue(markerCount > 0);
        assertEquals(List.of(ownerId, viewerId), renderer.getViewers());

        selection.setCuboidPoint(1, 6, 75, 6);
        renderer.render(selection);
        int selectionCount = renderer.getPointCount();
        assertTrue(selectionCount > markerCount);
        renderer.render(selection);
        assertEquals(selectionCount, renderer.getPointCount());
        assertEquals(List.of(ownerId, viewerId), renderer.getViewers());

        renderer.clear();
        assertEquals(0, renderer.getPointCount());
        assertTrue(renderer.getViewers().isEmpty());
    }

    @Test
    void hugeSelectionSendsOnlyTheNearbyPartOfItsOutline() {
        var renderer = cuboidRenderer();
        renderer.setMaxDistance(64);
        var selection = new CuboidRegion(null);
        selection.setCuboidPoint(0, -10_000_000, 0, 0);
        selection.setCuboidPoint(1, 10_000_000, 10, 10);
        renderer.render(selection);

        List<Vector3> sent = visiblePoints(renderer, 0.5, 5, 5);
        // Four parallel edges of about 128 blocks each; both end faces are far away.
        assertEquals(4 * 128, sent.size(), 16);
        for (Vector3 point : sent) {
            assertTrue(point.distance(new Vector3(0.5, 5, 5)) <= 64.001, point.toString());
        }
        assertTrue(visiblePoints(renderer, 0, 500, 0).isEmpty());
    }

    @Test
    void denseOutlineIsThinnedOutEvenlyInsteadOfCutOff() {
        var renderer = cuboidRenderer();
        renderer.setMaxDistance(1_000);
        renderer.setEdgeDensity(4.0);
        var selection = new CuboidRegion(null);
        selection.setCuboidPoint(0, 0, 0, 0);
        selection.setCuboidPoint(1, 299, 299, 299);
        renderer.render(selection);
        assertTrue(renderer.getPointCount() > ParticleRenderer.MAX_PARTICLES_PER_UPDATE);

        List<Vector3> sent = visiblePoints(renderer, 150, 150, 150);
        assertTrue(sent.size() <= ParticleRenderer.MAX_PARTICLES_PER_UPDATE);
        assertTrue(sent.size() > ParticleRenderer.MAX_PARTICLES_PER_UPDATE / 2);
        // The last edges must not disappear: vertical edges at the far corner are still drawn.
        assertTrue(sent.stream().anyMatch(point ->
                point.getX() == 300 && point.getZ() == 300 && point.getY() > 100 && point.getY() < 200));
    }

    private static ParticleCuboidRenderer cuboidRenderer() {
        UUID ownerId = UUID.randomUUID();
        Player owner = (Player) Proxy.newProxyInstance(Player.class.getClassLoader(),
                new Class<?>[] {Player.class}, (proxy, method, args) -> ownerId);
        return new ParticleCuboidRenderer(null, owner, new PlayerRenderSettings(null) {
            @Override public Color getParticlePoint1Color() { return Color.GREEN; }
            @Override public Color getParticlePoint2Color() { return Color.BLUE; }
        });
    }

    private static List<Vector3> visiblePoints(ParticleRenderer<?> renderer, double x, double y, double z) {
        List<Vector3> points = new ArrayList<>();
        renderer.forEachVisiblePoint(x, y, z, (px, py, pz, color) -> points.add(new Vector3(px, py, pz)));
        return points;
    }
}
