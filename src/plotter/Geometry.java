package plotter;

import java.util.*;

final class Geometry {
    enum Tool { Pen, Erase, Line, Box, Fill, Oval, Disc, Ruler, Label, Select, Curve, Road, Stamp }
    record Point(int x, int z) {
        Point offset(int dx, int dz) { return new Point(x + dx, z + dz); }
    }

    record View(double centerX, double centerZ, double size, int width, int height) {
        Point pick(double x, double y) {
            return new Point((int) Math.floor(centerX + (x - width / 2.0) / size),
                (int) Math.floor(centerZ + (y - height / 2.0) / size));
        }

        int x(int block) { return (int) Math.round(width / 2.0 + (block - centerX) * size); }
        int y(int block) { return (int) Math.round(height / 2.0 + (block - centerZ) * size); }
    }

    static void draw(Set<Point> output, Tool tool, Point start, Point end, int brush) {
        int left = Math.min(start.x, end.x), top = Math.min(start.z, end.z);
        int dx = Math.abs(end.x - start.x), dz = Math.abs(end.z - start.z);
        int length = Math.max(dx, dz);
        if (length > 4096) throw new IllegalArgumentException("Stroke too long");
        switch (tool) {
            case Box, Select -> {
                for (int i = 0; i <= dx; i++) {
                    mark(output, left + i, top, brush);
                    mark(output, left + i, top + dz, brush);
                }
                for (int i = 1; i < dz; i++) {
                    mark(output, left, top + i, brush);
                    mark(output, left + dx, top + i, brush);
                }
            }
            case Oval, Disc, Fill -> {
                if ((dx + 1L) * (dz + 1) > 262144) throw new IllegalArgumentException("Area too large");
                for (int x = 0; x <= dx; x++) {
                    for (int z = 0; z <= dz; z++) {
                        if (tool == Tool.Fill || inside(x, z, dx, dz)) {
                            if (tool != Tool.Oval || !inside(x + 1, z, dx, dz) || !inside(x - 1, z, dx, dz)
                                || !inside(x, z + 1, dx, dz) || !inside(x, z - 1, dx, dz)) {
                                mark(output, left + x, top + z, tool == Tool.Oval ? brush : 1);
                            }
                        }
                    }
                }
            }
            default -> {
                for (int i = 0; i <= length; i++) {
                    double t = i / (double) Math.max(1, length);
                    mark(output, start.x + (int) Math.round(t * (end.x - start.x)),
                        start.z + (int) Math.round(t * (end.z - start.z)), brush);
                }
            }
        }
    }

    private static boolean inside(int x, int z, int dx, int dz) {
        double a = (2.0 * x - dx) / (dx + 1), b = (2.0 * z - dz) / (dz + 1);
        return a * a + b * b <= 1;
    }

    private static void mark(Set<Point> output, int x, int z, int width) {
        for (int i = 0; i < width; i++) {
            for (int j = 0; j < width; j++) {
                output.add(new Point(x + i - width / 2, z + j - width / 2));
                if (output.size() > 65536) throw new IllegalArgumentException("Stroke exceeds 65536 blocks");
            }
        }
    }
}
