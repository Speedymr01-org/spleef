package com.Speedymr01.spleef.arena;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/**
 * Works out the points of a cuboid outline so an arena's bounds can be drawn with particles
 * while the arena is being built.
 *
 * <p>The outline is the twelve edges of the box, sampled so that two neighbouring particles are
 * never further apart than the configured spacing. The result is a plain list of coordinates,
 * which keeps the geometry independent of Bukkit and testable without a server.
 */
public final class ArenaOutline {

    /** Smallest distance between two particles on an edge. */
    public static final double MIN_SPACING = 0.25;

    /** Largest distance between two particles on an edge. */
    public static final double MAX_SPACING = 4.0;

    /** Spacing used when the configured value is missing or unusable. */
    public static final double DEFAULT_SPACING = 1.0;

    /**
     * Upper bound for the number of points in one outline. Big regions are sampled more coarsely
     * so a single redraw never floods the client with particles.
     */
    public static final int MAX_POINTS = 1200;

    /** A point on the outline, in world coordinates. */
    public record Point(double x, double y, double z) {
    }

    private ArenaOutline() {
    }

    /**
     * Keeps a configured spacing inside the supported range.
     *
     * @return the spacing to use, never below {@link #MIN_SPACING} or above {@link #MAX_SPACING}
     */
    public static double clampSpacing(double spacing) {
        if (Double.isNaN(spacing) || spacing <= 0) {
            return DEFAULT_SPACING;
        }
        return Math.min(MAX_SPACING, Math.max(MIN_SPACING, spacing));
    }

    /**
     * The points of the twelve edges of the box, at most {@code spacing} blocks apart. The corners
     * are always included, and a corner shared by several edges appears only once. The order of
     * the corners does not matter: a smaller coordinate is always the minimum.
     */
    public static List<Point> edges(double minX, double minY, double minZ,
                                    double maxX, double maxY, double maxZ,
                                    double spacing) {
        double x1 = Math.min(minX, maxX);
        double y1 = Math.min(minY, maxY);
        double z1 = Math.min(minZ, maxZ);
        double x2 = Math.max(minX, maxX);
        double y2 = Math.max(minY, maxY);
        double z2 = Math.max(minZ, maxZ);

        // The twelve edges as x1,y1,z1 -> x2,y2,z2.
        double[][] edges = {
                {x1, y1, z1, x2, y1, z1},
                {x2, y1, z1, x2, y1, z2},
                {x2, y1, z2, x1, y1, z2},
                {x1, y1, z2, x1, y1, z1},
                {x1, y2, z1, x2, y2, z1},
                {x2, y2, z1, x2, y2, z2},
                {x2, y2, z2, x1, y2, z2},
                {x1, y2, z2, x1, y2, z1},
                {x1, y1, z1, x1, y2, z1},
                {x2, y1, z1, x2, y2, z1},
                {x2, y1, z2, x2, y2, z2},
                {x1, y1, z2, x1, y2, z2}
        };

        double totalLength = 0;
        for (double[] edge : edges) {
            totalLength += length(edge);
        }

        double step = clampSpacing(spacing);
        if (totalLength / step > MAX_POINTS) {
            step = totalLength / MAX_POINTS;
        }

        Set<Point> points = new LinkedHashSet<>();
        for (double[] edge : edges) {
            addEdge(points, edge, step);
        }
        return new ArrayList<>(points);
    }

    private static double length(double[] edge) {
        double dx = edge[3] - edge[0];
        double dy = edge[4] - edge[1];
        double dz = edge[5] - edge[2];
        return Math.sqrt(dx * dx + dy * dy + dz * dz);
    }

    /**
     * Adds the points of one edge. The end of the edge is left out because it is the start of the
     * next edge, which keeps the shared corners from being drawn twice.
     */
    private static void addEdge(Set<Point> points, double[] edge, double step) {
        double dx = edge[3] - edge[0];
        double dy = edge[4] - edge[1];
        double dz = edge[5] - edge[2];
        double edgeLength = Math.sqrt(dx * dx + dy * dy + dz * dz);
        if (edgeLength == 0) {
            points.add(new Point(edge[0], edge[1], edge[2]));
            return;
        }
        int steps = Math.max(1, (int) Math.ceil(edgeLength / step));
        for (int i = 0; i < steps; i++) {
            double t = (double) i / steps;
            points.add(new Point(edge[0] + dx * t, edge[1] + dy * t, edge[2] + dz * t));
        }
    }
}
