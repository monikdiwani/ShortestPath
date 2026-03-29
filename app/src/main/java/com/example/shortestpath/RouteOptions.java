package com.example.shortestpath;

import android.Manifest;
import android.content.pm.PackageManager;
import android.graphics.Color;
import android.os.AsyncTask;
import android.os.Bundle;
import android.util.Log;
import android.view.View;
import android.widget.ProgressBar;
import android.widget.TextView;
import android.widget.Toast;

import androidx.appcompat.app.AppCompatActivity;
import androidx.cardview.widget.CardView;
import androidx.core.content.ContextCompat;

import org.osmdroid.api.IMapController;
import org.osmdroid.config.Configuration;
import org.osmdroid.tileprovider.tilesource.TileSourceFactory;
import org.osmdroid.util.GeoPoint;
import org.osmdroid.views.MapView;
import org.osmdroid.views.overlay.Polyline;
import org.osmdroid.views.overlay.mylocation.GpsMyLocationProvider;
import org.osmdroid.views.overlay.mylocation.MyLocationNewOverlay;

import java.util.List;

public class RouteOptions extends AppCompatActivity {

    private MapView mapView;
    private CardView cardRouteInfo;
    private TextView txtRouteDetails;
    private ProgressBar progressBar;
    private String sourceName;
    private String destName;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        // Load osmdroid configuration
        Configuration.getInstance().load(getApplicationContext(),
                getSharedPreferences("prefs", MODE_PRIVATE));
        Configuration.getInstance().setUserAgentValue(getPackageName());

        setContentView(R.layout.activity_route_options);

        mapView = findViewById(R.id.mapView);
        cardRouteInfo = findViewById(R.id.cardRouteInfo);
        txtRouteDetails = findViewById(R.id.txtRouteDetails);

        // Add a ProgressBar to your layout or create programmatically
        progressBar = new ProgressBar(this);
        // Position it appropriately in your layout

        mapView.setTileSource(TileSourceFactory.MAPNIK);
        mapView.setBuiltInZoomControls(true);
        mapView.setMultiTouchControls(true);

        IMapController mapController = mapView.getController();
        mapController.setZoom(16.0);
        GeoPoint startPoint = new GeoPoint(19.059, 72.834);
        mapController.setCenter(startPoint);

