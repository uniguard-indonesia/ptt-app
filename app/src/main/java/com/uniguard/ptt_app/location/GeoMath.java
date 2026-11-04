package com.uniguard.ptt_app.location;

/** Pure geo helpers (no Android dependency, so they can be unit-tested on the JVM). */
public final class GeoMath {
    private static final double EARTH_RADIUS_M = 6_371_000.0;

    private GeoMath() {
    }

    /** Great-circle distance in metres (haversine). */
    public static double distanceMeters(double lat1, double lon1, double lat2, double lon2) {
        double dLat = Math.toRadians(lat2 - lat1);
        double dLon = Math.toRadians(lon2 - lon1);
        double a = Math.sin(dLat / 2) * Math.sin(dLat / 2)
                + Math.cos(Math.toRadians(lat1)) * Math.cos(Math.toRadians(lat2))
                * Math.sin(dLon / 2) * Math.sin(dLon / 2);
        return 2 * EARTH_RADIUS_M * Math.asin(Math.min(1.0, Math.sqrt(a)));
    }
}
