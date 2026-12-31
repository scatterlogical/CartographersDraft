package plotter;

import java.io.*;
import java.nio.file.*;
import java.util.*;
import static plotter.Geometry.*;

final class Preferences {
    int color = 0x42e2d4, brush = 1, grid = 1, range = 96, alpha = 32;
    int left = 28, top = -1;
    boolean solo, layers, complete = true, roadEdges;
    Tool tool = Tool.Pen;
    String offsets = "-4,4";
    final List<Integer> recent = new ArrayList<>();
    final TreeMap<String, String> stamps = new TreeMap<>();
    final Path path;

    Preferences(Path path) {
        this.path = path;
        if (!Files.exists(path)) return;
        Properties values = new Properties();
        try (var input = Files.newInputStream(path)) {
            values.load(input);
            brush = Math.clamp(Integer.parseInt(values.getProperty("brush", "1")), 1, 15);
            grid = Math.clamp(Integer.parseInt(values.getProperty("grid", "1")), 0, 16);
            range = Math.clamp(Integer.parseInt(values.getProperty("range", "96")), 8, 192);
            alpha = Math.clamp(Integer.parseInt(values.getProperty("alpha", "32")), 5, 100);
            color = Integer.parseInt(values.getProperty("color", "4383444")) & 0xffffff;
            solo = Boolean.parseBoolean(values.getProperty("solo", "false"));
            left = Integer.parseInt(values.getProperty("left", "28"));
            top = Integer.parseInt(values.getProperty("top", "-1"));
            roadEdges = Boolean.parseBoolean(values.getProperty("edges", "false"));
            layers = Boolean.parseBoolean(values.getProperty("layers", "false"));
            complete = Boolean.parseBoolean(values.getProperty("complete", "true"));
            tool = Tool.valueOf(values.getProperty("tool", "Pen"));
            if (tool == Tool.Stamp) tool = Tool.Select;
            String list = values.getProperty("offsets", "-4,4");
            Route.offsets(list);
            offsets = list;
            for (String key : values.stringPropertyNames()) {
                if (key.startsWith("stamp.")) stamps.put(key.substring(6), values.getProperty(key));
            }
            for (String rgb : values.getProperty("recent", "").split(",")) {
                if (!rgb.isBlank() && recent.size() < 5) recent.add(Integer.parseInt(rgb) & 0xffffff);
            }
        } catch (IOException | IllegalArgumentException failure) {
            System.getLogger("Draft").log(System.Logger.Level.WARNING, "Cannot load settings", failure);
        }
    }

    void choose(int rgb) {
        color = rgb & 0xffffff;
        recent.remove(Integer.valueOf(color));
        recent.addFirst(color);
        if (recent.size() > 5) recent.removeLast();
    }

    void save() throws IOException {
        var values = new Properties();
        values.setProperty("brush", "" + brush);
        values.setProperty("grid", "" + grid);
        values.setProperty("color", "" + color);
        values.setProperty("range", "" + range);
        values.setProperty("alpha", "" + alpha);
        values.setProperty("solo", "" + solo);
        values.setProperty("complete", "" + complete);
        values.setProperty("left", "" + left);
        values.setProperty("top", "" + top);
        values.setProperty("edges", "" + roadEdges);
        values.setProperty("layers", "" + layers);
        values.setProperty("offsets", offsets);
        values.setProperty("tool", tool.name());
        stamps.forEach((key, value) -> values.setProperty("stamp." + key, value));
        values.setProperty("recent", String.join(",", recent.stream().map(Object::toString).toList()));
        Files.createDirectories(path.getParent());
        Path temporary = Files.createTempFile(path.getParent(), "draft", ".tmp");
        try (var stream = Files.newOutputStream(temporary)) {
            values.store(stream, "Cartographer's Draft");
        }
        Files.move(temporary, path, StandardCopyOption.REPLACE_EXISTING);
    }
}
