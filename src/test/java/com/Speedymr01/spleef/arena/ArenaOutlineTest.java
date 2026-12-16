package com.Speedymr01.spleef.arena;

import org.junit.jupiter.api.Test;

import java.util.HashSet;
import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ArenaOutlineTest {

    private static final double EPS = 1e-9;

    private static ArenaOutline.Point corner(double x, double y, double z) {
        return new ArenaOutline.Point(x, y, z);
    }

    @Test
    void edges_containsAllEightCorners() {
        List<ArenaOutline.Point> points = ArenaOutline.edges(0, 0, 0, 4, 2, 6, 1.0);
        Set<ArenaOutline.Point> set = new HashSet<>(points);

        for (double x : new double[]{0, 4}) {
            for (double y : new double[]{0, 2}) {
                for (double z : new double[]{0, 6}) {
                    assertTrue(set.contains(corner(x, y, z)),
                            "corner " + x + "," + y + "," + z + " should be drawn");
                }
            }
        }
    }

    @Test
    void edges_drawsEveryPointOnlyOnce() {
        List<ArenaOutline.Point> points = ArenaOutline.edges(-3, 10, 2, 7, 14, 11, 1.0);

        assertEquals(new HashSet<>(points).size(), points.size(),
                "corners shared by several edges must not be drawn twice");
    }

    @Test
    void edges_everyPointLiesOnTheBox() {
        List<ArenaOutline.Point> points = ArenaOutline.edges(-3, 10, 2, 7, 14, 11, 1.0);
        assertTrue(!points.isEmpty());

        for (ArenaOutline.Point p : points) {
            int onBounds = 0;
            if (p.x() == -3 || p.x() == 7) onBounds++;
            if (p.y() == 10 || p.y() == 14) onBounds++;
            if (p.z() == 2 || p.z() == 11) onBounds++;
            assertTrue(onBounds >= 2, "point " + p + " should sit on an edge");
            assertTrue(p.x() >= -3 - EPS && p.x() <= 7 + EPS
                    && p.y() >= 10 - EPS && p.y() <= 14 + EPS
                    && p.z() >= 2 - EPS && p.z() <= 11 + EPS,
                    "point " + p + " should stay inside the box");
        }
    }

    @Test
    void edges_areEvenlySpacedAtMostTheConfiguredDistanceApart() {
        // A box that is only one block long becomes a single straight line.
        List<ArenaOutline.Point> points = ArenaOutline.edges(0, 0, 0, 10, 0, 0, 1.25);
        points.sort((a, b) -> Double.compare(a.x(), b.x()));

        assertEquals(9, points.size(), "both corners with 1.25 spacing needs 9 points");
        assertEquals(0.0, points.get(0).x(), EPS);
        assertEquals(10.0, points.get(points.size() - 1).x(), EPS);
        for (int i = 1; i < points.size(); i++) {
            double gap = points.get(i).x() - points.get(i - 1).x();
            assertTrue(gap <= 1.25 + EPS, "gap " + gap + " must not exceed the configured spacing");
            assertEquals(1.25, gap, EPS, "the points should be evenly spaced");
        }
    }

    @Test
    void edges_spacingBelowMinimumIsRaisedToMinimum() {
        List<ArenaOutline.Point> points = ArenaOutline.edges(0, 0, 0, 4, 0, 0, 0.001);
        points.sort((a, b) -> Double.compare(a.x(), b.x()));

        assertEquals(17, points.size(), "4 blocks at the minimum spacing of 0.25 needs 17 points");
        for (int i = 1; i < points.size(); i++) {
            double gap = points.get(i).x() - points.get(i - 1).x();
            assertTrue(gap <= ArenaOutline.MIN_SPACING + EPS, "gap " + gap + " must respect the minimum spacing");
            assertEquals(ArenaOutline.MIN_SPACING, gap, EPS);
        }
    }

    @Test
    void edges_hugeBoxIsCappedSoOneRedrawStaysCheap() {
        List<ArenaOutline.Point> points = ArenaOutline.edges(0, 0, 0, 5000, 5000, 5000, 0.25);

        assertNotNull(points);
        assertTrue(!points.isEmpty());
        assertTrue(points.size() <= ArenaOutline.MAX_POINTS + 12,
                "a huge box should be sampled coarser, got " + points.size() + " points");
    }

    @Test
    void edges_degenerateBoxBecomesASinglePoint() {
        List<ArenaOutline.Point> points = ArenaOutline.edges(3, 4, 5, 3, 4, 5, 1.0);

        assertEquals(List.of(corner(3, 4, 5)), points);
    }

    @Test
    void edges_cornerOrderDoesNotMatter() {
        Set<ArenaOutline.Point> forward = new HashSet<>(ArenaOutline.edges(0, 0, 0, 4, 2, 6, 1.0));
        Set<ArenaOutline.Point> reversed = new HashSet<>(ArenaOutline.edges(4, 2, 6, 0, 0, 0, 1.0));

        assertEquals(forward, reversed, "swapped corners should describe the same box");
    }

    @Test
    void clampSpacing_keepsValuesInsideTheSupportedRange() {
        assertEquals(ArenaOutline.MIN_SPACING, ArenaOutline.clampSpacing(0.01));
        assertEquals(ArenaOutline.MAX_SPACING, ArenaOutline.clampSpacing(100.0));
        assertEquals(1.0, ArenaOutline.clampSpacing(1.0));
        assertEquals(ArenaOutline.DEFAULT_SPACING, ArenaOutline.clampSpacing(0));
        assertEquals(ArenaOutline.DEFAULT_SPACING, ArenaOutline.clampSpacing(-2));
        assertEquals(ArenaOutline.DEFAULT_SPACING, ArenaOutline.clampSpacing(Double.NaN));
    }
}
