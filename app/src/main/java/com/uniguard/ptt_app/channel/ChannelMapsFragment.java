package com.uniguard.ptt_app.channel;

import com.uniguard.ptt_app.channel.viewmodel.MapsViewModel;
import android.annotation.SuppressLint;
import android.content.res.Configuration;
import android.location.Location;
import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.lifecycle.ViewModelProvider;
import androidx.preference.PreferenceManager;

import com.google.android.gms.maps.CameraUpdateFactory;
import com.google.android.gms.maps.GoogleMap;
import com.google.android.gms.maps.OnMapReadyCallback;
import com.google.android.gms.maps.SupportMapFragment;
import com.google.android.gms.maps.model.BitmapDescriptorFactory;
import com.google.android.gms.maps.model.LatLng;
import com.google.android.gms.maps.model.LatLngBounds;
import com.google.android.gms.maps.model.MapStyleOptions;
import com.google.android.gms.maps.model.Marker;
import com.google.android.gms.maps.model.MarkerOptions;
import com.google.android.material.chip.Chip;
import com.google.android.material.floatingactionbutton.FloatingActionButton;
import com.google.android.material.progressindicator.LinearProgressIndicator;
import com.google.maps.android.clustering.ClusterManager;
import com.google.maps.android.collections.MarkerManager;

import java.util.List;

import com.uniguard.ptt_app.Constants;
import com.uniguard.ptt_app.R;
import com.uniguard.ptt_app.data.models.Position;
import com.uniguard.ptt_app.data.models.User;
import com.uniguard.ptt_app.location.LocationProvider;
import com.uniguard.ptt_app.util.HumlaServiceFragment;

/** Map of all users. Renders {@link MapsViewModel}; all loading and location logic lives there. */
public class ChannelMapsFragment extends HumlaServiceFragment implements OnMapReadyCallback {
    private static final float DEFAULT_ZOOM = 14f;
    private static final int FIT_PADDING_PX = 120;

    private MapsViewModel viewModel;
    private GoogleMap map;
    private FloatingActionButton mapTypeButton;
    private LinearProgressIndicator progress;
    private Chip userCountChip;

    /** Groups nearby users into clusters; the selected user is kept out of it, see {@link #renderMarkers()}. */
    private ClusterManager<UserClusterItem> clusterManager;
    /** Holds the one marker of the selected user (never clustered, so it can always be focused). */
    private MarkerManager.Collection selectedCollection;
    private Marker selectedMarker;

    /** The camera is only placed automatically for the first data set (on the signed-in user, else all users); after that the user is in control. */
    private boolean cameraPlaced;

