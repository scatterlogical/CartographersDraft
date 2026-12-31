package plotter;

import java.io.*;
import java.nio.file.*;
import java.util.*;
import java.util.zip.*;
import static plotter.Geometry.*;

final class Plans {
    record Ink(int color, String label) {}

    static final class Layer {
        String name;
        boolean visible = true, locked;
        int opacity = 70;
        int height;
        boolean project, terrain;
        int accent = 0x42e2d4;
        final Map<Point, Integer> elevations = new HashMap<>();
        final Map<Point, Ink> cells = new HashMap<>();

        Layer(String name) { this.name = name; }

        Layer copy() {
            Layer result = new Layer(name);
            result.visible = visible;
            result.locked = locked;
            result.opacity = opacity;
            result.height = height;
            result.project = project;
            result.terrain = terrain;
            result.accent = accent;
            result.elevations.putAll(elevations);
            result.cells.putAll(cells);
            return result;
        }
    }

    final Path path;
    final List<Layer> layers = new ArrayList<>();
    int active;
    private final Deque<byte[]> undo = new ArrayDeque<>(), redo = new ArrayDeque<>();
    boolean dirty, sampled;
    private boolean legacy;

    Plans(Path path, int height) throws IOException {
        this.path = path;
        if (Files.exists(path)) {
            byte[] original = Files.readAllBytes(path);
            restore(original);
            try (var input = new DataInputStream(new GZIPInputStream(new ByteArrayInputStream(original)))) {
                legacy = input.readInt() == 0x504c5401;
            }
        } else {
            for (String name : List.of("Foundations", "Roads", "Roofs", "Machinery")) {
                Layer layer = new Layer(name);
                layer.height = height;
                layer.accent = new int[]{0x42e2d4, 0xffca54, 0xe95463, 0x639fff}[layers.size()];
                layers.add(layer);
            }
        }
    }

    Layer current() { return layers.get(active); }

    private byte[] encode(boolean single) throws IOException {
        var bytes = new ByteArrayOutputStream();
        try (var out = new DataOutputStream(new GZIPOutputStream(bytes))) {
            out.writeInt(0x504c5402);
            out.writeInt(single ? 0 : active);
            out.writeInt(single ? 1 : layers.size());
            for (Layer layer : single ? List.of(current()) : layers) {
                out.writeUTF(layer.name);
                out.writeBoolean(layer.visible);
                out.writeBoolean(layer.locked);
                out.writeInt(layer.opacity);
                out.writeInt(layer.height);
                out.writeBoolean(layer.project);
                out.writeInt(layer.accent);
                out.writeBoolean(layer.terrain);
                out.writeInt(layer.cells.size());
                for (var entry : layer.cells.entrySet()) {
                    out.writeInt(entry.getKey().x());
                    out.writeInt(entry.getKey().z());
                    out.writeInt(entry.getValue().color());
                    out.writeUTF(entry.getValue().label());
                    if (layer.terrain) out.writeInt(layer.elevations.getOrDefault(entry.getKey(), Integer.MIN_VALUE));
                }
            }
        }
        return bytes.toByteArray();
    }

    private static void require(boolean valid) throws IOException {
        if (!valid) throw new IOException("Invalid plan or size limit exceeded");
    }

    private void restore(byte[] bytes) throws IOException {
        try (var in = new DataInputStream(new GZIPInputStream(new ByteArrayInputStream(bytes)))) {
            int version = in.readInt();
            require(version == 0x504c5401 || version == 0x504c5402);
            boolean modern = version == 0x504c5402;
            int index = in.readInt(), count = in.readInt(), remaining = 150000;
            require(index >= 0 && index < count && count <= 64);
            List<Layer> loaded = new ArrayList<>();
            for (int i = 0; i < count; i++) {
                Layer layer = new Layer(in.readUTF());
                layer.visible = in.readBoolean();
                layer.locked = in.readBoolean();
                layer.opacity = in.readInt();
                layer.height = in.readInt();
                require(Math.abs((long) layer.height) <= 1000000);
                layer.project = in.readBoolean();
                if (modern) {
                    layer.accent = in.readInt() & 0xffffff;
                    layer.terrain = in.readBoolean();
                }
                require(layer.name.length() <= 40 && layer.opacity >= 10 && layer.opacity <= 100);
                int size = in.readInt();
                require(size >= 0 && size <= remaining);
                remaining -= size;
                for (int j = 0; j < size; j++) {
                    Point point = new Point(in.readInt(), in.readInt());
                    Ink ink = new Ink(in.readInt(), in.readUTF());
                    require(Math.abs((long) point.x()) <= 31000000 && Math.abs((long) point.z()) <= 31000000);
                    require(ink.label.length() <= 80);
                    layer.cells.put(point, ink);
                    if (layer.terrain) {
                        int y = in.readInt();
                        if (y != Integer.MIN_VALUE) layer.elevations.put(point, y);
                    }
                }
                loaded.add(layer);
            }
            require(in.read() == -1);
            layers.clear();
            layers.addAll(loaded);
            active = index;
        }
    }

