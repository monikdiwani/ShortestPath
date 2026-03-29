package com.example.shortestpath;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

public class GraphData {

    public static class LocationNode {
        public String id;
        public String name;
        public double lat;
        public double lon;

        public LocationNode(String id, String name, double lat, double lon) {
            this.id = id;
            this.name = name;
            this.lat = lat;
            this.lon = lon;
        }
    }

    // Some key points in Mumbai / Navi Mumbai / MMRDA (approx coordinates)
    public static final LocationNode[] NODES = new LocationNode[]{
            new LocationNode("ANDHERI", "Andheri", 19.1197, 72.8468),
            new LocationNode("BANDRA", "Bandra", 19.0544, 72.8400),
            new LocationNode("DADAR", "Dadar", 19.0186, 72.8464),
            new LocationNode("CST", "CST (CSMT)", 18.9398, 72.8355),
            new LocationNode("THANE", "Thane", 19.2183, 72.9781),
            new LocationNode("VASHI", "Vashi", 19.0771, 72.9996),
            new LocationNode("NERUL", "Nerul", 19.0330, 73.0183),
            new LocationNode("PANVEL", "Panvel", 18.9894, 73.1175),
            new LocationNode("DOMBIVLI", "Dombivli", 19.2189, 73.0866),
            new LocationNode("KALYAN", "Kalyan", 19.2437, 73.1355),
            new LocationNode("BADLAPUR", "Badlapur", 19.1550, 73.2650)
    };

    private static final double INF = 1e9;

    // Adjacency matrix for road distances (in km, approx) between locations
    // Order corresponds to NODES index.
    // INF = no direct road edge.
    public static final double[][] DIST_MATRIX = new double[][]{
            // ANDHERI, BANDRA, DADAR, CST, THANE, VASHI, NERUL, PANVEL, DOMBIVLI, KALYAN, BADLAPUR
            {0,      7,      12,    20,   25,    30,    INF,   INF,    INF,      INF,    INF},    // ANDHERI
            {7,      0,      6,     12,   28,    26,    INF,   INF,    INF,      INF,    INF},    // BANDRA
            {12,     6,      0,     8,    23,    24,    INF,   INF,    INF,      INF,    INF},    // DADAR
            {20,     12,     8,     0,    30,    30,    INF,   INF,    INF,      INF,    INF},    // CST
            {25,     28,     23,    30,   0,     20,    22,    INF,    20,       25,     INF},    // THANE
            {30,     26,     24,    30,   20,    0,     8,     20,     INF,      INF,    INF},    // VASHI
            {INF,    INF,    INF,   INF,  22,    8,     0,     18,     INF,      INF,    INF},    // NERUL
            {INF,    INF,    INF,   INF,  INF,   20,    18,    0,      INF,      INF,    INF},    // PANVEL
            {INF,    INF,    INF,   INF,  20,    INF,   INF,   INF,    0,        7,      20},     // DOMBIVLI
            {INF,    INF,    INF,   INF,  25,    INF,   INF,   INF,    7,        0,      15},     // KALYAN
            {INF,    INF,    INF,   INF,  INF,   INF,   INF,   INF,    20,       15,     0}       // BADLAPUR
    };

    public static String[] getAllLocationNames() {
        String[] arr = new String[NODES.length];
        for (int i = 0; i < NODES.length; i++) {
            arr[i] = NODES[i].name;
        }
        return arr;
    }

    public static int getIndexByName(String name) {
        for (int i = 0; i < NODES.length; i++) {
            if (NODES[i].name.equals(name)) return i;
        }
        return -1;
    }

    public static LocationNode getNode(int index) {
        return NODES[index];
    }

    // Dijkstra: returns array of distances from src to all nodes
    public static double[] dijkstra(int srcIndex) {
        int n = NODES.length;
        double[] dist = new double[n];
        boolean[] visited = new boolean[n];

        Arrays.fill(dist, INF);
        Arrays.fill(visited, false);
        dist[srcIndex] = 0.0;

        for (int count = 0; count < n - 1; count++) {
            int u = minDistance(dist, visited);
            if (u == -1) break;
            visited[u] = true;

            for (int v = 0; v < n; v++) {
                if (!visited[v] && DIST_MATRIX[u][v] < INF && dist[u] + DIST_MATRIX[u][v] < dist[v]) {
                    dist[v] = dist[u] + DIST_MATRIX[u][v];
                }
            }
        }
        return dist;
    }

    private static int minDistance(double[] dist, boolean[] visited) {
        double min = INF;
        int minIndex = -1;
        for (int v = 0; v < dist.length; v++) {
            if (!visited[v] && dist[v] <= min) {
                min = dist[v];
                minIndex = v;
            }
        }
        return minIndex;
    }

    public static double getShortestDistance(int srcIndex, int destIndex) {
        double[] dist = dijkstra(srcIndex);
        return dist[destIndex];
    }

    // Nearest Neighbour heuristic for multi-stop delivery
    // Returns ordered list of indices: start -> stop1 -> stop2 -> ...
    public static List<Integer> getOptimizedRoute(int srcIndex, List<Integer> stopIndices) {
        List<Integer> route = new ArrayList<>();
        if (stopIndices.isEmpty()) {
            route.add(srcIndex);
            return route;
        }

        List<Integer> remaining = new ArrayList<>(stopIndices);
        int current = srcIndex;
        route.add(current);

        while (!remaining.isEmpty()) {
            int nextIndex = -1;
            double bestDist = INF;

            for (int candidate : remaining) {
                double d = getShortestDistance(current, candidate); // uses Dijkstra
                if (d < bestDist) {
                    bestDist = d;
                    nextIndex = candidate;
                }
            }

            if (nextIndex == -1) break;
            route.add(nextIndex);
            remaining.remove(Integer.valueOf(nextIndex));
            current = nextIndex;
        }

        return route;
    }

    public static double getTotalRouteDistance(List<Integer> route) {
        double total = 0.0;
        for (int i = 0; i < route.size() - 1; i++) {
            int u = route.get(i);
            int v = route.get(i + 1);
            total += getShortestDistance(u, v);
        }
        return total;
    }
}