    @Override
    public void onCreate(@Nullable Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        viewModel = new ViewModelProvider(requireActivity()).get(MapsViewModel.class);
    }

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container, @Nullable Bundle savedInstanceState) {
        View view = inflater.inflate(R.layout.fragment_map, container, false);
        cameraPlaced = false;

        progress = view.findViewById(R.id.map_progress);
        mapTypeButton = view.findViewById(R.id.map_type_button);
        FloatingActionButton reload = view.findViewById(R.id.map_reload_button);
        FloatingActionButton upload = view.findViewById(R.id.map_upload_button);
        FloatingActionButton myLocation = view.findViewById(R.id.map_my_location_button);
        userCountChip = view.findViewById(R.id.map_user_count);
        userCountChip.setOnClickListener(v -> {
            if (getChildFragmentManager().findFragmentByTag("user_list") == null) {
                new UserListBottomSheet().show(getChildFragmentManager(), "user_list");
            }
        });

        mapTypeButton.setOnClickListener(v -> viewModel.toggleMapType());
        reload.setOnClickListener(v -> viewModel.reloadPositions());
        upload.setOnClickListener(v -> viewModel.uploadLocation());
        myLocation.setOnClickListener(v -> focusOnMe());

        viewModel.isLoading().observe(getViewLifecycleOwner(), loading -> {
            progress.setVisibility(loading ? View.VISIBLE : View.INVISIBLE);
            reload.setEnabled(!loading);
            upload.setEnabled(!loading);
        });
        viewModel.getMapType().observe(getViewLifecycleOwner(), this::applyMapType);
        viewModel.getUsers().observe(getViewLifecycleOwner(), users -> {
            int count = users == null ? 0 : users.size();
            userCountChip.setText(getResources().getQuantityString(R.plurals.maps_user_count, count, count));
            renderMarkers();
        });
        viewModel.getSelectedUserId().observe(getViewLifecycleOwner(), id -> renderMarkers());
        viewModel.getFocusUser().observe(getViewLifecycleOwner(), event -> {
            Integer id = event == null ? null : event.consume();
            if (id != null) focusOnUser(id);
        });
        viewModel.getMyLocation().observe(getViewLifecycleOwner(), location -> renderMarkers());
        viewModel.getMessage().observe(getViewLifecycleOwner(), event -> {
            String text = event == null ? null : event.consume();
            if (text != null) {
                Toast.makeText(requireContext(), text, Toast.LENGTH_SHORT).show();
            }
        });

        if (!LocationProvider.isGoogleServicesAvailable(requireContext())) {
            // No Google Play services: the map cannot work, but the user list and uploads still do.
            view.findViewById(R.id.maps).setVisibility(View.GONE);
            view.findViewById(R.id.map_unavailable).setVisibility(View.VISIBLE);
            mapTypeButton.setVisibility(View.GONE);
            myLocation.setVisibility(View.GONE);
            viewModel.loadPositions();
            return view;
        }

        SupportMapFragment mapFragment = (SupportMapFragment) getChildFragmentManager().findFragmentById(R.id.maps);
        if (mapFragment != null) {
            mapFragment.getMapAsync(this);
        }
        return view;
    }

    @Override
    public void onDestroyView() {
        map = null; // do not touch the map after the view is gone
        clusterManager = null;
        selectedCollection = null;
        selectedMarker = null;
        super.onDestroyView();
    }

    @Override
    public void onMapReady(@NonNull GoogleMap googleMap) {
        map = googleMap;
        googleMap.getUiSettings().setMapToolbarEnabled(false);
        applyMapStyle(googleMap);
        googleMap.setOnMapClickListener(point -> viewModel.clearSelection());
        setUpClustering(googleMap);
        applyMapType(viewModel.getMapType().getValue());
        renderMarkers();
        viewModel.loadPositions();
    }

    // The map's marker listener is handed to the ClusterManager, which is the supported way to use
    // it; every marker click is routed back through the manager's own listeners below.
    @SuppressLint("PotentialBehaviorOverride")
    private void setUpClustering(@NonNull GoogleMap googleMap) {
        clusterManager = new ClusterManager<>(requireContext(), googleMap);
        clusterManager.setRenderer(new UserClusterRenderer(requireContext(), googleMap, clusterManager));
        googleMap.setOnCameraIdleListener(clusterManager);
        googleMap.setOnMarkerClickListener(clusterManager);

        clusterManager.setOnClusterItemClickListener(item -> {
            showUserDetail(item.user(), item.getPosition());
            return true;
        });
        // Tapping a cluster zooms in until its users separate.
        clusterManager.setOnClusterClickListener(cluster -> {
            LatLngBounds.Builder bounds = new LatLngBounds.Builder();
            for (UserClusterItem item : cluster.getItems()) {
                bounds.include(item.getPosition());
            }
            googleMap.animateCamera(CameraUpdateFactory.newLatLngBounds(bounds.build(), FIT_PADDING_PX));
            return true;
        });

        selectedCollection = clusterManager.getMarkerManager().newCollection();
        selectedCollection.setOnMarkerClickListener(marker -> {
            Object tag = marker.getTag();
            if (tag instanceof User) {
                showUserDetail((User) tag, marker.getPosition());
                return true;
            }
            return false;
        });
    }

    private void showUserDetail(@NonNull User user, @NonNull LatLng position) {
        if (map != null) {
            map.animateCamera(CameraUpdateFactory.newLatLng(position));
        }
        UserDetailBottomSheet.newInstance(user).show(getChildFragmentManager(), "user_detail");
    }

    /**
     * Hides Google's own places and transit, so only our markers show, and follows the app's
     * light/dark mode. Styles apply to the normal map; the hybrid (satellite) type ignores them.
     */
    private void applyMapStyle(@NonNull GoogleMap googleMap) {
        boolean dark = (getResources().getConfiguration().uiMode & Configuration.UI_MODE_NIGHT_MASK)
                == Configuration.UI_MODE_NIGHT_YES;
        googleMap.setMapStyle(MapStyleOptions.loadRawResourceStyle(requireContext(),
                dark ? R.raw.map_style_dark : R.raw.map_style_light));
    }

    private void applyMapType(@Nullable Integer type) {
        if (type == null) return;
        if (map != null) {
            map.setMapType(type);
        }
        if (mapTypeButton != null) {
            mapTypeButton.setImageResource(type == GoogleMap.MAP_TYPE_HYBRID
                    ? R.drawable.ic_map_fill : R.drawable.ic_map_outlined);
        }
    }

    private void renderMarkers() {
        if (map == null || clusterManager == null) return;
        List<User> users = viewModel.getUsers().getValue();

        clusterManager.clearItems();
        selectedCollection.clear();
        selectedMarker = null;
        Integer selectedId = viewModel.getSelectedUserId().getValue();
        LatLngBounds.Builder bounds = new LatLngBounds.Builder();
        int count = 0;

        if (users != null) {
            for (User user : users) {
                LatLng point = pointOf(user);
                if (point == null) continue;
                if (selectedId != null && selectedId == user.getId()) {
                    // Highlighted and outside the clusters, so it is always visible and focusable.
                    Marker marker = selectedCollection.addMarker(new MarkerOptions()
                            .position(point)
                            .title(displayName(user))
                            .zIndex(1f)
                            .icon(BitmapDescriptorFactory.defaultMarker(BitmapDescriptorFactory.HUE_ORANGE)));
                    if (marker != null) {
                        marker.setTag(user);
                        marker.showInfoWindow();
                        selectedMarker = marker;
                    }
                } else {
                    clusterManager.addItem(new UserClusterItem(user, point, displayName(user)));
                }
                bounds.include(point);
                count++;
            }
        }
        clusterManager.cluster();

        if (!cameraPlaced && count > 0) {
            cameraPlaced = true;
            User own = findOwnUser();
            LatLng ownPoint = pointOf(own);
            if (ownPoint != null) {
                // Start on the signed-in user, not on the whole group.
                map.moveCamera(CameraUpdateFactory.newLatLngZoom(ownPoint, DEFAULT_ZOOM));
            } else if (count == 1) {
                map.moveCamera(CameraUpdateFactory.newLatLngZoom(firstPoint(users), DEFAULT_ZOOM));
            } else {
                try {
                    map.moveCamera(CameraUpdateFactory.newLatLngBounds(bounds.build(), FIT_PADDING_PX));
                } catch (IllegalStateException e) {
                    // The map has no size yet: fall back to a plain centre on the first user.
                    LatLng target = firstPoint(users);
                    if (target != null) map.moveCamera(CameraUpdateFactory.newLatLngZoom(target, DEFAULT_ZOOM));
                }
            }
        }
    }

    /** Moves the camera to a user and opens the label of the selected marker. */
    private void focusOnUser(int userId) {
        if (map == null) return;
        LatLng point = pointOf(findUser(userId));
        if (point == null) {
            Toast.makeText(requireContext(), R.string.maps_user_no_location, Toast.LENGTH_SHORT).show();
            return;
        }
        float zoom = Math.max(map.getCameraPosition().zoom, 16f);
        map.animateCamera(CameraUpdateFactory.newLatLngZoom(point, zoom));
        if (selectedMarker != null) {
            selectedMarker.showInfoWindow();
        }
    }

    /**
     * Centres on the signed-in user's position as the server knows it (the same marker everyone
     * else sees), or on the device location if the server has none yet.
     */
    private void focusOnMe() {
        if (map == null) return;
        User own = findOwnUser();
        if (pointOf(own) != null) {
            viewModel.selectUser(own.getId()); // highlights it and focuses the camera
            return;
        }
        Location me = viewModel.getMyLocation().getValue();
        if (me == null) {
            Toast.makeText(requireContext(), R.string.maps_location_unavailable, Toast.LENGTH_SHORT).show();
            return;
        }
        map.animateCamera(CameraUpdateFactory.newLatLngZoom(new LatLng(me.getLatitude(), me.getLongitude()), DEFAULT_ZOOM));
    }

    @Nullable
    private User findUser(int userId) {
        List<User> users = viewModel.getUsers().getValue();
        if (users == null) return null;
        for (User user : users) {
            if (user.getId() == userId) return user;
        }
        return null;
    }

    @Nullable
    private User findOwnUser() {
        String email = PreferenceManager.getDefaultSharedPreferences(requireContext())
                .getString(Constants.PREF_EMAIL, null);
        List<User> users = viewModel.getUsers().getValue();
        if (email == null || users == null) return null;
        for (User user : users) {
            if (email.equalsIgnoreCase(user.getEmail())) return user;
        }
        return null;
    }

    @Nullable
    private static LatLng firstPoint(@Nullable List<User> users) {
        if (users == null) return null;
        for (User user : users) {
            LatLng point = pointOf(user);
            if (point != null) return point;
        }
        return null;
    }

    /** A user's coordinates, or null if missing or malformed. */
    @Nullable
    static LatLng pointOf(@Nullable User user) {
        if (user == null) return null;
        Position position = user.getPosition();
        if (position == null || position.getLatitude() == null || position.getLongitude() == null) {
            return null;
        }
        try {
            return new LatLng(Double.parseDouble(position.getLatitude()), Double.parseDouble(position.getLongitude()));
        } catch (NumberFormatException e) {
            return null;
        }
    }

    private static String displayName(User user) {
        return user.getName() != null && !user.getName().isEmpty() ? user.getName() : user.getEmail();
    }
}
