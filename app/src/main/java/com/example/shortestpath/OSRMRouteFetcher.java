package com.example.shortestpath;

import android.os.AsyncTask;
import android.util.Log;

import org.json.JSONArray;
import org.json.JSONObject;
import org.osmdroid.util.GeoPoint;

import java.io.BufferedReader;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.net.HttpURLConnection;
import java.net.URL;
import java.util.ArrayList;
import java.util.List;

public class OSRMRouteFetcher {
    private static final String TAG = "OSRMRouteFetcher";

    public interface Callback {
        void onSuccess(List<GeoPoint> routePoints, double distanceMeters, double durationSeconds);
        void onFailure(String error);
    }

    /**
     * Request a route from OSRM public server (driving).
     * Uses geometries=geojson for easy parsing.
     */
    public static void fetchRoute(double startLat, double startLon, double endLat, double endLon, Callback callback) {
        new RouteTask(startLat, startLon, endLat, endLon, callback).execute();
    }

    private static class RouteTask extends AsyncTask<Void, Void, Object> {
        double sLat, sLon, eLat, eLon;
        Callback callback;

        RouteTask(double sLat, double sLon, double eLat, double eLon, Callback callback) {
            this.sLat = sLat;
            this.sLon = sLon;
            this.eLat = eLat;
            this.eLon = eLon;
            this.callback = callback;
        }

        @Override
        protected Object doInBackground(Void... voids) {
            HttpURLConnection conn = null;
            try {
                // OSRM expects lon,lat order in path parameter
                String urlStr = String.format("https://router.project-osrm.org/route/v1/driving/%.6f,%.6f;%.6f,%.6f?overview=full&geometries=geojson&steps=false",
                        sLon, sLat, eLon, eLat);
                URL url = new URL(urlStr);
                conn = (HttpURLConnection) url.openConnection();
                conn.setConnectTimeout(15000);
                conn.setReadTimeout(15000);
                conn.setRequestMethod("GET");

                int code = conn.getResponseCode();
                InputStream is = (code >= 200 && code < 300) ? conn.getInputStream() : conn.getErrorStream();
                BufferedReader br = new BufferedReader(new InputStreamReader(is));
                StringBuilder sb = new StringBuilder();
                String line;
                while ((line = br.readLine()) != null) sb.append(line);
                br.close();

                JSONObject root = new JSONObject(sb.toString());
                if (!root.has("routes")) {
                    return "OSRM response has no routes";
                }

                JSONArray routes = root.getJSONArray("routes");
                if (routes.length() == 0) {
                    return "No routes returned by OSRM";
                }

                JSONObject route = routes.getJSONObject(0);

                double distance = route.optDouble("distance", 0.0); // meters
                double duration = route.optDouble("duration", 0.0); // seconds

                // geometry is GeoJSON
                JSONObject geometry = route.getJSONObject("geometry");
                JSONArray coords = geometry.getJSONArray("coordinates"); // array of [lon, lat]

                List<GeoPoint> points = new ArrayList<>(coords.length());
                for (int i = 0; i < coords.length(); i++) {
                    JSONArray pair = coords.getJSONArray(i);
                    double lon = pair.getDouble(0);
                    double lat = pair.getDouble(1);
                    points.add(new GeoPoint(lat, lon));
                }

                // Return a small container with needed data
                Object[] result = new Object[3];
                result[0] = points;
                result[1] = distance;
                result[2] = duration;
                return result;

            } catch (Exception e) {
                Log.e(TAG, "OSRM request failed", e);
                return "OSRM request error: " + e.getMessage();
            } finally {
                if (conn != null) conn.disconnect();
            }
        }

        @SuppressWarnings("unchecked")
        @Override
        protected void onPostExecute(Object result) {
            if (result instanceof String) {
                if (callback != null) callback.onFailure((String) result);
                return;
            }
            try {
                Object[] arr = (Object[]) result;
                List<GeoPoint> pts = (List<GeoPoint>) arr[0];
                double distance = (double) arr[1];
                double duration = (double) arr[2];
                if (callback != null) callback.onSuccess(pts, distance, duration);
            } catch (Exception e) {
                if (callback != null) callback.onFailure("Failed to parse OSRM result");
            }
        }
    }
}
