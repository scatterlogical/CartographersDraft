package plotter;

import java.io.*;
import java.nio.file.*;
import java.util.*;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.phys.*;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.fml.common.Mod;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.client.event.*;
import journeymap.client.io.FileHandler;
import journeymap.client.ui.fullscreen.Fullscreen;
import static org.lwjgl.glfw.GLFW.*;
import static plotter.Geometry.*;
import static plotter.Plans.*;
import static plotter.Panel.*;
import java.util.function.IntConsumer;

@Mod(value = "cartographersdraft", dist = Dist.CLIENT)
public final class Draft {
    static final int[] COLORS = {
        0x42e2d4, 0x77da65, 0xffca54, 0xfa864a, 0xe95463, 0xd688ff, 0x639fff, 0xffffff, 0x292336
    };
    private final Map<Path, Plans> documents = new HashMap<>();
    final Panel ui = new Panel();
    final DraftWindow window = new DraftWindow(this);
    final Preferences prefs = new Preferences(Path.of("config", "cartographersdraft.properties"));
    private final Set<Point> footprint = new HashSet<>();
    private final Set<Point> preview = new HashSet<>();
    final Minecraft game = Minecraft.getInstance();
    Plans plans, world;
    private View view;
    boolean editing, pan, captured, hidden, space;
    int layerScroll, rowStart, rows = 4, right, rowDrag = -1, stampScroll;
    private long lastClick;
    Layer clicked, isolated;
    Selection clipboard;
    Route curve;
    private int handle = -1, grabX, grabZ;
    Point anchor, corner;
    boolean moving, picker, library;
    String prompt;
    int custom;
    int sliderStart, sliderLength, minimum, maximum, sliderValue;
    IntConsumer slide;
    boolean opacityDrag;
    private int button;
    private long nextSave;
    Tool tool = prefs.tool, gesture;
    Point start, last, cursor, labelPoint;
    Selection selection;
    String typing, message = "";
    long expires;

    private Path folder;
    private Object level;
    private long retry;
    private boolean quillDown;

    public Draft() {
        var bus = NeoForge.EVENT_BUS;
        bus.addListener(this::render);
        bus.addListener(this::press);
        bus.addListener(this::drag);
        bus.addListener(this::scroll);
        bus.addListener(this::release);
        bus.addListener(this::key);
        bus.addListener(this::keyUp);
        bus.addListener(this::worldKey);
        bus.addListener(this::character);
        bus.addListener(this::close);
        bus.addListener(this::tick);
        bus.addListener(this::project);
        bus.addListener(this::use);
        bus.addListener(this::hud);
        bus.addListener(this::logout);
    }

    interface Action { void run() throws IOException; }
    private void worldKey(InputEvent.Key event) {
        if (event.getKey() == GLFW_KEY_F8 && event.getAction() == GLFW_RELEASE) hidden = false;
        if (game.screen != null || world == null || event.getAction() != GLFW_PRESS) return;
        if (event.getKey() == GLFW_KEY_F8) hidden = true;
        if (quill() && stamp() != null) {
            if (event.getKey() == GLFW_KEY_LEFT_BRACKET) selection.transform(true);
            if (event.getKey() == GLFW_KEY_RIGHT_BRACKET) selection.transform(false);
        }
    }

    void show(String value) {
        message = value;
        expires = System.currentTimeMillis() + 3500;
    }

    private void attempt(Action action) {
        try {
            action.run();
        } catch (IOException | IllegalArgumentException failure) {
            show("Draft: " + failure.getMessage());
            System.getLogger("Draft").log(System.Logger.Level.WARNING, "Plan operation failed", failure);
        }
    }

    private Plans load(String dimension) throws IOException {
        Path path = folder.resolve(Base64.getUrlEncoder().withoutPadding()
            .encodeToString(dimension.getBytes(java.nio.charset.StandardCharsets.UTF_8)) + ".draft");
        Plans result = documents.get(path);
        if (result == null) {
            result = new Plans(path, game.player.getBlockY());
            documents.put(path, result);
        }
        return result;
    }

