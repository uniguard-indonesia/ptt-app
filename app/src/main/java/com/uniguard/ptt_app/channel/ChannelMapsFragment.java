package com.uniguard.ptt_app.channel;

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
import com.google.android.material.floatingactionbutton.FloatingActionButton;
import com.google.android.material.progressindicator.LinearProgressIndicator;

import java.util.List;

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

    /** The camera is only moved automatically for the first data set; after that the user is in control. */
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
        FloatingActionButton refresh = view.findViewById(R.id.map_refresh_button);
        FloatingActionButton myLocation = view.findViewById(R.id.map_my_location_button);

        mapTypeButton.setOnClickListener(v -> viewModel.toggleMapType());
        refresh.setOnClickListener(v -> viewModel.refresh());
        myLocation.setOnClickListener(v -> focusOnMe());

        viewModel.isLoading().observe(getViewLifecycleOwner(), loading -> {
            progress.setVisibility(loading ? View.VISIBLE : View.INVISIBLE);
            refresh.setEnabled(!loading);
        });
        viewModel.getMapType().observe(getViewLifecycleOwner(), this::applyMapType);
        viewModel.getUsers().observe(getViewLifecycleOwner(), users -> renderMarkers());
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
        super.onDestroyView();
    }

    @Override
    public void onMapReady(@NonNull GoogleMap googleMap) {
        map = googleMap;
        googleMap.getUiSettings().setMapToolbarEnabled(false);
        applyMapStyle(googleMap);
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
        Location me = viewModel.getMyLocation().getValue();

        map.clear();
        LatLngBounds.Builder bounds = new LatLngBounds.Builder();
        int count = 0;

        if (users != null) {
            for (User user : users) {
                LatLng point = pointOf(user);
                if (point == null) continue;
                Marker marker = map.addMarker(new MarkerOptions()
                        .position(point)
                        .title(displayName(user)));
                if (marker != null) {
                    marker.setTag(user);
                }
                bounds.include(point);
                count++;
            }
        }
        if (me != null) {
            LatLng here = new LatLng(me.getLatitude(), me.getLongitude());
            map.addMarker(new MarkerOptions()
                    .position(here)
                    .title(getString(R.string.maps_you))
                    .icon(BitmapDescriptorFactory.defaultMarker(BitmapDescriptorFactory.HUE_AZURE)));
            bounds.include(here);
            count++;
        }

        if (!cameraPlaced && count > 0) {
            cameraPlaced = true;
            if (count == 1) {
                map.moveCamera(CameraUpdateFactory.newLatLngZoom(me != null
                        ? new LatLng(me.getLatitude(), me.getLongitude()) : firstPoint(users), DEFAULT_ZOOM));
            } else {
                try {
                    map.moveCamera(CameraUpdateFactory.newLatLngBounds(bounds.build(), FIT_PADDING_PX));
                } catch (IllegalStateException e) {
                    // The map has no size yet: fall back to a plain centre on our own position.
                    LatLng target = me != null ? new LatLng(me.getLatitude(), me.getLongitude()) : firstPoint(users);
                    if (target != null) map.moveCamera(CameraUpdateFactory.newLatLngZoom(target, DEFAULT_ZOOM));
                }
            }
        }
    }

    private void focusOnMe() {
        Location me = viewModel.getMyLocation().getValue();
        if (map == null || me == null) {
            Toast.makeText(requireContext(), R.string.maps_location_unavailable, Toast.LENGTH_SHORT).show();
            return;
        }
        map.animateCamera(CameraUpdateFactory.newLatLngZoom(new LatLng(me.getLatitude(), me.getLongitude()), DEFAULT_ZOOM));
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
