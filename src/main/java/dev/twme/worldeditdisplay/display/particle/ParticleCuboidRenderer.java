package dev.twme.worldeditdisplay.display.particle;

import org.bukkit.entity.Player;

import dev.twme.worldeditdisplay.WorldEditDisplay;
import dev.twme.worldeditdisplay.config.PlayerRenderSettings;
import dev.twme.worldeditdisplay.region.BoundingBox;
import dev.twme.worldeditdisplay.region.CuboidRegion;
import dev.twme.worldeditdisplay.region.Vector3;

/**
 * Particle-based renderer for CuboidRegion.
 * <p>
 * Renders:
 * <ul>
 *   <li>12 box edges as FLAME particles (interpolated with edge density)</li>
 *   <li>Point1 / Point2 markers as REDSTONE DustOptions particles</li>
 * </ul>
 * No grid or fill faces are rendered.
 */
public class ParticleCuboidRenderer extends ParticleRenderer<CuboidRegion> {

    public ParticleCuboidRenderer(WorldEditDisplay plugin, Player player, PlayerRenderSettings settings) {
        super(plugin, player, settings);
    }

    @Override
    public Class<CuboidRegion> getRegionType() {
        return CuboidRegion.class;
    }

    @Override
    protected void renderPoints(CuboidRegion region) {

        Vector3 point1 = region.getPoint1();
        Vector3 point2 = region.getPoint2();

        if (point1 == null && point2 == null) return;

        // ── Point markers (1×1×1 box frames with DUST, matching TextDisplay style) ───
        if (point1 != null) {
            renderPointMarkerBox(point1, markerColor(region, 2, settings.getParticlePoint1Color()));
        }
        if (point2 != null) {
            renderPointMarkerBox(point2, markerColor(region, 3, settings.getParticlePoint2Color()));
        }

        if (!region.isDefined()) return;

        BoundingBox regionBox = region.getBoundingBox();
        if (regionBox == null) return;

        Vector3 min = regionBox.getMin();
        Vector3 max = regionBox.getMax();

        // Match CuboidRenderer's offset: max coordinates + 1 to encompass full blocks
        addBoxEdges(min, new Vector3(max.getX() + 1.0, max.getY() + 1.0, max.getZ() + 1.0), this::addEdge);
    }
}
