package com.example.shortestpath;

import android.content.Context;
import android.util.Log;
import java.io.*;

public class CsvToGraphLoader {

    public static Graph loadGraph(Context context) {
        Graph graph = new Graph();

        try {
            // Load nodes
            BufferedReader br = new BufferedReader(new InputStreamReader(context.getAssets().open("node.csv")));
            String line;
            boolean skipHeader = true;
            while ((line = br.readLine()) != null) {
                if (skipHeader) { skipHeader = false; continue; }
                String[] parts = line.split(",(?=(?:[^\"]*\"[^\"]*\")*[^\"]*$)");
                if (parts.length < 3) continue;

                double lon = Double.parseDouble(parts[0].replaceAll("\"","").trim());
                double lat = Double.parseDouble(parts[1].replaceAll("\"","").trim());
                long id = Long.parseLong(parts[2].replaceAll("\"","").trim());
                String name = parts.length > 3 ? parts[3].replaceAll("\"","").trim() : "Unknown";

                graph.addNode(new Node(id, lat, lon, name));
            }
            br.close();

            // Load edges (match nodes by id)
            // Load edges (match nodes by coordinates)
            br = new BufferedReader(new InputStreamReader(context.getAssets().open("edges.csv")));
            skipHeader = true;
            while ((line = br.readLine()) != null) {
                if (skipHeader) { skipHeader = false; continue; }
                String[] parts = line.split(",(?=(?:[^\"]*\"[^\"]*\")*[^\"]*$)");
                if (parts.length < 7) continue;

                double startLon = Double.parseDouble(parts[2].replaceAll("\"","").trim());
                double startLat = Double.parseDouble(parts[3].replaceAll("\"","").trim());
                double endLon   = Double.parseDouble(parts[4].replaceAll("\"","").trim());
                double endLat   = Double.parseDouble(parts[5].replaceAll("\"","").trim());
                double weight   = Double.parseDouble(parts[6].replaceAll("\"","").trim());
                String roadName = parts.length > 1 ? parts[1].replaceAll("\"","").trim() : "Road";

                Node fromNode = graph.getNearestNode(startLat, startLon);
                Node toNode   = graph.getNearestNode(endLat, endLon);

                if (fromNode != null && toNode != null) {
                    graph.addEdge(fromNode, toNode, weight, roadName);
                } else {
                    Log.e("CsvLoader", "Skipped edge: " + startLat + "," + startLon + " -> " + endLat + "," + endLon);
                }

            }

            br.close();
        } catch (IOException e) {
            e.printStackTrace();
        }

        Log.d("CsvLoader", "Loaded " + graph.getAllNodes().size() + " nodes, " + graph.getAllEdges().size() + " edges");
        return graph;
    }
}
