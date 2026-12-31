package plotter;

import java.util.*;
import static plotter.Geometry.*;

final class Route {
    final Point[] nodes;

    Route(Point a, Point b) {
        nodes = new Point[]{a, interpolate(a, b, 1), interpolate(a, b, 2), b};
    }

    private static Point interpolate(Point a, Point b, int step) {
        return a.offset((int) Math.round((b.x() - a.x()) * step / 3.0),
            (int) Math.round((b.z() - a.z()) * step / 3.0));
    }

    static Point snap(Point start, Point end) {
        int x = end.x() - start.x(), z = end.z() - start.z();
        double angle = Math.atan2(z, x);
        int sector = Math.floorMod((int) Math.round(angle * 4 / Math.PI), 8);
        if (sector % 4 == 0) return start.offset(x, 0);
        if (sector % 4 == 2) return start.offset(0, z);
        int distance = (Math.abs(x) + Math.abs(z) + 1) / 2;
        return start.offset(Integer.signum(x) * distance, Integer.signum(z) * distance);
    }

    static int[] offsets(String value) {
        if (value.isBlank()) return new int[0];
        String[] parts = value.split(",", -1);
        if (parts.length > 8) throw new IllegalArgumentException("Use up to 8 offsets");
        int[] result = new int[parts.length];
        for (int i = 0; i < parts.length; i++) {
            try {
                result[i] = Integer.parseInt(parts[i].trim());
                if (result[i] == 0 || Math.abs((long) result[i]) > 128) throw new NumberFormatException();
            } catch (NumberFormatException failure) {
                throw new IllegalArgumentException("Offsets from -128 to 128, e.g. -4,4");
            }
        }
        return result;
    }

    // Trace each signed normal offset independently, bridging consecutive rounded samples.
    void trace(Set<Point> output, int width, int[] offsets, boolean curved) {
        Point a = nodes[0], b = nodes[1], c = nodes[2], d = nodes[3];
        double length = 0;
        for (int i = 1; i < 4; i++) {
            length += Math.hypot(nodes[i].x() - nodes[i - 1].x(), nodes[i].z() - nodes[i - 1].z());
        }
        if (length > 8192) throw new IllegalArgumentException("Route too long");
        int steps = Math.max(1, (int) Math.ceil(length * 2));
        Point[] previous = new Point[offsets.length + 1];
        double nx = 0, nz = 1;
        for (int i = 0; i <= steps; i++) {
            double t = (double) i / steps, u = 1 - t;
            double x = curved ? cubic(a.x(), b.x(), c.x(), d.x(), u, t) : a.x() * u + d.x() * t;
            double z = curved ? cubic(a.z(), b.z(), c.z(), d.z(), u, t) : a.z() * u + d.z() * t;
            double dx = curved ? tangent(a.x(), b.x(), c.x(), d.x(), u, t) : d.x() - a.x();
            double dz = curved ? tangent(a.z(), b.z(), c.z(), d.z(), u, t) : d.z() - a.z();
            double magnitude = Math.hypot(dx, dz);
            if (magnitude > 0) {
                nx = -dz / magnitude;
                nz = dx / magnitude;
            }
            for (int lane = 0; lane < previous.length; lane++) {
                int offset = lane == 0 ? 0 : offsets[lane - 1];
                Point point = new Point((int) Math.round(x + nx * offset), (int) Math.round(z + nz * offset));
                Point from = previous[lane];
                if (point.equals(from)) continue;
                Geometry.draw(output, Tool.Line, from == null ? point : from, point, lane == 0 ? width : 1);
                previous[lane] = point;
            }
        }
    }

    private static double cubic(int a, int b, int c, int d, double u, double t) {
        return u * u * u * a + 3 * u * u * t * b + 3 * u * t * t * c + t * t * t * d;
    }

    private static double tangent(int a, int b, int c, int d, double u, double t) {
        return u * u * (b - a) + 2 * u * t * (c - b) + t * t * (d - c);
    }
}