    private void tick(ClientTickEvent.Post event) {
        if (level != game.level) {
            level = game.level;
            world = null;
            folder = null;
            retry = 0;
            reset();
        }
        if (world != null && world.sampled && System.currentTimeMillis() > nextSave) {
            nextSave = System.currentTimeMillis() + 5000;
            attempt(world::save);
        }
        if (!game.options.keyUse.isDown()) quillDown = false;
        if (level == null || game.player == null || world != null || System.currentTimeMillis() < retry) return;
        retry = System.currentTimeMillis() + 2000;
        attempt(() -> {
            File dir = FileHandler.getJMWorldDir(game);
            if (dir != null) {
                folder = dir.toPath().resolve("drafts");
                world = load(game.level.dimension().location().toString());
            }
        });
    }

    private void logout(ClientPlayerNetworkEvent.LoggingOut event) {
        for (Plans document : documents.values()) if (document.dirty || document.sampled) attempt(document::save);
        documents.values().removeIf(document -> !document.dirty);
        level = folder = null;
        world = plans = null;
        reset();
    }

    private void reset() {
        cancel();
        editing = pan = false;
        hidden = space = false;
        isolated = null;
        ui.hits.clear();
        plans = null;
    }

    private void close(ScreenEvent.Closing event) {
        if (event.getScreen() instanceof Fullscreen) {
            if (plans != null && (editing || plans.dirty || plans.sampled)) attempt(plans::save);
            attempt(prefs::save);
            space = false;
            editing = false;
            isolated = null;
            curve = null;
            picker = library = false;
            typing = null;
            stopStroke();
            if (stamp() == null) cancel();
        }
    }

    private boolean quill() {
        if (world == null || level != game.level || game.player == null || game.player.isSpectator()) return false;
        var stack = game.player.getMainHandItem();
        return stack.is(Items.FEATHER) && stack.getOrDefault(DataComponents.CUSTOM_DATA, CustomData.EMPTY)
            .contains("cartographersdraft_quill");
    }

    private BlockPos aim() {
        if (!(game.hitResult instanceof BlockHitResult hit) || hit.getType() != HitResult.Type.BLOCK) return null;
        var pos = hit.getBlockPos();
        if (!game.level.getBlockState(pos).canBeReplaced()) pos = pos.relative(hit.getDirection());
        return game.level.isOutsideBuildHeight(pos) ? null : pos;
    }

    private Selection stamp() {
        return tool == Tool.Stamp && world == plans && selection != null && !selection.move ? selection : null;
    }

    private void use(InputEvent.InteractionKeyMappingTriggered event) {
        if (!event.isUseItem() || !quill()) return;
        event.setCanceled(true);
        event.setSwingHand(false);
        if (quillDown) return;
        quillDown = true;
        BlockPos pos = aim();
        if (pos == null) return;
        var layer = world.current();
        if (!writable(layer)) return;
        Point point = new Point(pos.getX(), pos.getZ());
        boolean erase = game.player.isShiftKeyDown();
        if (erase && !layer.cells.containsKey(new Point(pos.getX(), pos.getZ()))) {
            show("No mark on " + layer.name);
            return;
        }
        if (erase && !layer.terrain && layer.height != pos.getY()) {
            show("Aim at Y " + layer.height + " to erase on this layer");
            return;
        }
        var pattern = stamp();
        attempt(() -> world.edit(() -> {
            Layer target = layer;
            if (!layer.terrain && layer.height != pos.getY() && !layer.cells.isEmpty()) {
                target = new Layer("Quill Y " + pos.getY());
                world.add(target);
            }
            target.height = pos.getY();
            target.project = true;
            if (erase) target.cells.remove(point);
            else if (pattern != null) pattern.place(target, point);
            else target.cells.put(point, new Ink(prefs.color, ""));
        }));
    }

    private void project(RenderLevelStageEvent event) {
        if (world == null || level != game.level || game.level == null) return;
        var target = quill() && game.screen == null ? aim() : null;
        Ghosts.render(event, world, target, stamp(), prefs,
            game.player != null && game.player.isShiftKeyDown(), hidden);
    }

