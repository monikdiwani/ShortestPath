package com.example.shortestpath;

import java.util.*;

public class Dijkstra {

    // Helper class to store node with its current distance
    private static class NodeDistance {
        Node node;
        double distance;

        NodeDistance(Node node, double distance) {
            this.node = node;
            this.distance = distance;
        }
    }

    public static List<Node> findShortestPath(Graph graph, Node start, Node end) {
        if (graph == null || start == null || end == null) {
            return null;
        }

        Map<Node, Double> dist = new HashMap<>();
        Map<Node, Node> prev = new HashMap<>();
        Set<Node> visited = new HashSet<>();

        // Use NodeDistance wrapper for proper priority queue comparison
        PriorityQueue<NodeDistance> pq = new PriorityQueue<>(
                Comparator.comparingDouble(nd -> nd.distance)
        );

        // Initialize distances
        for (Node node : graph.getAllNodes()) {
            dist.put(node, Double.MAX_VALUE);
            prev.put(node, null);
        }

        dist.put(start, 0.0);
        pq.add(new NodeDistance(start, 0.0));

        while (!pq.isEmpty()) {
            NodeDistance currentND = pq.poll();
            Node current = currentND.node;

            // Skip if already visited (handles duplicates in queue)
            if (visited.contains(current)) {
                continue;
            }
            visited.add(current);

            // Early exit if we reached the destination
            if (current.equals(end)) {
                break;
            }

            // Get edges for current node
            List<Edge> edges = graph.getAdjacencyList().get(current);
            if (edges == null) {
                continue;
            }

            for (Edge edge : edges) {
                Node neighbor = edge.to;

                // Skip if already visited
                if (visited.contains(neighbor)) {
                    continue;
                }

                double alt = dist.get(current) + edge.weight;

                if (alt < dist.get(neighbor)) {
                    dist.put(neighbor, alt);
                    prev.put(neighbor, current);
                    pq.add(new NodeDistance(neighbor, alt));
                }
            }
        }

        // Reconstruct path
        List<Node> path = new ArrayList<>();
        Node step = end;

        // Check if path exists
        if (prev.get(end) == null && !start.equals(end)) {
            return null; // No path found
        }

        while (step != null) {
            path.add(step);
            step = prev.get(step);
        }

        Collections.reverse(path);
        return path.size() > 1 ? path : null;
    }
}