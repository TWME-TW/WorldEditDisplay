package dev.twme.worldeditdisplay.display.renderer;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

class GridSpacingTest {

    @Test
    void zeroOrNegativeMaximumMeansNoMaximum() {
        assertEquals(12, RegionRenderer.limitGridSpacing(12, -1, 120, 64));
        // A spacing of zero would never reach the end of the grid.
        assertEquals(12, RegionRenderer.limitGridSpacing(12, 0, 120, 64));
    }

    @Test
    void maximumIsAppliedToNormalSelections() {
        assertEquals(2, RegionRenderer.limitGridSpacing(12, 2, 120, 64));
        assertEquals(3, RegionRenderer.limitGridSpacing(3, 8, 30, 64));
    }

    @Test
    void maximumIsLoosenedWhenItWouldProduceTooManyLines() {
        assertEquals(7, RegionRenderer.limitGridSpacing(40, 1, 400, 64));
        // Never coarser than the configured grid division.
        assertEquals(5, RegionRenderer.limitGridSpacing(5, 1, 6_400, 64));
    }
}
