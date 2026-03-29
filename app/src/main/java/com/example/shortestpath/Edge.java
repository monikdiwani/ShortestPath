package com.example.shortestpath;

public class Edge {
    public Node from;
    public Node to;
    public double weight;
    public String name;

    public Edge(Node from, Node to, double weight, String name) {
        this.from = from;
        this.to = to;
        this.weight = weight;
        this.name = name;
    }
}
