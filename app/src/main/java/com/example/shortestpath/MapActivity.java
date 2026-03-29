package com.example.shortestpath;

import androidx.annotation.NonNull;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.app.ActivityCompat;
import androidx.core.content.ContextCompat;

import android.Manifest;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.location.Location;
import android.location.LocationListener;
import android.location.LocationManager;
import android.os.Bundle;
import android.os.Looper;
import android.preference.PreferenceManager;
import android.view.View;
import android.widget.Button;
import android.widget.ImageView;
import android.widget.TextView;
import android.widget.Toast;

import org.json.JSONArray;
import org.json.JSONObject;
import org.osmdroid.config.Configuration;
import org.osmdroid.util.GeoPoint;
import org.osmdroid.views.MapView;
import org.osmdroid.views.overlay.Marker;
import org.osmdroid.views.overlay.Polyline;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.net.HttpURLConnection;
import java.net.URLEncoder;
import java.net.URL;
import java.util.ArrayList;
import java.util.List;

public class MapActivity extends AppCompatActivity {

    private static final int REQ_LOCATION = 1001;

    private MapView mapView;
    private TextView tvRouteDetails;
    private Button btnStartNavigation;

    private String startAddress;
    private String viaAddresses;
    private String endAddress;
    private boolean useGpsStart;

    private GeoPoint currentLocation = null;

    private Marker currentMarker;
    private List<Marker> stopMarkers = new ArrayList<>();
    private Polyline routeLine;

    // Store route data for navigation
    private List<GeoPoint> currentRouteWaypoints;
    private List<GeoPoint> currentFullRoutePath;

    private LocationManager locationManager;
    private LocationListener locationListener;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        Configuration.getInstance().load(
                getApplicationContext(),
                PreferenceManager.getDefaultSharedPreferences(getApplicationContext())
        );

        setContentView(R.layout.activity_map);

        mapView = findViewById(R.id.mapView);
        tvRouteDetails = findViewById(R.id.tvRouteDetails);
        btnStartNavigation = findViewById(R.id.btnStartNavigation);

        mapView.setMultiTouchControls(true);

        // Center on Mumbai initially
        GeoPoint mumbaiCenter = new GeoPoint(19.0760, 72.8777);
        mapView.getController().setZoom(11.0);
        mapView.getController().setCenter(mumbaiCenter);

        // Read input from Home screen
        startAddress = getIntent().getStringExtra("startAddress");
        viaAddresses = getIntent().getStringExtra("viaAddresses");
        endAddress = getIntent().getStringExtra("endAddress");
        useGpsStart = getIntent().getBooleanExtra("useGpsStart", false);

        // Hide navigation button initially
        btnStartNavigation.setVisibility(View.GONE);

        // Navigation button click
        btnStartNavigation.setOnClickListener(v -> {
            if (currentRouteWaypoints == null || currentRouteWaypoints.size() < 2) {
                Toast.makeText(this, "No route available for navigation", Toast.LENGTH_SHORT).show();
                return;
            }
            launchNavigationActivity();
        });

        // Back button
        ImageView btnBack = findViewById(R.id.btnBack);
        btnBack.setOnClickListener(v -> {
            finish();
        });

        if (endAddress == null || endAddress.trim().isEmpty()) {
            tvRouteDetails.setText("Destination address is required.");
            return;
        }

        // Always try to get GPS for recenter and optional start
        setupLocation();