    private void hud(RenderGuiEvent.Post event) {
        if (!quill() || game.screen != null) return;
        var pos = aim();
        String action = game.player.isShiftKeyDown() ? "Erase" : stamp() == null ? "Mark" : "Stamp";
        String info = action + " | " + world.current().name + (pos == null ? "" : " | " + pos.toShortString());
        if (stamp() != null) info += " | [ Turn   ] Mirror";
        if (System.currentTimeMillis() < expires) info = message;
        event.getGuiGraphics().drawCenteredString(game.font, info, game.getWindow().getGuiScaledWidth() / 2,
            game.getWindow().getGuiScaledHeight() - 65, 0xff87ffdf);
    }

    private boolean writable(Layer layer) {
        if (shown(layer) && !layer.locked) return true;
        show("Show and unlock the layer first");
        return false;
    }

    private void stopStroke() {
        start = last = corner = null;
        window.dragging = false;
        slide = null;
        moving = opacityDrag = false;
        handle = rowDrag = -1;
        gesture = null;
        captured = false;
        preview.clear();
    }

    void cancel() {
        stopStroke();
        curve = null;
        picker = library = false;
        selection = null;
        if (tool == Tool.Stamp) tool = prefs.tool;
        labelPoint = null;
        typing = null;
    }

    void history(boolean forward) throws IOException {
        cancel();
        isolated = null;
        plans.history(forward);
        reveal();
    }

    void select(Tool chosen) {
        cancel();
        tool = prefs.tool = chosen;
        pan = false;
    }

    private void paint(Set<Point> points, boolean erase) throws IOException {
        Layer layer = plans.current();
        if (!writable(layer) || points.isEmpty()) return;
        Ink ink = new Ink(prefs.color, "");
        plans.edit(() -> {
            for (Point point : points) {
                if (erase) layer.cells.remove(point);
                else layer.cells.put(point, ink);
            }
        });
    }

    void fitCurve() {
        preview.clear();
        try {
            curve.trace(preview, prefs.brush, prefs.roadEdges ? Route.offsets(prefs.offsets) : new int[0], true);
        } catch (IllegalArgumentException failure) {
            preview.clear();
            show(failure.getMessage());
        }
    }

    void applyCurve() throws IOException {
        if (curve == null || preview.isEmpty() || !writable(plans.current())) return;
        paint(preview, false);
        cancel();
    }

    private void stroke(Point point) {
        if (moving) {
            anchor = point.offset(-grabX, -grabZ);
            return;
        }
        if (handle >= 0 && curve != null) {
            if (!curve.nodes[handle].equals(point)) {
                curve.nodes[handle] = point;
                fitCurve();
            }
            return;
        }
        if (start == null) return;
        boolean free = gesture == Tool.Pen || gesture == Tool.Erase;
        if (free && point.equals(last)) return;
        boolean linear = gesture == Tool.Line || gesture == Tool.Ruler || gesture == Tool.Road || gesture == Tool.Curve;
        if (!free && Screen.hasShiftDown()) {
            int dx = point.x() - start.x(), dz = point.z() - start.z();
            int extent = Math.max(Math.abs(dx), Math.abs(dz));
            point = linear ? Route.snap(start, point) :
                start.offset(dx < 0 ? -extent : extent, dz < 0 ? -extent : extent);
        }
        corner = free && last != null ? last : start;
        if (!free && Screen.hasAltDown()) corner = start.offset(start.x() - point.x(), start.z() - point.z());
        if (!free) preview.clear();
        try {
            if (gesture == Tool.Road || gesture == Tool.Curve) {
                int[] edges = gesture == Tool.Road || prefs.roadEdges ? Route.offsets(prefs.offsets) : new int[0];
                new Route(corner, point).trace(preview, prefs.brush, edges, gesture == Tool.Curve);
            } else {
                Geometry.draw(preview, gesture, corner, point,
                    gesture == Tool.Select || gesture == Tool.Ruler ? 1 : prefs.brush);
            }
            last = point;
        } catch (IllegalArgumentException failure) {
            stopStroke();
            show(failure.getMessage());
        }
    }

