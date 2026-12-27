package com.example.pawtrack.utils;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import com.example.pawtrack.model.GeoFence;

import org.junit.Test;

public class GeoUtilsTest {

    @Test
    public void distanceIsZeroForSamePoint() {
        assertEquals(0.0,
                GeoUtils.distanceMeters(14.5995, 120.9842, 14.5995, 120.9842),
                0.001);
    }

    @Test
    public void distanceForOneDegreeOfLatitudeIsAbout111km() {
        assertEquals(111194.9,
                GeoUtils.distanceMeters(0.0, 0.0, 1.0, 0.0),
                2.0);
    }

    @Test
    public void isInsideUsesFenceRadius() {
        GeoFence fence = new GeoFence("zone", "Home", 0.0, 0.0, 120.0);

        assertTrue(GeoUtils.isInside(0.0, 0.0, fence));
        assertTrue(GeoUtils.isInside(0.0, 0.001, fence));
        assertFalse(GeoUtils.isInside(0.0, 0.002, fence));
    }

    @Test
    public void signalBarsMapsCsqToFourLevels() {
        assertEquals(0, GeoUtils.signalBars(0));
        assertEquals(0, GeoUtils.signalBars(-1));
        assertEquals(1, GeoUtils.signalBars(1));
        assertEquals(2, GeoUtils.signalBars(8));
        assertEquals(3, GeoUtils.signalBars(16));
        assertEquals(4, GeoUtils.signalBars(24));
        assertEquals(4, GeoUtils.signalBars(31));
        assertEquals(4, GeoUtils.signalBars(99));
    }

    @Test
    public void formatNumberUsesRequestedDecimals() {
        assertEquals("3.14", GeoUtils.formatNumber(3.14159, 2));
        assertEquals("10.0", GeoUtils.formatNumber(10.0, 1));
    }
}
