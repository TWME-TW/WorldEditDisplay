package dev.twme.worldeditdisplay.region;

import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class CylinderRegionTest {

    @Test
    void oneLayerCylinderHasABoundingBox() {
        CylinderRegion region = new CylinderRegion(null);
        region.setCylinderCenter(10, 64, 10);
        region.setCylinderRadius(5, 5);
        region.setMinMax(64, 64);

        assertTrue(region.isDefined());
        assertNotNull(region.getBoundingBox());
    }
}