    private String measure() {
        int dx = Math.abs(last.x() - corner.x()), dz = Math.abs(last.z() - corner.z());
        return (dx + 1) + " x " + (dz + 1) + " | " + preview.size() + " cells | "
            + String.format(Locale.ROOT, "%.1f m", Math.hypot(dx, dz));
    }

    private void finish() throws IOException {
        if (moving) {
            place(anchor, true);
        } else if (start != null) {
            if (gesture == Tool.Select) {
                selection = new Selection(plans.current(), corner, last);
                if (selection.pattern.isEmpty()) {
                    selection = null;
                    show("No marks on this layer");
                } else anchor = selection.origin;
            } else if (gesture == Tool.Ruler) show(measure());
            else if (gesture == Tool.Curve) curve = new Route(corner, last);
            else paint(preview, gesture == Tool.Erase);
        }
    }

    private void place(Point at, boolean keep) throws IOException {
        if (selection == null || !writable(plans.current())) return;
        plans.edit(() -> selection.place(plans.current(), at));
        if (keep) {
            selection.original.clear();
            selection.pattern.keySet().forEach(p -> selection.original.add(at.offset(p.x(), p.z())));
            selection.origin = anchor = at;
            selection.move = false;
        }
    }

    void transform(boolean rotate) throws IOException {
        if (selection == null) return;
        if (tool != Tool.Stamp && !writable(plans.current())) return;
        selection.transform(rotate);
        if (tool != Tool.Stamp) {
            selection.move = true;
            place(anchor, true);
        }
    }

    void copy() {
        if (selection == null) return;
        clipboard = selection.duplicate();
        show("Copied. Select a layer and press Ctrl+V");
    }

    void paste() {
        if (clipboard == null) {
            show("Copy a selection first");
            return;
        }
        cancel();
        pan = false;
        tool = Tool.Stamp;
        selection = clipboard.duplicate();
        anchor = cursor;
    }

    void deleteMarks() throws IOException {
        if (selection == null || tool == Tool.Stamp || !writable(plans.current())) return;
        plans.edit(() -> selection.original.forEach(plans.current().cells::remove));
        cancel();
    }

    private Point pick(double x, double y) {
        return view.pick(x * view.width() / game.getWindow().getGuiScaledWidth(),
            y * view.height() / game.getWindow().getGuiScaledHeight());
    }

    boolean shown(Layer layer) {
        return isolated == null ? layer.visible : isolated == layer;
    }

    private void press(ScreenEvent.MouseButtonPressed.Pre event) {
        if (!(event.getScreen() instanceof Fullscreen) || plans == null || view == null || ui.scale == 0) return;
        double x = event.getMouseX(), y = event.getMouseY();
        if (typing != null || captured) {
            event.setCanceled(true);
            return;
        }
        Panel.Hit hit = ui.at(x / ui.scale, y / ui.scale);
        button = event.getButton();
        if (hit != null && !space) {
            event.setCanceled(true);
            if (button == 0) {
                attempt(hit.action());
                if (window.dragging) window.grab(x, y);
                if (slide != null) adjust(x);
            } else if (button == 1 && editing) cancel();
            captured = true;
            return;
        }
        if (!editing || space || pan || button > 2) return;
        if (y < 25 || y > game.getWindow().getGuiScaledHeight() - 25 || x < 25
            || x > game.getWindow().getGuiScaledWidth() - 25) return;
        event.setCanceled(true);
        captured = true;
        Point point = pick(x, y);
        if (picker || library || (button == 1 && (selection != null || curve != null))) {
            cancel();
            return;
        }
        if (button == 2) {
            for (Layer layer : plans.layers.reversed()) {
                Ink ink = layer.cells.get(point);
                if (shown(layer) && ink != null) {
                    prefs.choose(ink.color());
                    return;
                }
            }
            show("No ink under cursor");
            return;
        }
        if (view.size() < 1) {
            show("Zoom in to at least one pixel per block");
            return;
        }
        if (curve != null) {
            double closest = 10;
            for (int i = 0; i < 4; i++) {
                Point node = curve.nodes[i];
                double distance = Math.hypot(x / ui.scale - screenX(node), y / ui.scale - screenY(node));
                if (distance < closest) {
                    handle = i;
                    closest = distance;
                }
            }
            if (handle < 0) show("Drag curve handles, Enter to apply, Esc to cancel");
            return;
        }
        Tool chosen = button == 1 ? Tool.Erase : tool;
        Layer layer = plans.current();
        if (chosen != Tool.Select && chosen != Tool.Ruler && !writable(layer)) return;
        if (chosen == Tool.Stamp && selection != null) {
            attempt(() -> place(point, false));
        } else if (chosen == Tool.Label) {
            labelPoint = point;
            prompt("Label", layer.cells.getOrDefault(point, new Ink(prefs.color, "")).label());
        } else {
            if (selection != null) {
                grabX = point.x() - anchor.x();
                grabZ = point.z() - anchor.z();
                if (grabX >= 0 && grabZ >= 0 && grabX < selection.width && grabZ < selection.depth) {
                    if (!writable(layer)) return;
                    moving = true;
                    selection.move = !Screen.hasControlDown();
                    return;
                }
            }
            selection = null;
            gesture = chosen;
            start = point;
            stroke(point);
        }
    }

