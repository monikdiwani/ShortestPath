package com.example.shortestpath;

import android.util.Log;
import java.util.*;
public class Graph {
    private Map<Node, List<Edge>> adjacencyList = new HashMap<>();
    private Map<Long, Node> nodeIdMap = new HashMap<>();
    private Map<String, Node> nameMap = new HashMap<>();

    public void addNode(Node node) {
        if (node == null) return;
        adjacencyList.putIfAbsent(node, new ArrayList<>());
        nodeIdMap.put(node.id, node);

        if (node.name != null && !node.name.isEmpty()) {
            nameMap.put(node.name.trim().toLowerCase(), node);
        }
    }

    public void addEdge(Node start, Node end, double weight, String name) {
        if (start == null || end == null) return;
        adjacencyList.computeIfAbsent(start, k -> new ArrayList<>()).add(new Edge(start, end, weight, name));
        adjacencyList.computeIfAbsent(end, k -> new ArrayList<>()).add(new Edge(end, start, weight, name));
    }

    public Node getNodeById(long id) {
        return nodeIdMap.get(id);
    }

    public Node getNodeByName(String name) {
        if (name == null) return null;
        return nameMap.get(name.trim().toLowerCase());
    }

    public List<Node> getAllNodes() {
        return new ArrayList<>(adjacencyList.keySet());
    }

    public Map<Node, List<Edge>> getAdjacencyList() {
        return adjacencyList;
    }

    public Node getNearestNode(double lat, double lon) {
        Node nearest = null;
        double minDist = Double.MAX_VALUE;
        for (Node node : adjacencyList.keySet()) {
            double dist = Math.pow(node.lat - lat, 2) + Math.pow(node.lon - lon, 2);
            if (dist < minDist) {
                minDist = dist;
                nearest = node;
            }
        }
        return nearest;
    }

    public List<Edge> getAllEdges() {
        List<Edge> edges = new ArrayList<>();
        for (List<Edge> edgeList : adjacencyList.values()) {
            edges.addAll(edgeList);
        }
        return edges;
    }
}
