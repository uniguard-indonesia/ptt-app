package com.uniguard.ptt_app.channel;

import android.Manifest;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.location.Location;
import android.location.LocationManager;
import android.os.Bundle;
import androidx.preference.PreferenceManager;
import android.util.Log;
import android.view.LayoutInflater;
import android.view.Menu;
import android.view.MenuInflater;
import android.view.MenuItem;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.core.app.ActivityCompat;

import com.google.android.gms.location.FusedLocationProviderClient;
import com.google.android.gms.location.LocationServices;
import com.google.android.gms.location.Priority;
import com.google.android.gms.maps.CameraUpdateFactory;
import com.google.android.gms.maps.GoogleMap;
import com.google.android.gms.maps.OnMapReadyCallback;
import com.google.android.gms.maps.SupportMapFragment;
import com.google.android.gms.maps.model.LatLng;
import com.google.android.gms.maps.model.Marker;
import com.google.android.gms.maps.model.MarkerOptions;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;

import java.text.ParseException;
import java.text.SimpleDateFormat;
import java.util.Locale;
import java.util.Objects;
import java.util.TimeZone;

import com.uniguard.ptt_app.Constants;
import com.uniguard.ptt_app.R;
import com.uniguard.ptt_app.data.models.User;
import com.uniguard.ptt_app.data.models.request.PositionRequest;
import com.uniguard.ptt_app.data.models.response.DefaultListResponse;
import com.uniguard.ptt_app.data.models.response.PositionResponse;
import com.uniguard.ptt_app.repository.PositionRepository;
import com.uniguard.ptt_app.util.HumlaServiceFragment;
import com.uniguard.ptt_app.util.LocationUtils;
import com.uniguard.ptt_app.util.PreferenceLocationHelper;

public class ChannelMapsFragment extends HumlaServiceFragment implements OnMapReadyCallback {
    private int currentMapType = 1;
    private GoogleMap gMap;
    private PositionRepository positionRepository;
    private SharedPreferences preferences;