    private void scroll(ScreenEvent.MouseScrolled.Pre event) {
        if (!(event.getScreen() instanceof Fullscreen) || !editing || plans == null) return;
        int delta = (int) Math.signum(event.getScrollDeltaY());
        double x = event.getMouseX() / ui.scale;
        if (captured || typing != null) {
            event.setCanceled(true);
            return;
        }
        if (Screen.hasControlDown()) changeBrush(delta);
        else if (library) stampScroll = Math.clamp(stampScroll - delta, 0, Math.max(0, prefs.stamps.size() - 7));
        else if (prefs.layers && x >= right && x < right + 140) {
            layerScroll = Math.clamp(layerScroll - delta, 0, Math.max(0, plans.layers.size() - rows));
        } else return;
        event.setCanceled(true);
    }

    private void adjust(double x) {
        double fraction = Math.clamp((x / ui.scale - sliderStart) / sliderLength, 0, 1);
        sliderValue = minimum + (int) Math.round(fraction * (maximum - minimum));
        slide.accept(sliderValue);
    }

    private void drag(ScreenEvent.MouseDragged.Pre event) {
        if (!(event.getScreen() instanceof Fullscreen) || !captured) return;
        event.setCanceled(true);
        if (window.dragging) window.move(event.getMouseX(), event.getMouseY());
        else if (slide != null) adjust(event.getMouseX());
        else stroke(pick(event.getMouseX(), event.getMouseY()));
    }

    private void release(ScreenEvent.MouseButtonReleased.Pre event) {
        if (!(event.getScreen() instanceof Fullscreen) || !captured || event.getButton() != button) return;
        event.setCanceled(true);
        if (window.dragging) window.move(event.getMouseX(), event.getMouseY());
        else if (slide != null) {
            adjust(event.getMouseX());
            if (opacityDrag) attempt(() -> plans.edit(() -> plans.current().opacity = sliderValue));
        } else if (rowDrag >= 0) {
            int row = (int) Math.floor((event.getMouseY() / ui.scale - rowStart) / 18);
            int target = plans.layers.size() - 1 - layerScroll - row;
            if (row >= 0 && row < rows) attempt(() -> plans.reorder(rowDrag, target));
        } else {
            stroke(pick(event.getMouseX(), event.getMouseY()));
            attempt(this::finish);
        }
        stopStroke();
        if (curve != null) fitCurve();
    }

    void prompt(String title, String value) {
        prompt = title;
        typing = value;
    }

    private void character(ScreenEvent.CharacterTyped.Pre event) {
        if (!(event.getScreen() instanceof Fullscreen) || typing == null) return;
        event.setCanceled(true);
        char c = event.getCodePoint();
        if (c >= 32 && c < 127 && typing.length() < (prompt.equals("Layer") ? 40 : 48)) typing += c;
    }