    String exportLayer() throws IOException {
        return "Plot2-" + Base64.getEncoder().encodeToString(encode(true));
    }

    void importLayer(String code) throws IOException {
        require((code.startsWith("Plot1-") || code.startsWith("Plot2-")) && code.length() <= 4000000);
        Plans incoming = new Plans();
        incoming.restore(Base64.getDecoder().decode(code.substring(6)));
        require(incoming.layers.size() == 1);
        edit(() -> add(incoming.current()));
    }

    private Plans() { path = null; }

    void add(Layer layer) {
        active = layers.size();
        layers.add(layer);
    }

    void delete() throws IOException {
        if (current().locked) throw new IllegalArgumentException("Unlock this layer before deleting it");
        if (layers.size() == 1) throw new IllegalArgumentException("Keep at least one layer");
        edit(() -> {
            layers.remove(active);
            active = Math.min(active, layers.size() - 1);
        });
    }

    void merge() throws IOException {
        if (active == 0) throw new IllegalArgumentException("No layer below this one");
        Layer top = current(), below = layers.get(active - 1);
        if (top.locked || below.locked) throw new IllegalArgumentException("Unlock both layers to merge");
        edit(() -> {
            below.cells.putAll(top.cells);
            below.elevations.keySet().removeAll(top.cells.keySet());
            if (below.terrain) below.elevations.putAll(top.elevations);
            layers.remove(active--);
        });
    }

    void reorder(int source, int target) throws IOException {
        if (source == target || target < 0 || target >= layers.size()) return;
        edit(() -> {
            layers.add(target, layers.remove(source));
            active = target;
        });
    }

    static String stamp(Selection selection) throws IOException {
        Plans holder = new Plans();
        Layer pattern = new Layer(selection.width + "," + selection.depth);
        pattern.cells.putAll(selection.pattern);
        holder.add(pattern);
        return holder.exportLayer();
    }

    static Selection readStamp(String code) throws IOException {
        require(code.startsWith("Plot2-") && code.length() <= 4000000);
        Plans holder = new Plans();
        holder.restore(Base64.getDecoder().decode(code.substring(6)));
        Layer pattern = holder.current();
        String[] size = pattern.name.split(",");
        require(size.length == 2);
        int width = Integer.parseInt(size[0]), depth = Integer.parseInt(size[1]);
        require(width > 0 && depth > 0 && width <= 4097 && depth <= 4097);
        return new Selection(pattern, new Point(0, 0), new Point(width - 1, depth - 1));
    }

    void edit(Runnable action) throws IOException {
        byte[] before = encode(false);
        try {
            action.run();
            for (Layer layer : layers) layer.elevations.keySet().retainAll(layer.cells.keySet());
            require(layers.size() <= 64 && layers.stream().mapToInt(l -> l.cells.size()).sum() <= 150000);
        } catch (IOException | RuntimeException failure) {
            restore(before);
            throw failure;
        }
        undo.push(before);
        if (undo.size() > 40) undo.removeLast();
        redo.clear();
        save();
    }

    void history(boolean forward) throws IOException {
        var from = forward ? redo : undo;
        if (from.isEmpty()) return;
        (forward ? undo : redo).push(encode(false));
        restore(from.pop());
        save();
    }

    void save() throws IOException {
        dirty = true;
        Files.createDirectories(path.getParent());
        if (legacy) {
            Path backup = path.resolveSibling(path.getFileName() + ".alpha1");
            if (!Files.exists(backup)) Files.copy(path, backup);
            else if (Files.mismatch(backup, path) != -1) {
                Files.copy(path, path.resolveSibling(backup.getFileName() + "." + System.currentTimeMillis()));
            }
            legacy = false;
        }
        Path temp = Files.createTempFile(path.getParent(), "plot", ".tmp");
        try {
            Files.write(temp, encode(false));
            try {
                Files.move(temp, path, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
            } catch (AtomicMoveNotSupportedException unsupported) {
                Files.move(temp, path, StandardCopyOption.REPLACE_EXISTING);
            }
            dirty = sampled = false;
        } finally {
            Files.deleteIfExists(temp);
        }
    }
}
