package com.uniguard.ptt_app.channel;

import android.content.Context;

import androidx.annotation.NonNull;

import com.google.android.gms.maps.GoogleMap;
import com.google.android.material.color.MaterialColors;
import com.google.maps.android.clustering.ClusterManager;
import com.google.maps.android.clustering.view.DefaultClusterRenderer;
import com.uniguard.ptt_app.R;

/** Draws clusters in the app's primary colour (light and dark) and groups from two users up. */
final class UserClusterRenderer extends DefaultClusterRenderer<UserClusterItem> {
    private static final int MIN_CLUSTER_SIZE = 3;

    private final int clusterColor;

    UserClusterRenderer(@NonNull Context context, @NonNull GoogleMap map,
                        @NonNull ClusterManager<UserClusterItem> manager) {
        super(context, map, manager);
        setMinClusterSize(MIN_CLUSTER_SIZE);
        clusterColor = MaterialColors.getColor(context, androidx.appcompat.R.attr.colorPrimary, 0xFF3949AB);
    }

    @Override
    public int getColor(int clusterSize) {
        return clusterColor;
    }

    @Override
    public int getClusterTextAppearance(int clusterSize) {
        return R.style.TextAppearance_Ptt_ClusterCount;
    }
}