        // Try to compute route (will wait for GPS if needed)
        maybeStartRouteCalculation();
    }

    private void setupLocation() {
        locationManager = (LocationManager) getSystemService(Context.LOCATION_SERVICE);

        if (ContextCompat.checkSelfPermission(this, Manifest.permission.ACCESS_FINE_LOCATION)
                != PackageManager.PERMISSION_GRANTED) {
            ActivityCompat.requestPermissions(this,
                    new String[]{Manifest.permission.ACCESS_FINE_LOCATION},
                    REQ_LOCATION);
        } else {
            startLocationUpdates();
        }
    }

    private void startLocationUpdates() {
        try {
            // Try last known location first for faster initial fix
            try {
                Location last = locationManager.getLastKnownLocation(LocationManager.NETWORK_PROVIDER);
                if (last == null) {
                    last = locationManager.getLastKnownLocation(LocationManager.GPS_PROVIDER);
                }
                if (last != null) {
                    updateCurrentLocation(last);
                }
            } catch (SecurityException ignored) {}

            locationListener = new LocationListener() {
                @Override
                public void onLocationChanged(@NonNull Location location) {
                    updateCurrentLocation(location);
                }
            };

            if (locationManager.isProviderEnabled(LocationManager.GPS_PROVIDER)) {
                locationManager.requestLocationUpdates(
                        LocationManager.GPS_PROVIDER,
                        2000,
                        5,
                        locationListener,
                        Looper.getMainLooper()
                );
            } else if (locationManager.isProviderEnabled(LocationManager.NETWORK_PROVIDER)) {
                locationManager.requestLocationUpdates(
                        LocationManager.NETWORK_PROVIDER,
                        2000,
                        5,
                        locationListener,
                        Looper.getMainLooper()
                );
            }
        } catch (SecurityException e) {
            tvRouteDetails.setText("Location permission denied.");
        }
    }

    private void updateCurrentLocation(Location location) {
        currentLocation = new GeoPoint(location.getLatitude(), location.getLongitude());

        if (currentMarker == null) {
            currentMarker = new Marker(mapView);
            currentMarker.setAnchor(Marker.ANCHOR_CENTER, Marker.ANCHOR_BOTTOM);
            currentMarker.setTitle("My Location");
            mapView.getOverlays().add(currentMarker);
        }

        currentMarker.setPosition(currentLocation);
        mapView.getController().setCenter(currentLocation);
        mapView.getController().setZoom(15.0);
        mapView.invalidate();

        // If user chose GPS as start and route not yet drawn, try now
        maybeStartRouteCalculation();
    }

    private void maybeStartRouteCalculation() {
        // If we need GPS as start but don't have it yet, wait.
        if (useGpsStart && currentLocation == null) {
            tvRouteDetails.setText("Waiting for GPS fix to use as start location...");
            return;
        }

        // Start geocoding + routing in background
        tvRouteDetails.setText("Preparing route (geocoding addresses)...");

        new Thread(() -> {
            try {
                List<GeoPoint> waypoints = new ArrayList<>();

                // Determine start point
                GeoPoint startPoint;
                if (useGpsStart) {
                    startPoint = currentLocation;
                } else {
                    startPoint = geocodeAddress(startAddress);
                    if (startPoint == null) {
                        runOnUiThread(() -> tvRouteDetails.setText("Could not geocode start address."));
                        return;
                    }
                }
                waypoints.add(startPoint);

                // Intermediate stops (if any)
                if (viaAddresses != null && !viaAddresses.trim().isEmpty()) {
                    String[] parts = viaAddresses.split(",");
                    for (String raw : parts) {
                        String addr = raw.trim();
                        if (addr.isEmpty()) continue;
                        GeoPoint viaPt = geocodeAddress(addr);
                        if (viaPt != null) {
                            waypoints.add(viaPt);
                        }
                    }
                }

                // Destination
                GeoPoint endPoint = geocodeAddress(endAddress);
                if (endPoint == null) {
                    runOnUiThread(() -> tvRouteDetails.setText("Could not geocode destination address."));
                    return;
                }
                waypoints.add(endPoint);

                // Now we have start, via(s), end
                drawStopsMarkers(waypoints);
                fetchAndDrawRouteFromOSRM(waypoints);
            } catch (Exception e) {
                runOnUiThread(() -> tvRouteDetails.setText("Error preparing route: " + e.getMessage()));
            }
        }).start();
    }

    private GeoPoint geocodeAddress(String address) {
        try {
            String encoded = URLEncoder.encode(address, "UTF-8");
            String urlStr = "https://nominatim.openstreetmap.org/search?q="
                    + encoded + "&format=json&limit=1&addressdetails=0";

            URL url = new URL(urlStr);
            HttpURLConnection conn = (HttpURLConnection) url.openConnection();
            conn.setRequestMethod("GET");
            conn.setConnectTimeout(10000);
            conn.setReadTimeout(10000);
            conn.setRequestProperty("User-Agent", "SmartDeliveryPathFinder/1.0");

            int responseCode = conn.getResponseCode();
            if (responseCode != 200) {
                return null;
            }

            BufferedReader in = new BufferedReader(new InputStreamReader(conn.getInputStream()));
            StringBuilder response = new StringBuilder();
            String line;
            while ((line = in.readLine()) != null) {
                response.append(line);
            }
            in.close();

            JSONArray arr = new JSONArray(response.toString());
            if (arr.length() == 0) return null;

            JSONObject obj = arr.getJSONObject(0);
            double lat = obj.getDouble("lat");
            double lon = obj.getDouble("lon");

            return new GeoPoint(lat, lon);
        } catch (Exception e) {
            return null;
        }
    }

    private void drawStopsMarkers(List<GeoPoint> waypoints) {
        runOnUiThread(() -> {
            // Clear previous markers except current location
            for (Marker m : stopMarkers) {
                mapView.getOverlays().remove(m);
            }
            stopMarkers.clear();

            for (int i = 0; i < waypoints.size(); i++) {
                GeoPoint p = waypoints.get(i);
                Marker marker = new Marker(mapView);
                marker.setPosition(p);
                marker.setAnchor(Marker.ANCHOR_CENTER, Marker.ANCHOR_BOTTOM);
                if (i == 0) {
                    marker.setTitle("Start");
                } else if (i == waypoints.size() - 1) {
                    marker.setTitle("Destination");
                } else {
                    marker.setTitle("Stop " + i);
                }
                mapView.getOverlays().add(marker);
                stopMarkers.add(marker);
            }

            mapView.invalidate();
        });
    }

    private void fetchAndDrawRouteFromOSRM(List<GeoPoint> waypoints) {
        try {
            if (waypoints.size() < 2) {
                runOnUiThread(() -> tvRouteDetails.setText("At least start and destination required."));
                return;
            }

            // Build coordinates string: lon,lat;lon,lat;...
            StringBuilder coordBuilder = new StringBuilder();
            for (int i = 0; i < waypoints.size(); i++) {
                GeoPoint p = waypoints.get(i);
                if (i > 0) coordBuilder.append(";");
                coordBuilder.append(p.getLongitude()).append(",").append(p.getLatitude());
            }

            String urlStr = "https://router.project-osrm.org/route/v1/driving/"
                    + coordBuilder.toString()
                    + "?overview=full&geometries=geojson";

            URL url = new URL(urlStr);
            HttpURLConnection conn = (HttpURLConnection) url.openConnection();
            conn.setRequestMethod("GET");
            conn.setConnectTimeout(15000);
            conn.setReadTimeout(15000);
            conn.setRequestProperty("User-Agent", "SmartDeliveryPathFinder/1.0");

            int responseCode = conn.getResponseCode();
            if (responseCode != 200) {
                runOnUiThread(() -> tvRouteDetails.setText("Routing failed. HTTP " + responseCode));
                return;
            }

            BufferedReader in = new BufferedReader(new InputStreamReader(conn.getInputStream()));
            StringBuilder response = new StringBuilder();
            String line;
            while ((line = in.readLine()) != null) {
                response.append(line);
            }
            in.close();

            parseAndDrawRoute(response.toString(), waypoints);
        } catch (Exception e) {
            runOnUiThread(() -> tvRouteDetails.setText("Error fetching route: " + e.getMessage()));
        }
    }

    private void parseAndDrawRoute(String json, List<GeoPoint> waypoints) {
        try {
            JSONObject obj = new JSONObject(json);
            JSONArray routes = obj.getJSONArray("routes");
            if (routes.length() == 0) {
                runOnUiThread(() -> tvRouteDetails.setText("No route found."));
                return;
            }

            JSONObject route0 = routes.getJSONObject(0);
            double distanceMeters = route0.getDouble("distance");
            double durationSeconds = route0.getDouble("duration");

            JSONObject geometry = route0.getJSONObject("geometry");
            JSONArray coordinates = geometry.getJSONArray("coordinates");

            List<GeoPoint> points = new ArrayList<>();
            for (int i = 0; i < coordinates.length(); i++) {
                JSONArray coord = coordinates.getJSONArray(i);
                double lon = coord.getDouble(0);
                double lat = coord.getDouble(1);
                points.add(new GeoPoint(lat, lon));
            }

            runOnUiThread(() -> {
                if (routeLine != null) {
                    mapView.getOverlays().remove(routeLine);
                }

                routeLine = new Polyline(mapView);
                routeLine.setPoints(points);
                mapView.getOverlays().add(routeLine);

                if (!points.isEmpty()) {
                    mapView.getController().setCenter(points.get(points.size() / 2));
                    mapView.getController().setZoom(13.0);
                }

                double distanceKm = distanceMeters / 1000.0;
                double durationMin = durationSeconds / 60.0;

                StringBuilder info = new StringBuilder();
                info.append("Route using OpenStreetMap roads\n");
                info.append("Total Distance: ").append(String.format("%.2f", distanceKm)).append(" km\n");
                info.append("Estimated Time: ").append(String.format("%.1f", durationMin)).append(" min\n\n");

                info.append("Stops Order:\n");
                for (int i = 0; i < waypoints.size(); i++) {
                    if (i == 0) info.append("1. Start\n");
                    else if (i == waypoints.size() - 1) info.append((i+1)).append(". Destination\n");
                    else info.append((i+1)).append(". Stop ").append(i).append("\n");
                }

                tvRouteDetails.setText(info.toString());
                mapView.invalidate();

                // STORE ROUTE DATA FOR NAVIGATION
                currentRouteWaypoints = new ArrayList<>(waypoints);
                currentFullRoutePath = new ArrayList<>(points);

                // SHOW NAVIGATION BUTTON
                btnStartNavigation.setVisibility(View.VISIBLE);
            });
        } catch (Exception e) {
            runOnUiThread(() -> tvRouteDetails.setText("Error parsing route response."));
        }
    }

    private void launchNavigationActivity() {
        Intent navIntent = new Intent(MapActivity.this, Navigation.class);

        // Convert waypoints to serializable format
        ArrayList<Double> waypointLats = new ArrayList<>();
        ArrayList<Double> waypointLons = new ArrayList<>();

        for (GeoPoint point : currentRouteWaypoints) {
            waypointLats.add(point.getLatitude());
            waypointLons.add(point.getLongitude());
        }

        navIntent.putExtra("waypoint_lats", waypointLats);
        navIntent.putExtra("waypoint_lons", waypointLons);

        // Add full route path if available
        if (currentFullRoutePath != null && !currentFullRoutePath.isEmpty()) {
            ArrayList<Double> pathLats = new ArrayList<>();
            ArrayList<Double> pathLons = new ArrayList<>();

            for (GeoPoint point : currentFullRoutePath) {
                pathLats.add(point.getLatitude());
                pathLons.add(point.getLongitude());
            }

            navIntent.putExtra("path_lats", pathLats);
            navIntent.putExtra("path_lons", pathLons);
        }

        startActivity(navIntent);
    }

    @Override
    public void onRequestPermissionsResult(int requestCode, @NonNull String[] permissions,
                                           @NonNull int[] grantResults) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults);
        if (requestCode == REQ_LOCATION) {
            if (grantResults.length > 0 && grantResults[0] == PackageManager.PERMISSION_GRANTED) {
                startLocationUpdates();
                maybeStartRouteCalculation();
            } else {
                tvRouteDetails.setText("Location permission is required for GPS-based start and recenter, but typed routing will still work.");
                maybeStartRouteCalculation();
            }
        }
    }

    @Override
    protected void onResume() {
        super.onResume();
        mapView.onResume();
    }

    @Override
    protected void onPause() {
        super.onPause();
        mapView.onPause();
    }
}