package com.example.shortestpath;

import androidx.annotation.NonNull;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.app.ActivityCompat;
import androidx.core.content.ContextCompat;

import android.Manifest;
import android.content.Context;
import android.content.pm.PackageManager;
import android.location.Location;
import android.location.LocationListener;
import android.location.LocationManager;
import android.os.Bundle;
import android.os.Looper;
import android.preference.PreferenceManager;
import android.speech.tts.TextToSpeech;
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
import java.net.URL;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

public class Navigation extends AppCompatActivity {

    private static final int REQ_LOCATION = 2001;

    private MapView mapView;
    private TextView tvCurrentInstruction;
    private TextView tvDistanceToTurn;
    private TextView tvDistanceRemaining;
    private TextView tvTimeRemaining;
    private ImageView imgTurnIcon;
    private ImageView btnStopNavigation;

    private List<GeoPoint> routeWaypoints;
    private List<NavigationStep> navigationSteps;
    private GeoPoint currentLocation;
    private int currentStepIndex = 0;

    private Marker currentLocationMarker;
    private Marker destinationMarker;
    private Polyline routeLine;
    private Polyline remainingRouteLine;

    private LocationManager locationManager;
    private LocationListener locationListener;

    private TextToSpeech textToSpeech;
    private boolean ttsReady = false;
    private String lastSpokenInstruction = "";

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        Configuration.getInstance().load(
                getApplicationContext(),
                PreferenceManager.getDefaultSharedPreferences(getApplicationContext())
        );

        setContentView(R.layout.activity_navigation);

        // Initialize views
        mapView = findViewById(R.id.navMapView);
        tvCurrentInstruction = findViewById(R.id.tvCurrentInstruction);
        tvDistanceToTurn = findViewById(R.id.tvDistanceToTurn);
        tvDistanceRemaining = findViewById(R.id.tvDistanceRemaining);
        tvTimeRemaining = findViewById(R.id.tvTimeRemaining);
        imgTurnIcon = findViewById(R.id.imgTurnIcon);
        btnStopNavigation = findViewById(R.id.btnStopNavigation);

        mapView.setMultiTouchControls(true);
        mapView.getController().setZoom(17.0);

        // Initialize Text-to-Speech
        textToSpeech = new TextToSpeech(this, status -> {
            if (status == TextToSpeech.SUCCESS) {
                int result = textToSpeech.setLanguage(Locale.US);
                ttsReady = (result != TextToSpeech.LANG_MISSING_DATA && result != TextToSpeech.LANG_NOT_SUPPORTED);
            }
        });

        // Get route data from intent
        ArrayList<Double> lats = (ArrayList<Double>) getIntent().getSerializableExtra("waypoint_lats");
        ArrayList<Double> lons = (ArrayList<Double>) getIntent().getSerializableExtra("waypoint_lons");

        if (lats == null || lons == null || lats.size() < 2) {
            Toast.makeText(this, "Invalid route data", Toast.LENGTH_SHORT).show();
            finish();
            return;
        }

        // Convert to GeoPoints
        routeWaypoints = new ArrayList<>();
        for (int i = 0; i < lats.size(); i++) {
            routeWaypoints.add(new GeoPoint(lats.get(i), lons.get(i)));
        }

        // Stop navigation button
        btnStopNavigation.setOnClickListener(v -> {
            finish();
        });

        // Fetch navigation steps from OSRM
        tvCurrentInstruction.setText("Loading navigation instructions...");
        fetchNavigationSteps();

