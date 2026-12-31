package plotter;

import java.util.*;
import static plotter.Geometry.*;
import static plotter.Plans.*;

final class Selection {
    final Map<Point, Ink> pattern = new HashMap<>();
    final Set<Point> original = new HashSet<>();
    int width, depth;
    Point origin;
    boolean move;

    Selection(Layer source, Point start, Point end) {
        origin = new Point(Math.min(start.x(), end.x()), Math.min(start.z(), end.z()));
        width = Math.abs(start.x() - end.x()) + 1;
        depth = Math.abs(start.z() - end.z()) + 1;
        source.cells.forEach((point, ink) -> {
            int x = point.x() - origin.x(), z = point.z() - origin.z();
            if (x >= 0 && x < width && z >= 0 && z < depth) {
                pattern.put(new Point(x, z), ink);
                original.add(point);
            }
        });
    }

    Selection duplicate() {
        Layer source = new Layer("Stamp");
        source.cells.putAll(pattern);
        return new Selection(source, new Point(0, 0), new Point(width - 1, depth - 1));
    }

    void transform(boolean rotate) {
        Map<Point, Ink> previous = new HashMap<>(pattern);
        pattern.clear();
        previous.forEach((point, ink) -> {
            Point changed = rotate ? new Point(depth - 1 - point.z(), point.x())
                : new Point(width - 1 - point.x(), point.z());
            pattern.put(changed, ink);
        });
        if (rotate) {
            int old = width;
            width = depth;
            depth = old;
        }
    }

    void place(Layer target, Point anchor) {
        if (move) original.forEach(target.cells::remove);
        pattern.forEach((point, ink) -> target.cells.put(anchor.offset(point.x(), point.z()), ink));
    }
}
