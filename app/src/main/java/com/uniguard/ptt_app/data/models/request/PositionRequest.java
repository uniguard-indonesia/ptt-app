package com.uniguard.ptt_app.data.models.request;

/** A position to report. Coordinates are decimal degrees as strings, as the backend expects. */
public class PositionRequest {
    private final String latitude;
    private final String longitude;

    public PositionRequest(String latitude, String longitude) {
        this.latitude = latitude;
        this.longitude = longitude;
    }

    public String getLatitude() {
        return latitude;
    }

    public String getLongitude() {
        return longitude;
    }
}
