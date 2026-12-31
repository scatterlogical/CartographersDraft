package plotter;

import java.io.IOException;
import java.nio.file.Files;
import java.util.*;
import static plotter.Geometry.*;
import static plotter.Plans.*;

public class Checks {
    public static void main(String[] args) throws Exception {
        for (int zoom = 1; zoom <= 32; zoom *= 2) {
            var view = new View(-348.5, 286.5, zoom, 1919, 1079);
            for (int x = -380; x < -320; x++) {
                Point point = view.pick(view.x(x) + (zoom - 1) / 2.0, view.y(286) + (zoom - 1) / 2.0);
                assert point.equals(new Point(x, 286)) : point;
            }
        }
        var pixels = new HashSet<Point>();
        var a = new Point(-3, -1);
        var b = new Point(3, 2);
        Geometry.draw(pixels, Tool.Box, b, a, 1);
        assert pixels.size() == 18;
        Geometry.draw(pixels, Tool.Fill, a, b, 1);
        assert pixels.size() == 28;
        pixels.clear();
        Geometry.draw(pixels, Tool.Line, a, a.offset(6, 0), 3);
        assert pixels.size() == 27;
        for (var tool : List.of(Tool.Oval, Tool.Disc)) {
            pixels.clear();
            Geometry.draw(pixels, tool, a, a.offset(10, 10), 1);
            assert pixels.contains(a.offset(5, 5)) == (tool == Tool.Disc);
            for (Point point : pixels) {
                assert pixels.contains(new Point(4 - point.x(), point.z()));
                assert pixels.contains(new Point(point.x(), 8 - point.z()));
            }
        }
        var folder = Files.createTempDirectory("draft");
        var file = folder.resolve("test.draft");
        var plans = new Plans(file, -60);
        var ink = new Ink(0xffffff, "Roof");
        plans.edit(() -> {
            plans.current().cells.put(a, ink);
            plans.current().cells.put(b, ink);
            plans.current().project = true;
        });
        var selection = new Selection(plans.current(), b, a);
        var initial = new HashMap<>(selection.pattern);
        for (int turn = 0; turn < 4; turn++) selection.transform(true);
        assert selection.pattern.equals(initial);
        selection.transform(false);
        selection.transform(false);
        assert selection.pattern.equals(initial);
        selection.move = true;
        plans.edit(() -> selection.place(plans.current(), b));
        assert plans.current().cells.size() == 2 && !plans.current().cells.containsKey(a);
        plans.history(false);
        assert plans.current().cells.containsKey(a);
        plans.history(true);
        assert !plans.current().cells.containsKey(a);
        plans.importLayer(plans.exportLayer());
        assert plans.layers.size() == 5;
        var reload = new Plans(file, 64);
        assert reload.current().project && reload.current().height == -60;
        assert reload.current().cells.equals(plans.current().cells);
        try {
            reload.importLayer("Plot1-AAAA");
            throw new AssertionError();
        } catch (IOException expected) {
            assert reload.layers.size() == 5;
        }
        Files.delete(file);
        Files.delete(folder);
        System.out.println("Draft geometry, selection, history, sharing and persistence passed");
    }
}
