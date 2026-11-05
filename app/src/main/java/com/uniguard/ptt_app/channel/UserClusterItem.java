package com.uniguard.ptt_app.channel;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import com.google.android.gms.maps.model.LatLng;
import com.google.maps.android.clustering.ClusterItem;
import com.uniguard.ptt_app.data.models.User;

/** A user on the map, as an item the {@link com.google.maps.android.clustering.ClusterManager} can group. */
record UserClusterItem(@NonNull User user, @NonNull LatLng position, @Nullable String title)
        implements ClusterItem {

    @NonNull
    @Override
    public LatLng getPosition() {
        return position;
    }

    @Nullable
    @Override
    public String getTitle() {
        return title;
    }

    @Nullable
    @Override
    public String getSnippet() {
        return null;
    }

    @NonNull
    @Override
    public Float getZIndex() {
        return 0f;
    }
}