    @Override
    public void onCreate(@Nullable Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        positionRepository = new PositionRepository();
        preferences = PreferenceManager.getDefaultSharedPreferences(getActivity());
        setHasOptionsMenu(true);
    }

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container, @Nullable Bundle savedInstanceState) {
        View view = inflater.inflate(R.layout.fragment_map, container, false);

        SupportMapFragment mapFragment = (SupportMapFragment) getChildFragmentManager().findFragmentById(R.id.maps);
        if (mapFragment != null) {
            mapFragment.getMapAsync(this);
        }

        return view;
    }

    @Override
    public void onCreateOptionsMenu(@NonNull Menu menu, @NonNull MenuInflater inflater) {
        inflater.inflate(R.menu.fragment_map, menu);
    }

    @Override
    public boolean onOptionsItemSelected(@NonNull MenuItem item) {
        if (item.getItemId() == R.id.menu_map_type) {
            toggleMapType();
            updateMapTypeIcon(item);
            return true;
        } else if (item.getItemId() == R.id.menu_refresh_map) {
            refreshLocation();
            return true;
        }
        return super.onOptionsItemSelected(item);
    }

    @Override
    public void onMapReady(GoogleMap googleMap) {
        this.gMap = googleMap;
        googleMap.setMapType(this.currentMapType);
        googleMap.setOnMarkerClickListener(marker -> {
            Object tag = marker.getTag();
            if (tag instanceof User) {
                googleMap.animateCamera(CameraUpdateFactory.newLatLng(marker.getPosition()));
                showUserDetailDialog((User) tag);
                return true;
            }
            return false;
        });
        getPositions();
    }

    private void refreshLocation() {
        if (getContext() != null) {
            FusedLocationProviderClient fusedLocationClient = LocationServices.getFusedLocationProviderClient(getContext());

            // Check permissions (you may need to handle permission requests separately)
            if (ActivityCompat.checkSelfPermission(getContext(), Manifest.permission.ACCESS_FINE_LOCATION) != PackageManager.PERMISSION_GRANTED) {
                // Handle the case where permissions are not granted
                return;
            }

            fusedLocationClient.getCurrentLocation(Priority.PRIORITY_HIGH_ACCURACY, null)
                .addOnSuccessListener(location -> {
                    if (location != null) {
                        if (LocationUtils.isMockLocation(location)) {
                            Log.d("ChannelMapsFragment", "Unable to get location.");
                            Toast.makeText(getContext(), "Cannot update location with mocked location or fake GPS.", Toast.LENGTH_LONG).show();
                        } else {
                            double latitude = location.getLatitude();
                            double longitude = location.getLongitude();

                            // Save the location to SharedPreferences
                            PreferenceLocationHelper.saveLocation(getContext(), latitude, longitude);
                            updateMap(latitude, longitude);

                            Location lastLocation = PreferenceLocationHelper.getLocation(getContext());
                            PositionRequest request = new PositionRequest(String.valueOf(lastLocation.getLatitude()), String.valueOf(lastLocation.getLongitude()));
                            updatePositionApiCall(request);
                        }
                    } else {
                        Log.d("ChannelMapsFragment", "Current location is null, trying fallback to last saved location.");
                        Location lastLocation = PreferenceLocationHelper.getLocation(getContext());
                        if (lastLocation != null && lastLocation.getLatitude() != 0.0 && lastLocation.getLongitude() != 0.0) {
                            PositionRequest request = new PositionRequest(String.valueOf(lastLocation.getLatitude()), String.valueOf(lastLocation.getLongitude()));
                            updatePositionApiCall(request);
                        } else {
                            Toast.makeText(getContext(), "Unable to retrieve location.", Toast.LENGTH_SHORT).show();
                            getPositions();
                        }
                    }
                })
                .addOnFailureListener(e -> {
                    Log.e("ChannelMapsFragment", "Error getting current location: " + e.getMessage());
                    Location lastLocation = PreferenceLocationHelper.getLocation(getContext());
                    if (lastLocation != null && lastLocation.getLatitude() != 0.0 && lastLocation.getLongitude() != 0.0) {
                        PositionRequest request = new PositionRequest(String.valueOf(lastLocation.getLatitude()), String.valueOf(lastLocation.getLongitude()));
                        updatePositionApiCall(request);
                    } else {
                        Toast.makeText(getContext(), "Error getting location: " + e.getMessage(), Toast.LENGTH_SHORT).show();
                        getPositions();
                    }
                });
        }
    }


    private void toggleMapType() {
        if (this.currentMapType == 1) {
            this.currentMapType = GoogleMap.MAP_TYPE_HYBRID;
        } else {
            this.currentMapType = GoogleMap.MAP_TYPE_NORMAL;
        }
        this.gMap.setMapType(this.currentMapType);
        this.preferences.edit().putInt(Constants.MAP_TYPE_PREF, this.currentMapType).apply();
    }

    private void updateMapTypeIcon(MenuItem menuItem) {
        if (currentMapType == GoogleMap.MAP_TYPE_HYBRID) {
            menuItem.setIcon(R.drawable.ic_map_fill);
        } else if (currentMapType == GoogleMap.MAP_TYPE_NORMAL) {
            menuItem.setIcon(R.drawable.ic_map_outlined);
        }
    }

    private void updateMap(double latitude, double longitude) {
        SupportMapFragment mapFragment = (SupportMapFragment) getChildFragmentManager().findFragmentById(R.id.maps);
        if (mapFragment != null) {
            mapFragment.getMapAsync(googleMap -> {
                LatLng location = new LatLng(latitude, longitude);
                googleMap.clear();
                googleMap.addMarker(new MarkerOptions().position(location).title("Uniguard ID"));
                googleMap.moveCamera(CameraUpdateFactory.newLatLngZoom(location, 14));
            });
        }
    }

    private void updatePositionApiCall(PositionRequest request) {
        String token = preferences.getString(Constants.PREF_TOKEN, null);
        positionRepository.updatePosition(token, request, new PositionRepository.UpdatePositionCallback() {
            @Override
            public void onSuccess(PositionResponse response) {
                getPositions();
                Toast.makeText(getContext(), response.getMessage(), Toast.LENGTH_SHORT).show();
            }

            @Override
            public void onError(Throwable t) {
                Log.e("updatePositionApiCall", "onError: " + t.getMessage());
            }
        });
    }

    private void getPositions() {
        String token = preferences.getString(Constants.PREF_TOKEN, null);
        positionRepository.getPositions(token, new PositionRepository.GetPositionsCallback() {
            @Override
            public void onSuccess(DefaultListResponse<User> response) {
                SupportMapFragment mapFragment = (SupportMapFragment) getChildFragmentManager().findFragmentById(R.id.maps);
                if (mapFragment != null) {
                    mapFragment.getMapAsync(googleMap -> {
                        googleMap.clear();
                        for (User user : response.getData()) {
                            if (user == null || user.getPosition() == null || 
                                    user.getPosition().getLatitude() == null || user.getPosition().getLongitude() == null) {
                                continue;
                            }
                            String latitudeStr = user.getPosition().getLatitude();
                            String longitudeStr = user.getPosition().getLongitude();

                            double latitude = Double.parseDouble(latitudeStr);
                            double longitude = Double.parseDouble(longitudeStr);

                            LatLng location = new LatLng(latitude, longitude);
                            Marker marker = googleMap.addMarker(new MarkerOptions().position(location)
                                    .title(user.getName() != null && !user.getName().isEmpty() ? user.getName() : user.getEmail())
                                    .snippet(convertDateFormat(user.getPosition().getCreatedAt(), user.getCode()))
                            );
                            if (marker != null) {
                                marker.setTag(user);
                            }
                        }
                        LatLng targetLocation = null;
                        if (isGpsEnabled()) {
                            Location lastLocation = PreferenceLocationHelper.getLocation(getContext());
                            targetLocation = new LatLng(lastLocation.getLatitude(), lastLocation.getLongitude());
                        }

                        if (targetLocation == null && !response.getData().isEmpty()) {
                            User firstUser = response.getData().get(0);
                            try {
                                double lat = Double.parseDouble(firstUser.getPosition().getLatitude());
                                double lon = Double.parseDouble(firstUser.getPosition().getLongitude());
                                targetLocation = new LatLng(lat, lon);
                            } catch (Exception e) {
                                e.printStackTrace();
                            }
                        }

                        if (targetLocation != null) {
                            googleMap.moveCamera(CameraUpdateFactory.newLatLngZoom(targetLocation, 14));
                        }
                    });
                }
            }

            @Override
            public void onError(Throwable t) {
                Log.e("GetPositions", "onError: " + t.getMessage());

            }
        });
    }

    public String convertDateFormat(String time, String code) {
        if (time == null || time.isEmpty()) {
            return "";
        }
        SimpleDateFormat simpleDateFormat = new SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss.SSSSSS'Z'", Locale.US);
        simpleDateFormat.setTimeZone(TimeZone.getTimeZone("UTC"));
        SimpleDateFormat simpleDateFormat2 = new SimpleDateFormat("dd MMMM yyyy, HH:mm", Locale.US);
        if (code != null && !code.isEmpty()) {
            simpleDateFormat2.setTimeZone(TimeZone.getTimeZone(code));
        } else {
            simpleDateFormat2.setTimeZone(TimeZone.getDefault());
        }
        try {
            java.util.Date parsedDate = simpleDateFormat.parse(time);
            if (parsedDate != null) {
                return simpleDateFormat2.format(parsedDate);
            }
            return "";
        } catch (ParseException e) {
            e.printStackTrace();
            return "";
        }
    }

    private void showUserDetailDialog(User user) {
        if (getContext() == null || user == null) return;

        String formattedTime = "";
        String latitude = "-";
        String longitude = "-";
        if (user.getPosition() != null) {
            formattedTime = convertDateFormat(user.getPosition().getCreatedAt(), user.getCode());
            latitude = user.getPosition().getLatitude() != null ? user.getPosition().getLatitude() : "-";
            longitude = user.getPosition().getLongitude() != null ? user.getPosition().getLongitude() : "-";
        }

        String message = getString(R.string.name) + ": " + (user.getName() != null && !user.getName().isEmpty() ? user.getName() : "-") + "\n" +
                getString(R.string.email) + ": " + user.getEmail() + "\n" +
                getString(R.string.timezone_code) + ": " + (user.getCode() != null ? user.getCode() : "-") + "\n" +
                getString(R.string.latitude) + ": " + latitude + "\n" +
                getString(R.string.longitude) + ": " + longitude + "\n" +
                getString(R.string.last_seen) + ": " + formattedTime;

        new MaterialAlertDialogBuilder(getContext())
                .setTitle(getString(R.string.user_details))
                .setMessage(message)
                .setPositiveButton(getString(R.string.close), null)
                .show();
    }

    private boolean isGpsEnabled() {
        if (getContext() == null) return false;
        LocationManager locationManager = (android.location.LocationManager) getContext().getSystemService(android.content.Context.LOCATION_SERVICE);
        return locationManager != null && locationManager.isProviderEnabled(android.location.LocationManager.GPS_PROVIDER);
    }

}