        // Add location overlay
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.ACCESS_FINE_LOCATION)
                == PackageManager.PERMISSION_GRANTED) {
            MyLocationNewOverlay locationOverlay = new MyLocationNewOverlay(
                    new GpsMyLocationProvider(this), mapView);
            locationOverlay.enableMyLocation();
            mapView.getOverlays().add(locationOverlay);
        }

        sourceName = getIntent().getStringExtra("sourceName");
        destName = getIntent().getStringExtra("destName");

        if (sourceName == null || destName == null) {
            showError("Source or destination missing!");
            return;
        }

        // Update UI with source/destination
        TextView txtFrom = findViewById(R.id.txtFrom);
        TextView txtTo = findViewById(R.id.txtTo);
        if (txtFrom != null) txtFrom.setText("From: " + sourceName);
        if (txtTo != null) txtTo.setText("To: " + destName);

        // Load graph and compute path in background thread
        new LoadGraphAndComputePathTask().execute();
    }

    // AsyncTask to load graph and compute path off the UI thread
    private class LoadGraphAndComputePathTask extends AsyncTask<Void, Void, PathResult> {

        @Override
        protected void onPreExecute() {
            // Show loading indicator
            cardRouteInfo.setVisibility(View.VISIBLE);
            txtRouteDetails.setText("Computing route...");
        }

        @Override
        protected PathResult doInBackground(Void... voids) {
            try {
                // Load graph from CSV files
                Graph graph = CsvToGraphLoader.loadGraph(RouteOptions.this);

                Log.d("RouteOptions", "Nodes loaded: " + graph.getAllNodes().size());
                Log.d("RouteOptions", "Edges loaded: " + graph.getAllEdges().size());

                if (graph.getAllNodes().isEmpty()) {
                    return new PathResult("No nodes loaded from CSV files", null, null, null);
                }

                // Find start and end nodes
                Node startNode = graph.getNodeByName(sourceName);
                Node endNode = graph.getNodeByName(destName);

                Log.d("RouteOptions", "Looking for: " + sourceName + " -> " + destName);
                Log.d("RouteOptions", "Found start: " + (startNode != null ? startNode.name : "null"));
                Log.d("RouteOptions", "Found end: " + (endNode != null ? endNode.name : "null"));

                // Fallback to nearest node if exact name not found
                if (startNode == null) {
                    Log.w("RouteOptions", "Start node not found by name, using nearest");
                    startNode = graph.getNearestNode(19.059, 72.834);
                }

                if (endNode == null) {
                    Log.w("RouteOptions", "End node not found by name, using nearest");
                    endNode = graph.getNearestNode(19.059, 72.834);
                }

                if (startNode == null || endNode == null) {
                    return new PathResult("Could not find valid start or end node", null, null, null);
                }

                // Compute shortest path using Dijkstra
                List<Node> path = Dijkstra.findShortestPath(graph, startNode, endNode);

                if (path == null || path.size() < 2) {
                    return new PathResult(null, startNode, endNode, null);
                }

                return new PathResult(null, startNode, endNode, path);

            } catch (Exception e) {
                Log.e("RouteOptions", "Error in background task", e);
                return new PathResult("Error: " + e.getMessage(), null, null, null);
            }
        }

        @Override
        protected void onPostExecute(PathResult result) {
            if (result.error != null) {
                showError(result.error);
                return;
            }

            if (result.path != null && result.path.size() >= 2) {
                // Draw computed path
                drawPathOnMap(result.path);
            } else if (result.startNode != null && result.endNode != null) {
                // Draw direct line if no path found
                drawDirectLine(result.startNode, result.endNode);
            } else {
                showError("Could not compute route");
            }
        }
    }

    // Helper class to hold task results
    private static class PathResult {
        String error;
        Node startNode;
        Node endNode;
        List<Node> path;

        PathResult(String error, Node startNode, Node endNode, List<Node> path) {
            this.error = error;
            this.startNode = startNode;
            this.endNode = endNode;
            this.path = path;
        }
    }

    private void drawPathOnMap(List<Node> path) {
        Polyline polyline = new Polyline();
        polyline.setColor(Color.BLUE);
        polyline.setWidth(8f);

        double totalDistance = 0;

        for (int i = 0; i < path.size(); i++) {
            Node node = path.get(i);
            polyline.addPoint(new GeoPoint(node.lat, node.lon));
            if (i > 0) {
                totalDistance += path.get(i - 1).getDistanceTo(node);
            }
        }

        mapView.getOverlays().add(polyline);
        mapView.invalidate();

        // Center map on path
        Node startNode = path.get(0);
        Node endNode = path.get(path.size() - 1);

        // Calculate center between start and end
        double centerLat = (startNode.lat + endNode.lat) / 2;
        double centerLon = (startNode.lon + endNode.lon) / 2;
        mapView.getController().setCenter(new GeoPoint(centerLat, centerLon));

        cardRouteInfo.setVisibility(CardView.VISIBLE);
        txtRouteDetails.setText("Route found!\n" +
                path.size() + " waypoints\n" +
                "Distance: " + String.format("%.2f km", totalDistance));

        Log.d("RouteOptions", "Path drawn successfully with " + path.size() + " nodes");
    }

    private void drawDirectLine(Node startNode, Node endNode) {
        Polyline directLine = new Polyline();
        directLine.setColor(Color.RED);
        directLine.setWidth(8f);
        directLine.addPoint(new GeoPoint(startNode.lat, startNode.lon));
        directLine.addPoint(new GeoPoint(endNode.lat, endNode.lon));
        mapView.getOverlays().add(directLine);
        mapView.invalidate();

        // Center map
        double centerLat = (startNode.lat + endNode.lat) / 2;
        double centerLon = (startNode.lon + endNode.lon) / 2;
        mapView.getController().setCenter(new GeoPoint(centerLat, centerLon));

        double directDistance = startNode.getDistanceTo(endNode);
        cardRouteInfo.setVisibility(CardView.VISIBLE);
        txtRouteDetails.setText("No path found via roads.\nShowing direct line.\nDistance: " +
                String.format("%.2f km", directDistance));

        Log.w("RouteOptions", "No path found, showing direct line");
    }

    private void showError(String message) {
        Toast.makeText(this, message, Toast.LENGTH_LONG).show();
        cardRouteInfo.setVisibility(CardView.VISIBLE);
        txtRouteDetails.setText(message);
        Log.e("RouteOptions", message);
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (mapView != null) {
            mapView.onResume();
        }
    }

    @Override
    protected void onPause() {
        super.onPause();
        if (mapView != null) {
            mapView.onPause();
        }
    }
}