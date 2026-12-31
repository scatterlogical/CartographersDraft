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
        boolean project;
        final Map<Point, Ink> cells = new HashMap<>();

        Layer(String name) { this.name = name; }

        Layer copy() {
            Layer result = new Layer(name);
            result.visible = visible;
            result.locked = locked;
            result.opacity = opacity;
            result.height = height;
            result.project = project;
            result.cells.putAll(cells);
            return result;
        }
    }

    final Path path;
    final List<Layer> layers = new ArrayList<>();
    int active;
    private final Deque<byte[]> undo = new ArrayDeque<>(), redo = new ArrayDeque<>();
    boolean dirty;

    Plans(Path path, int height) throws IOException {
        this.path = path;
        if (Files.exists(path)) {
            restore(Files.readAllBytes(path));
        } else {
            for (String name : List.of("Foundations", "Roads", "Roofs", "Machinery")) {
                Layer layer = new Layer(name);
                layer.height = height;
                layers.add(layer);
            }
        }
    }

    Layer current() { return layers.get(active); }

    private byte[] encode(boolean single) throws IOException {
        var bytes = new ByteArrayOutputStream();
        try (var out = new DataOutputStream(new GZIPOutputStream(bytes))) {
            out.writeInt(0x504c5401);
            out.writeInt(single ? 0 : active);
            out.writeInt(single ? 1 : layers.size());
            for (Layer layer : single ? List.of(current()) : layers) {
                out.writeUTF(layer.name);
                out.writeBoolean(layer.visible);
                out.writeBoolean(layer.locked);
                out.writeInt(layer.opacity);
                out.writeInt(layer.height);
                out.writeBoolean(layer.project);
                out.writeInt(layer.cells.size());
                for (var entry : layer.cells.entrySet()) {
                    out.writeInt(entry.getKey().x());
                    out.writeInt(entry.getKey().z());
                    out.writeInt(entry.getValue().color());
                    out.writeUTF(entry.getValue().label());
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
            require(in.readInt() == 0x504c5401);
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
        return "Plot1-" + Base64.getEncoder().encodeToString(encode(true));
    }

    void importLayer(String code) throws IOException {
        require(code.startsWith("Plot1-") && code.length() <= 4000000);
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

    void edit(Runnable action) throws IOException {
        byte[] before = encode(false);
        try {
            action.run();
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
        Path temp = Files.createTempFile(path.getParent(), "plot", ".tmp");
        try {
            Files.write(temp, encode(false));
            try {
                Files.move(temp, path, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
            } catch (AtomicMoveNotSupportedException unsupported) {
                Files.move(temp, path, StandardCopyOption.REPLACE_EXISTING);
            }
            dirty = false;
        } finally {
            Files.deleteIfExists(temp);
        }
    }
}