    private void confirm() throws IOException {
        String value = typing.trim();
        switch (prompt) {
            case "Layer" -> {
                if (!value.isBlank()) plans.edit(() -> plans.current().name = value);
            }
            case "Label" -> plans.edit(() -> {
                if (value.isBlank()) plans.current().cells.remove(labelPoint);
                else plans.current().cells.put(labelPoint, new Ink(prefs.color, value));
            });
            case "Offsets" -> {
                Route.offsets(value);
                prefs.offsets = value;
                prefs.roadEdges = !value.isEmpty();
                if (curve != null) fitCurve();
            }
            case "Stamp" -> {
                if (value.isEmpty() || prefs.stamps.containsKey(value)) {
                    show("Choose a unique stamp name");
                    return;
                }
                prefs.stamps.put(value, Plans.stamp(selection));
                prefs.save();
                show("Saved " + value);
            }
        }
        typing = null;
        labelPoint = null;
    }

    private void keyUp(ScreenEvent.KeyReleased.Pre event) {
        if (event.getScreen() instanceof Fullscreen && event.getKeyCode() == GLFW_KEY_SPACE && space) {
            space = false;
            event.setCanceled(true);
        }
    }

    private void key(ScreenEvent.KeyPressed.Pre event) {
        if (!(event.getScreen() instanceof Fullscreen) || !editing || plans == null) return;
        int key = event.getKeyCode();
        boolean ctrl = Screen.hasControlDown();
        if (typing != null) {
            event.setCanceled(true);
            if (key == GLFW_KEY_ESCAPE) typing = null;
            else if (key == GLFW_KEY_BACKSPACE && !typing.isEmpty()) typing = typing.substring(0, typing.length() - 1);
            else if (ctrl && key == GLFW_KEY_A) typing = "";
            else if (key == GLFW_KEY_ENTER || key == GLFW_KEY_KP_ENTER) attempt(this::confirm);
            return;
        }
        if (key == GLFW_KEY_ESCAPE) {
            if (!library && !picker && selection == null && start == null && curve == null) done();
            else cancel();
        } else if (captured) return;
        else if (key == GLFW_KEY_SPACE) space = true;
        else if (ctrl && (key == GLFW_KEY_Z || key == GLFW_KEY_Y)) {
            attempt(() -> history(key == GLFW_KEY_Y || Screen.hasShiftDown()));
        } else if (ctrl && key == GLFW_KEY_C) copy();
        else if (ctrl && key == GLFW_KEY_V) paste();
        else if (key == GLFW_KEY_ENTER && curve != null) attempt(this::applyCurve);
        else if (key == GLFW_KEY_DELETE && selection != null) attempt(this::deleteMarks);
        else if ((key == GLFW_KEY_R || key == GLFW_KEY_M) && selection != null) {
            attempt(() -> transform(key == GLFW_KEY_R));
        } else if (selection != null && tool != Tool.Stamp && key >= GLFW_KEY_RIGHT && key <= GLFW_KEY_UP) {
            if (writable(plans.current())) {
                int dx = key == GLFW_KEY_LEFT ? -1 : key == GLFW_KEY_RIGHT ? 1 : 0;
                int dz = key == GLFW_KEY_UP ? -1 : key == GLFW_KEY_DOWN ? 1 : 0;
                selection.move = true;
                attempt(() -> place(anchor.offset(dx, dz), true));
            }
        } else return;
        event.setCanceled(true);
    }

    void done() {
        if (stamp() == null) cancel();
        editing = pan = space = false;
        isolated = null;
        attempt(prefs::save);
    }

    void reveal() {
        int index = plans.layers.size() - 1 - plans.active;
        layerScroll = Math.clamp(layerScroll, Math.max(0, index - rows + 1), index);
    }

    void changeBrush(int delta) {
        prefs.brush = Math.clamp(prefs.brush + delta, 1, 15);
        if (curve != null) fitCurve();
    }