        // Setup location tracking
        setupLocationTracking();
    }

    private void fetchNavigationSteps() {
        new Thread(() -> {
            try {
                // Build coordinates string
                StringBuilder coordBuilder = new StringBuilder();
                for (int i = 0; i < routeWaypoints.size(); i++) {
                    GeoPoint p = routeWaypoints.get(i);
                    if (i > 0) coordBuilder.append(";");
                    coordBuilder.append(p.getLongitude()).append(",").append(p.getLatitude());
                }

                // Request route with steps
                String urlStr = "https://router.project-osrm.org/route/v1/driving/"
                        + coordBuilder.toString()
                        + "?overview=full&geometries=geojson&steps=true";

                URL url = new URL(urlStr);
                HttpURLConnection conn = (HttpURLConnection) url.openConnection();
                conn.setRequestMethod("GET");
                conn.setConnectTimeout(15000);
                conn.setReadTimeout(15000);
                conn.setRequestProperty("User-Agent", "SmartDeliveryPathFinder/1.0");

                int responseCode = conn.getResponseCode();
                if (responseCode != 200) {
                    runOnUiThread(() -> Toast.makeText(this, "Failed to get navigation steps", Toast.LENGTH_SHORT).show());
                    return;
                }

                BufferedReader in = new BufferedReader(new InputStreamReader(conn.getInputStream()));
                StringBuilder response = new StringBuilder();
                String line;
                while ((line = in.readLine()) != null) {
                    response.append(line);
                }
                in.close();

                parseNavigationSteps(response.toString());
            } catch (Exception e) {
                runOnUiThread(() -> Toast.makeText(this, "Error: " + e.getMessage(), Toast.LENGTH_SHORT).show());
            }
        }).start();
    }

    private void parseNavigationSteps(String json) {
        try {
            JSONObject obj = new JSONObject(json);
            JSONArray routes = obj.getJSONArray("routes");
            if (routes.length() == 0) return;

            JSONObject route = routes.getJSONObject(0);

            // Get full route geometry for drawing
            JSONObject geometry = route.getJSONObject("geometry");
            JSONArray coordinates = geometry.getJSONArray("coordinates");
            List<GeoPoint> fullPath = new ArrayList<>();
            for (int i = 0; i < coordinates.length(); i++) {
                JSONArray coord = coordinates.getJSONArray(i);
                fullPath.add(new GeoPoint(coord.getDouble(1), coord.getDouble(0)));
            }

            // Parse steps
            navigationSteps = new ArrayList<>();
            JSONArray legs = route.getJSONArray("legs");

            for (int i = 0; i < legs.length(); i++) {
                JSONObject leg = legs.getJSONObject(i);
                JSONArray steps = leg.getJSONArray("steps");

                for (int j = 0; j < steps.length(); j++) {
                    JSONObject step = steps.getJSONObject(j);

                    String maneuver = step.getJSONObject("maneuver").getString("type");
                    String modifier = step.getJSONObject("maneuver").optString("modifier", "");
                    double distance = step.getDouble("distance");
                    double duration = step.getDouble("duration");
                    String name = step.optString("name", "Road");

                    // Get step location
                    JSONArray maneuverLocation = step.getJSONObject("maneuver").getJSONArray("location");
                    GeoPoint location = new GeoPoint(maneuverLocation.getDouble(1), maneuverLocation.getDouble(0));

                    NavigationStep navStep = new NavigationStep(
                            maneuver, modifier, distance, duration, name, location
                    );
                    navigationSteps.add(navStep);
                }
            }

            runOnUiThread(() -> {
                drawRoute(fullPath);
                if (!navigationSteps.isEmpty()) {
                    updateNavigationUI();
                }
            });

        } catch (Exception e) {
            runOnUiThread(() -> Toast.makeText(this, "Parse error: " + e.getMessage(), Toast.LENGTH_SHORT).show());
        }
    }

    private void drawRoute(List<GeoPoint> points) {
        // Draw destination marker
        if (!routeWaypoints.isEmpty()) {
            GeoPoint destination = routeWaypoints.get(routeWaypoints.size() - 1);
            destinationMarker = new Marker(mapView);
            destinationMarker.setPosition(destination);
            destinationMarker.setTitle("Destination");
            destinationMarker.setAnchor(Marker.ANCHOR_CENTER, Marker.ANCHOR_BOTTOM);
            mapView.getOverlays().add(destinationMarker);
        }

        // Draw route line
        routeLine = new Polyline(mapView);
        routeLine.setPoints(points);
        routeLine.setColor(0x800000FF);
        routeLine.setWidth(8f);
        mapView.getOverlays().add(routeLine);

        if (!points.isEmpty()) {
            mapView.getController().setCenter(points.get(0));
        }
    }

    private void setupLocationTracking() {
        locationManager = (LocationManager) getSystemService(Context.LOCATION_SERVICE);

        if (ContextCompat.checkSelfPermission(this, Manifest.permission.ACCESS_FINE_LOCATION)
                != PackageManager.PERMISSION_GRANTED) {
            ActivityCompat.requestPermissions(this,
                    new String[]{Manifest.permission.ACCESS_FINE_LOCATION},
                    REQ_LOCATION);
        } else {
            startLocationTracking();
        }
    }

    private void startLocationTracking() {
        try {
            Location lastLocation = locationManager.getLastKnownLocation(LocationManager.GPS_PROVIDER);
            if (lastLocation == null) {
                lastLocation = locationManager.getLastKnownLocation(LocationManager.NETWORK_PROVIDER);
            }
            if (lastLocation != null) {
                updateNavigationWithLocation(lastLocation);
            }

            locationListener = new LocationListener() {
                @Override
                public void onLocationChanged(@NonNull Location location) {
                    updateNavigationWithLocation(location);
                }
            };

            if (locationManager.isProviderEnabled(LocationManager.GPS_PROVIDER)) {
                locationManager.requestLocationUpdates(
                        LocationManager.GPS_PROVIDER,
                        1000,
                        3,
                        locationListener,
                        Looper.getMainLooper()
                );
            }

            if (locationManager.isProviderEnabled(LocationManager.NETWORK_PROVIDER)) {
                locationManager.requestLocationUpdates(
                        LocationManager.NETWORK_PROVIDER,
                        1000,
                        3,
                        locationListener,
                        Looper.getMainLooper()
                );
            }
        } catch (SecurityException e) {
            Toast.makeText(this, "Location permission denied", Toast.LENGTH_SHORT).show();
        }
    }

    private void updateNavigationWithLocation(Location location) {
        currentLocation = new GeoPoint(location.getLatitude(), location.getLongitude());

        if (currentLocationMarker == null) {
            currentLocationMarker = new Marker(mapView);
            currentLocationMarker.setTitle("You");
            currentLocationMarker.setAnchor(Marker.ANCHOR_CENTER, Marker.ANCHOR_CENTER);
            mapView.getOverlays().add(currentLocationMarker);
        }
        currentLocationMarker.setPosition(currentLocation);
        mapView.getController().setCenter(currentLocation);

        updateNavigationUI();
        checkStepCompletion();

        mapView.invalidate();
    }

    private void updateNavigationUI() {
        if (navigationSteps == null || navigationSteps.isEmpty() || currentLocation == null) {
            return;
        }

        if (currentStepIndex >= navigationSteps.size()) {
            tvCurrentInstruction.setText("You have arrived at your destination!");
            tvDistanceToTurn.setText("");
            imgTurnIcon.setImageResource(android.R.drawable.ic_dialog_info);
            speakInstruction("You have arrived at your destination");
            return;
        }

        NavigationStep currentStep = navigationSteps.get(currentStepIndex);

        // Calculate distance to next maneuver
        double distanceToStep = calculateDistance(currentLocation, currentStep.location);

        // Update instruction
        String instruction = getInstructionText(currentStep);
        tvCurrentInstruction.setText(instruction);

        // Update distance to turn
        if (distanceToStep < 1.0) {
            tvDistanceToTurn.setText(String.format("In %d meters", (int)(distanceToStep * 1000)));
        } else {
            tvDistanceToTurn.setText(String.format("In %.1f km", distanceToStep));
        }

        // Calculate total remaining distance and time
        double totalDistance = distanceToStep;
        double totalDuration = currentStep.duration;
        for (int i = currentStepIndex + 1; i < navigationSteps.size(); i++) {
            totalDistance += navigationSteps.get(i).distance / 1000.0;
            totalDuration += navigationSteps.get(i).duration;
        }

        tvDistanceRemaining.setText(String.format("%.1f km", totalDistance));
        tvTimeRemaining.setText(String.format("%d min", (int)(totalDuration / 60)));

        // Update turn icon
        updateTurnIcon(currentStep);

        // Voice guidance - speak when within 100m and haven't spoken this instruction yet
        if (distanceToStep < 0.1 && !instruction.equals(lastSpokenInstruction)) {
            speakInstruction(instruction);
            lastSpokenInstruction = instruction;
        }
    }

    private String getInstructionText(NavigationStep step) {
        String instruction = "";

        switch (step.maneuver) {
            case "depart":
                instruction = "Head " + step.modifier + " on " + step.name;
                break;
            case "turn":
                if (step.modifier.contains("left")) {
                    instruction = "Turn left onto " + step.name;
                } else if (step.modifier.contains("right")) {
                    instruction = "Turn right onto " + step.name;
                } else {
                    instruction = "Turn onto " + step.name;
                }
                break;
            case "merge":
                instruction = "Merge onto " + step.name;
                break;
            case "ramp":
                instruction = "Take the ramp";
                break;
            case "roundabout":
                instruction = "Enter roundabout and exit onto " + step.name;
                break;
            case "continue":
                instruction = "Continue on " + step.name;
                break;
            case "arrive":
                instruction = "Arrive at your destination";
                break;
            default:
                instruction = "Continue on " + step.name;
                break;
        }

        return instruction;
    }

    private void updateTurnIcon(NavigationStep step) {
        // Set appropriate turn icon based on maneuver
        switch (step.maneuver) {
            case "turn":
                if (step.modifier.contains("left")) {
                    imgTurnIcon.setImageResource(android.R.drawable.ic_menu_directions);
                    imgTurnIcon.setRotation(270); // Left arrow
                } else if (step.modifier.contains("right")) {
                    imgTurnIcon.setImageResource(android.R.drawable.ic_menu_directions);
                    imgTurnIcon.setRotation(90); // Right arrow
                }
                break;
            case "arrive":
                imgTurnIcon.setImageResource(android.R.drawable.ic_dialog_map);
                imgTurnIcon.setRotation(0);
                break;
            default:
                imgTurnIcon.setImageResource(android.R.drawable.ic_menu_directions);
                imgTurnIcon.setRotation(0); // Straight
                break;
        }
    }

    private void checkStepCompletion() {
        if (navigationSteps == null || currentStepIndex >= navigationSteps.size() || currentLocation == null) {
            return;
        }

        NavigationStep currentStep = navigationSteps.get(currentStepIndex);
        double distance = calculateDistance(currentLocation, currentStep.location);

        // If within 20 meters of maneuver point, move to next step
        if (distance < 0.02) {
            currentStepIndex++;
            lastSpokenInstruction = ""; // Reset to allow new instruction

            if (currentStepIndex < navigationSteps.size()) {
                Toast.makeText(this, "Next instruction coming", Toast.LENGTH_SHORT).show();
                updateNavigationUI();
            } else {
                Toast.makeText(this, "You have arrived!", Toast.LENGTH_LONG).show();
            }
        }
    }

    private void speakInstruction(String instruction) {
        if (ttsReady && textToSpeech != null) {
            textToSpeech.speak(instruction, TextToSpeech.QUEUE_FLUSH, null, null);
        }
    }

    private double calculateDistance(GeoPoint from, GeoPoint to) {
        double R = 6371;
        double dLat = Math.toRadians(to.getLatitude() - from.getLatitude());
        double dLon = Math.toRadians(to.getLongitude() - from.getLongitude());
        double a = Math.sin(dLat / 2) * Math.sin(dLat / 2)
                + Math.cos(Math.toRadians(from.getLatitude()))
                * Math.cos(Math.toRadians(to.getLatitude()))
                * Math.sin(dLon / 2) * Math.sin(dLon / 2);
        double c = 2 * Math.atan2(Math.sqrt(a), Math.sqrt(1 - a));
        return R * c;
    }

    // Navigation Step class
    private static class NavigationStep {
        String maneuver;
        String modifier;
        double distance;
        double duration;
        String name;
        GeoPoint location;

        NavigationStep(String maneuver, String modifier, double distance,
                       double duration, String name, GeoPoint location) {
            this.maneuver = maneuver;
            this.modifier = modifier;
            this.distance = distance;
            this.duration = duration;
            this.name = name;
            this.location = location;
        }
    }

    @Override
    public void onRequestPermissionsResult(int requestCode, @NonNull String[] permissions,
                                           @NonNull int[] grantResults) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults);
        if (requestCode == REQ_LOCATION) {
            if (grantResults.length > 0 && grantResults[0] == PackageManager.PERMISSION_GRANTED) {
                startLocationTracking();
            } else {
                Toast.makeText(this, "Location permission required for navigation", Toast.LENGTH_SHORT).show();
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
        if (locationManager != null && locationListener != null) {
            locationManager.removeUpdates(locationListener);
        }
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        if (locationManager != null && locationListener != null) {
            locationManager.removeUpdates(locationListener);
        }
        if (textToSpeech != null) {
            textToSpeech.stop();
            textToSpeech.shutdown();
        }
    }
}