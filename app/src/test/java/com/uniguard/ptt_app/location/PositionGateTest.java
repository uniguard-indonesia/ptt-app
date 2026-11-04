package com.uniguard.ptt_app.location;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

public class PositionGateTest {
    @Test
    public void distance_knownValues() {
        assertEquals(0.0, GeoMath.distanceMeters(-6.2, 106.8, -6.2, 106.8), 0.001);
        // 0.001 degrees of latitude is about 111 m
        assertEquals(111.19, GeoMath.distanceMeters(0, 0, 0.001, 0), 0.5);
        // Jakarta to Bandung is roughly 116 km
        assertEquals(116_000, GeoMath.distanceMeters(-6.2088, 106.8456, -6.9175, 107.6191), 3_000);
    }

    @Test
    public void firstFixIsAlwaysSent() {
        assertTrue(PositionGate.shouldSend(null, null, -6.2, 106.8));
    }

    @Test
    public void movementUnder50mIsNotSent() {
        // ~11 m north
        assertFalse(PositionGate.shouldSend(-6.2, 106.8, -6.2 + 0.0001, 106.8));
        assertFalse(PositionGate.shouldSend(-6.2, 106.8, -6.2, 106.8));
    }

    @Test
    public void movementOver50mIsSent() {
        // ~111 m north
        assertTrue(PositionGate.shouldSend(-6.2, 106.8, -6.2 + 0.001, 106.8));
    }
}