    void pickLayer(Layer layer) {
        long now = System.currentTimeMillis();
        cancel();
        plans.active = plans.layers.indexOf(layer);
        if (isolated != null) isolated = layer;
        if (layer == clicked && now - lastClick < 350) {
            prompt("Layer", layer.name);
            clicked = null;
        } else {
            rowDrag = plans.active;
            clicked = layer;
        }
        lastClick = now;
    }

    void addLayer(boolean duplicate) throws IOException {
        cancel();
        isolated = null;
        Layer layer = duplicate ? plans.current().copy() : new Layer("Layer " + (plans.layers.size() + 1));
        if (duplicate) layer.name = layer.name.substring(0, Math.min(34, layer.name.length())) + " copy";
        else {
            layer.height = game.player.getBlockY();
            layer.accent = prefs.color;
        }
        layer.locked = false;
        plans.edit(() -> plans.add(layer));
        reveal();
        if (!duplicate) prompt("Layer", "");
    }

    void visibility(Layer layer) throws IOException {
        if (Screen.hasAltDown()) isolated = isolated == layer ? null : layer;
        else {
            isolated = null;
            plans.edit(() -> layer.visible = !layer.visible);
        }
    }

    int screenX(Point p) {
        return (int) Math.round((view.x(p.x()) + view.size() / 2) * ui.width / view.width());
    }

    int screenY(Point p) {
        return (int) Math.round((view.y(p.z()) + view.size() / 2) * ui.height / view.height());
    }

    private void render(ScreenEvent.Render.Post event) {
        if (!(event.getScreen() instanceof Fullscreen map) || world == null || level != game.level) return;
        var dimension = Fullscreen.state().getDimension();
        if (dimension == null) return;
        try {
            Plans next = load(dimension.location().toString());
            if (next != plans) {
                cancel();
                isolated = null;
                plans = next;
                reveal();
            }
        } catch (IOException failure) {
            plans = null;
            event.getGuiGraphics().drawString(game.font, "Cannot read draft: " + failure.getMessage(), 4, 40, -1);
            return;
        }
        var display = game.getWindow();
        var graphics = event.getGuiGraphics();
        view = new View(map.getCenterBlockX(true), map.getCenterBlockZ(true), map.getZoom() / 512.0,
            display.getScreenWidth(), display.getScreenHeight());
        cursor = view.pick(game.mouseHandler.xpos(), game.mouseHandler.ypos());
        graphics.pose().pushPose();
        graphics.pose().translate(0, 0, 350);
        ui.begin(graphics);
        boolean hover = ui.at(ui.mx, ui.my) != null;
        ui.hits.clear();
        graphics.pose().pushPose();
        graphics.pose().scale(graphics.guiWidth() / (view.width() * ui.scale),
            graphics.guiHeight() / (view.height() * ui.scale), 1);
        drawMap(graphics, hover);
        graphics.pose().popPose();
        if (editing && !pan && !space && !hover && typing == null) overlays();
        graphics.pose().translate(0, 0, 10);
        window.draw();
        ui.end(editing && !captured && typing == null);
        graphics.pose().popPose();
    }

    private void overlays() {
        if (curve != null) {
            for (int i : new int[]{0, 2}) {
                Point a = curve.nodes[i], b = curve.nodes[i + 1];
                int x = screenX(a), y = screenY(a), dx = screenX(b) - x, dy = screenY(b) - y;
                for (int j = 0; j < 60; j++) {
                    int px = x + dx * j / 60, py = y + dy * j / 60;
                    ui.graphics.fill(px, py, px + 1, py + 1, TEXT);
                }
            }
            for (int i = 0; i < 4; i++) {
                Point node = curve.nodes[i];
                ui.frame(screenX(node) - 3, screenY(node) - 3, 7, 7, DARK, i == 0 || i == 3 ? TEXT : GOLD);
            }
        }
        if (start != null && last != null) ui.bubble(ui.mx + 9, ui.my + 10, measure());
        else if (!footprint.isEmpty() && prefs.brush > 1) {
            int offset = (int) Math.ceil(prefs.brush * view.size() * ui.width / view.width() / 2) + 5;
            ui.bubble(ui.mx + offset, ui.my + 6, prefs.brush + " x " + prefs.brush);
        }
    }

