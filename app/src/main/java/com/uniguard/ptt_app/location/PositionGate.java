package com.uniguard.ptt_app.location;

import androidx.annotation.Nullable;

/** Decides whether a new fix is far enough from the last reported one to be worth sending. */
public final class PositionGate {
    /** A fix must be further than this from the last reported position to be sent. */
    public static final double MIN_DISTANCE_METERS = 50;

    private PositionGate() {
    }

    /** @param lastLat last reported latitude, or null if nothing was reported yet */
    public static boolean shouldSend(@Nullable Double lastLat, @Nullable Double lastLon,
                                     double lat, double lon) {
        if (lastLat == null || lastLon == null) {
            return true;
        }
        return GeoMath.distanceMeters(lastLat, lastLon, lat, lon) > MIN_DISTANCE_METERS;
    }
}
