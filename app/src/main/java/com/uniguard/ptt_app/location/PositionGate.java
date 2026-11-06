package com.uniguard.ptt_app.location;

import androidx.annotation.Nullable;

/** Decides whether a new fix is worth sending: it moved enough, or it has been quiet for too long. */
public final class PositionGate {
    /** A fix must be further than this from the last reported position to count as movement. */
    public static final double MIN_DISTANCE_METERS = 50;

    /** While moving, reports are at least this far apart. */
    public static final long MIN_MOVING_INTERVAL_MS = 2 * 60 * 1000L;

    /** Even a device that does not move reports again after this long, so the server knows it is alive. */
    public static final long HEARTBEAT_MS = 15 * 60 * 1000L;

    /** A tick may land a little early; this much slack keeps a due report from slipping to the next tick. */
    private static final long SLACK_MS = 30 * 1000L;

    private PositionGate() {
    }

    /** @param lastLat last reported latitude, or null if nothing was reported yet */
    public static boolean hasMoved(@Nullable Double lastLat, @Nullable Double lastLon,
                                   double lat, double lon) {
        if (lastLat == null || lastLon == null) {
            return true;
        }
        return GeoMath.distanceMeters(lastLat, lastLon, lat, lon) > MIN_DISTANCE_METERS;
    }

    /** Distance only, ignoring time; kept for callers that have no send history. */
    public static boolean shouldSend(@Nullable Double lastLat, @Nullable Double lastLon,
                                     double lat, double lon) {
        return hasMoved(lastLat, lastLon, lat, lon);
    }

    /**
     * Moving: send, but not more often than {@link #MIN_MOVING_INTERVAL_MS}. Standing still: send
     * only once {@link #HEARTBEAT_MS} have passed since the last report.
     *
     * @param millisSinceLastSend time since the last report reached the server, or
     *                            {@link Long#MAX_VALUE} if none did yet
     */
    public static boolean shouldSend(@Nullable Double lastLat, @Nullable Double lastLon,
                                     double lat, double lon, long millisSinceLastSend) {
        if (millisSinceLastSend == Long.MAX_VALUE) {
            return true;
        }
        long needed = hasMoved(lastLat, lastLon, lat, lon) ? MIN_MOVING_INTERVAL_MS : HEARTBEAT_MS;
        return millisSinceLastSend >= needed - SLACK_MS;
    }
}