    private void drawMap(GuiGraphics graphics, boolean hover) {
        footprint.clear();
        boolean drawing = editing && !space && !pan && typing == null;
        if (editing && prefs.grid > 0 && view.size() * prefs.grid >= 4) {
            Point corner = view.pick(0, 0);
            for (int x = corner.x(); view.x(x) < view.width(); x++) {
                if (x % prefs.grid == 0) graphics.fill(view.x(x), 0, view.x(x) + 1, view.height(),
                    x % 16 == 0 ? 0x99ffe6af : 0x32ffffff);
            }
            for (int z = corner.z(); view.y(z) < view.height(); z++) {
                if (z % prefs.grid == 0) graphics.fill(0, view.y(z), view.width(), view.y(z) + 1,
                    z % 16 == 0 ? 0x99ffe6af : 0x32ffffff);
            }
        }
        Tool brushTool = gesture == null ? tool : gesture;
        if (drawing && !hover && view.size() >= 1 && (brushTool == Tool.Pen || brushTool == Tool.Erase)) {
            Geometry.draw(footprint, brushTool, cursor, cursor, prefs.brush);
        }
        boolean erasing = brushTool == Tool.Erase;
        for (Layer layer : plans.layers) {
            if (!shown(layer)) continue;
            boolean active = layer == plans.current();
            int opacity = active && opacityDrag ? sliderValue : layer.opacity;
            int alpha = opacity * 255 / 100 << 24;
            boolean paint = active && drawing && gesture != Tool.Select && gesture != Tool.Ruler;
            layer.cells.forEach((point, ink) -> {
                if (active && moving && selection.move && selection.original.contains(point)) return;
                if (paint && (preview.contains(point) || footprint.contains(point))) return;
                cell(graphics, point, alpha | (ink.color() & 0xffffff));
            });
            if (paint) {
                int tint = erasing ? 0x90ff5646 : alpha | prefs.color;
                for (Point point : preview) cell(graphics, point, tint);
                for (Point point : footprint) if (!preview.contains(point)) cell(graphics, point, tint);
            }
            for (var entry : layer.cells.entrySet()) {
                String label = entry.getValue().label();
                if (label.isEmpty() || view.size() < 1) continue;
                Point p = entry.getKey();
                graphics.pose().pushPose();
                graphics.pose().translate(view.x(p.x()), view.y(p.z()), 1);
                float factor = (float) game.getWindow().getGuiScale();
                graphics.pose().scale(factor, factor, 1);
                graphics.drawString(game.font, label, 0, 0, TEXT);
                graphics.pose().popPose();
            }
        }
        if (!drawing) return;
        if (gesture == Tool.Select || gesture == Tool.Ruler) {
            for (Point point : preview) cell(graphics, point, 0xbcfff4d6);
        }
        if (selection != null && (tool != Tool.Stamp || !hover)) {
            Point origin = tool == Tool.Stamp ? cursor : anchor;
            if (moving || tool == Tool.Stamp) selection.pattern.forEach((p, ink) ->
                cell(graphics, origin.offset(p.x(), p.z()), 0xcd000000 | (ink.color() & 0xffffff)));
            graphics.renderOutline(view.x(origin.x()), view.y(origin.z()),
                (int) Math.round(selection.width * view.size()), (int) Math.round(selection.depth * view.size()), GOLD);
        }
        if (!hover && view.size() >= 1) {
            int width = footprint.isEmpty() ? 1 : prefs.brush;
            int size = (int) view.size() * width;
            graphics.renderOutline(view.x(cursor.x() - width / 2), view.y(cursor.z() - width / 2),
                size, size, erasing ? 0xffff8275 : TEXT);
        }
    }

    private void cell(GuiGraphics graphics, Point point, int argb) {
        int x = view.x(point.x()), y = view.y(point.z());
        int size = Math.max(1, (int) view.size());
        if (x >= view.width() || y >= view.height() || x + size < 0 || y + size < 0) return;
        graphics.fill(x, y, x + size, y + size, argb);
    }
}
