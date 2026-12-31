package plotter;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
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
        assert Plans.readStamp(Plans.stamp(selection)).pattern.equals(selection.pattern);
        reload.delete();
        assert reload.layers.size() == 4;
        reload.history(false);
        assert reload.layers.size() == 5;
        reload.reorder(4, 1);
        assert reload.active == 1;
        reload.merge();
        assert reload.layers.size() == 4 && reload.active == 0;
        reload.current().locked = true;
        try {
            reload.delete();
            throw new AssertionError();
        } catch (IllegalArgumentException expected) {
            assert reload.layers.size() == 4;
        }
        reload.current().terrain = true;
        reload.current().elevations.put(b, -59);
        reload.save();
        assert new Plans(file, 64).current().elevations.get(b) == -59;
        var settings = new Preferences(folder.resolve("prefs"));
        settings.choose(0xaabbcc);
        settings.left = 78;
        settings.layers = true;
        settings.stamps.put("Roof", Plans.stamp(selection));
        settings.save();
        var restored = new Preferences(settings.path);
        assert restored.left == 78 && restored.layers && restored.color == 0xaabbcc;
        assert Plans.readStamp(restored.stamps.get("Roof")).pattern.equals(selection.pattern);
        Files.delete(settings.path);
        for (int width = 1; width <= 15; width++) {
            pixels.clear();
            Geometry.draw(pixels, Tool.Pen, a, a, width);
            assert pixels.size() == width * width;
            assert pixels.contains(a.offset(-width / 2, -width / 2));
        }
        assert Route.snap(a, a.offset(10, 8)).equals(a.offset(9, 9));
        var route = new Route(a, a.offset(20, 0));
        pixels.clear();
        route.trace(pixels, 3, Route.offsets("-4,4"), false);
        assert pixels.size() == 23 * 3 + 42;
        route.nodes[1] = a.offset(0, 24);
        route.nodes[2] = a.offset(20, -24);
        pixels.clear();
        route.trace(pixels, 2, Route.offsets("-5,5"), true);
        assert pixels.contains(a) && pixels.contains(route.nodes[3]);
        var target = new Layer("Test");
        pixels.forEach(point -> target.cells.put(point, ink));
        assert target.cells.keySet().equals(pixels);
        Files.delete(file);
        // 7 by 4 outline from the Alpha 1 smoke world.
        byte[] legacy = Base64.getDecoder().decode(
            "H4sIAAAAAAAA/wvwCWFkgAAWBm63/NK8lMSSzPy8YrCo2////4+AWEJAxg8gzcjg9OgKAwOQ9xOF9wNsAoz3" +
            "C1UOiP+j8P7Beb9RzUSR+4Mi9wtF7i+K3G8UuX8ocn8w5BDu/Isqh+LOfwg5Btag/MQUpBCBhBdQND8NQ5TT" +
            "NzE5IzMvtagSTQYAlxuS62oBAAA=");
        Files.write(file, legacy);
        Plans loaded = new Plans(file, 0);
        assert loaded.current().cells.size() == 18;
        loaded.save();
        Path backup = folder.resolve("test.draft.alpha1");
        assert Arrays.equals(legacy, Files.readAllBytes(backup));
        Plans modern = new Plans(file, 100);
        assert modern.current().cells.equals(loaded.current().cells);
        assert modern.current().height == loaded.current().height;
        Files.delete(backup);
        Files.delete(file);
        Files.delete(folder);
        System.out.println("Draft geometry, selection, history, sharing and persistence passed");
    }
}
