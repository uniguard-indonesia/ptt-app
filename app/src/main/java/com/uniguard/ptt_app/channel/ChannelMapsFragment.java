package com.uniguard.ptt_app.channel;

import com.uniguard.ptt_app.channel.viewmodel.MapsViewModel;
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

import java.util.HashMap;
import java.util.List;
import java.util.Map;

import com.uniguard.ptt_app.Constants;
import com.uniguard.ptt_app.R;
import com.uniguard.ptt_app.data.models.Position;
import com.uniguard.ptt_app.data.models.User;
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

    /** Markers of the users currently on the map, by user id. */
    private final Map<Integer, Marker> markers = new HashMap<>();

    /** The camera is only placed automatically for the first data set (on the signed-in user, else all users); after that the user is in control. */
    private boolean cameraPlaced;

    @Override
    public void onCreate(@Nullable Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        viewModel = new ViewModelProvider(this).get(MapsViewModel.class);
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

        SupportMapFragment mapFragment = (SupportMapFragment) getChildFragmentManager().findFragmentById(R.id.maps);
        if (mapFragment != null) {
            mapFragment.getMapAsync(this);
        }
        return view;
    }

    @Override
    public void onDestroyView() {
        map = null; // do not touch the map after the view is gone
        markers.clear();
        super.onDestroyView();
    }

    @Override
    public void onMapReady(@NonNull GoogleMap googleMap) {
        map = googleMap;
        googleMap.getUiSettings().setMapToolbarEnabled(false);
        applyMapStyle(googleMap);
        googleMap.setOnMapClickListener(point -> viewModel.clearSelection());
        googleMap.setOnMarkerClickListener(marker -> {
            Object tag = marker.getTag();
            if (tag instanceof User) {
                googleMap.animateCamera(CameraUpdateFactory.newLatLng(marker.getPosition()));
                UserDetailBottomSheet.newInstance((User) tag)
                        .show(getChildFragmentManager(), "user_detail");
                return true;
            }
            return false;
        });
        applyMapType(viewModel.getMapType().getValue());
        renderMarkers();
        viewModel.loadPositions();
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
        if (map == null) return;
        List<User> users = viewModel.getUsers().getValue();

        map.clear();
        markers.clear();
        Integer selectedId = viewModel.getSelectedUserId().getValue();
        LatLngBounds.Builder bounds = new LatLngBounds.Builder();
        int count = 0;

        if (users != null) {
            for (User user : users) {
                LatLng point = pointOf(user);
                if (point == null) continue;
                boolean selected = selectedId != null && selectedId == user.getId();
                MarkerOptions options = new MarkerOptions()
                        .position(point)
                        .title(displayName(user))
                        .zIndex(selected ? 1f : 0f);
                if (selected) {
                    options.icon(BitmapDescriptorFactory.defaultMarker(BitmapDescriptorFactory.HUE_ORANGE));
                }
                Marker marker = map.addMarker(options);
                if (marker != null) {
                    marker.setTag(user);
                    markers.put(user.getId(), marker);
                    if (selected) {
                        marker.showInfoWindow();
                    }
                }
                bounds.include(point);
                count++;
            }
        }
        if (!cameraPlaced && count > 0) {
            cameraPlaced = true;
            Marker own = findOwnMarker();
            if (own != null) {
                // Start on the signed-in user, not on the whole group.
                map.moveCamera(CameraUpdateFactory.newLatLngZoom(own.getPosition(), DEFAULT_ZOOM));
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

    /** Moves the camera to a user's marker and opens its label. */
    private void focusOnUser(int userId) {
        Marker marker = markers.get(userId);
        if (map == null) return;
        if (marker == null) {
            Toast.makeText(requireContext(), R.string.maps_user_no_location, Toast.LENGTH_SHORT).show();
            return;
        }
        float zoom = Math.max(map.getCameraPosition().zoom, 16f);
        map.animateCamera(CameraUpdateFactory.newLatLngZoom(marker.getPosition(), zoom));
        marker.showInfoWindow();
    }

    /**
     * Centres on the signed-in user's position as the server knows it (the same marker everyone
     * else sees), or on the device location if the server has none yet.
     */
    private void focusOnMe() {
        if (map == null) return;
        Marker own = findOwnMarker();
        if (own != null) {
            map.animateCamera(CameraUpdateFactory.newLatLngZoom(own.getPosition(), DEFAULT_ZOOM));
            own.showInfoWindow();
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
    private Marker findOwnMarker() {
        String email = PreferenceManager.getDefaultSharedPreferences(requireContext())
                .getString(Constants.PREF_EMAIL, null);
        if (email == null) return null;
        for (Marker marker : markers.values()) {
            Object tag = marker.getTag();
            if (tag instanceof User && email.equalsIgnoreCase(((User) tag).getEmail())) {
                return marker;
            }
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
