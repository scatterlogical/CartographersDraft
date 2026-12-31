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

@Mod(value = "cartographersdraft", dist = Dist.CLIENT)
public final class Draft {
    private static final int[] COLORS = {
        0x42e2d4, 0x77da65, 0xffca54, 0xfa864a, 0xe95463, 0xd688ff, 0x639fff, 0xffffff, 0x292336
    };
    private final Map<Path, Plans> documents = new HashMap<>();
    private final List<Button> buttons = new ArrayList<>();
    private final Set<Point> preview = new HashSet<>();
    private final Minecraft game = Minecraft.getInstance();
    private Plans plans, world;
    private View view;
    private boolean editing, grid = true, pan, captured;
    private int color = COLORS[0], brush = 1;
    private Tool tool = Tool.Pen, gesture;
    private Point start, last, cursor, labelPoint;
    private Selection selection;
    private String typing, message = "";
    private long expires;
    private double panelScale;
    private int panelY;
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
        bus.addListener(this::character);
        bus.addListener(this::close);
        bus.addListener(this::tick);
        bus.addListener(this::project);
        bus.addListener(this::use);
        bus.addListener(this::hud);
        bus.addListener(this::logout);
    }

    interface Action { void run() throws IOException; }
    record Button(int x, int y, int width, String text, boolean active, int swatch, Action action) {
        boolean contains(double mx, double my) {
            return mx >= x && my >= y && mx < x + width && my < y + 13;
        }
    }

    private void show(String value) {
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
        for (Plans document : documents.values()) if (document.dirty) attempt(document::save);
        documents.values().removeIf(document -> !document.dirty);
        level = folder = null;
        world = plans = null;
        reset();
    }

    private void reset() {
        cancel();
        editing = pan = false;
        buttons.clear();
        plans = null;
    }

    private void close(ScreenEvent.Closing event) {
        if (event.getScreen() instanceof Fullscreen) {
            if (plans != null) attempt(plans::save);
            editing = false;
            typing = null;
            stopStroke();
            if (selection != null && selection.move) cancel();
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
        if (erase && layer.height != pos.getY()) {
            show("Aim at Y " + layer.height + " to erase on this layer");
            return;
        }
        var pattern = stamp();
        attempt(() -> world.edit(() -> {
            Layer target = layer;
            if (layer.height != pos.getY() && !layer.cells.isEmpty()) {
                target = new Layer("Quill Y " + pos.getY());
                world.add(target);
            }
            target.height = pos.getY();
            target.project = true;
            if (erase) target.cells.remove(point);
            else if (pattern != null) pattern.place(target, point);
            else target.cells.put(point, new Ink(color, ""));
        }));
    }

    private void project(RenderLevelStageEvent event) {
        if (world == null || level != game.level || game.level == null) return;
        var target = quill() && game.screen == null ? aim() : null;
        Ghosts.render(event, world, target, stamp(), color, game.player != null && game.player.isShiftKeyDown());
    }

    private void hud(RenderGuiEvent.Post event) {
        if (!quill() || game.screen != null) return;
        var pos = aim();
        String action = game.player.isShiftKeyDown() ? "Erase" : stamp() == null ? "Mark" : "Stamp";
        String info = action + " | " + world.current().name + (pos == null ? "" : " | " + pos.toShortString());
        if (System.currentTimeMillis() < expires) info = message;
        event.getGuiGraphics().drawCenteredString(game.font, info, game.getWindow().getGuiScaledWidth() / 2,
            game.getWindow().getGuiScaledHeight() - 65, 0xff87ffdf);
    }

    private boolean writable(Layer layer) {
        if (layer.visible && !layer.locked) return true;
        show("Show and unlock the layer first");
        return false;
    }

    private void stopStroke() {
        start = last = null;
        gesture = null;
        captured = false;
        preview.clear();
    }

    private void cancel() {
        stopStroke();
        selection = null;
        if (tool == Tool.Stamp) tool = Tool.Pen;
        labelPoint = null;
        typing = null;
    }

    private void history(boolean forward) throws IOException {
        cancel();
        plans.history(forward);
    }

    private void select(Tool chosen) {
        cancel();
        tool = chosen;
        pan = false;
    }

    private void stroke(Point point) {
        if (start == null || point.equals(last)) return;
        boolean free = gesture == Tool.Pen || gesture == Tool.Erase;
        if (!free) preview.clear();
        if (!free && Screen.hasShiftDown()) {
            int dx = point.x() - start.x(), dz = point.z() - start.z();
            int size = Math.max(Math.abs(dx), Math.abs(dz));
            if (gesture == Tool.Line || gesture == Tool.Ruler) {
                point = Math.abs(dx) > Math.abs(dz) ? new Point(point.x(), start.z()) : new Point(start.x(), point.z());
            } else {
                point = start.offset(dx < 0 ? -size : size, dz < 0 ? -size : size);
            }
        }
        try {
            Geometry.draw(preview, gesture, free && last != null ? last : start, point,
                gesture == Tool.Select || gesture == Tool.Ruler ? 1 : brush);
            last = point;
        } catch (IllegalArgumentException failure) {
            stopStroke();
            show(failure.getMessage());
        }
    }

    private void finish() throws IOException {
        Layer layer = plans.current();
        if (gesture == Tool.Select) {
            selection = new Selection(layer, start, last);
            if (selection.pattern.isEmpty()) {
                selection = null;
                show("No marks on this layer");
            } else show("Move or Copy, then click the new NW corner");
        } else if (gesture == Tool.Ruler) {
            show(measure());
        } else {
            var ink = new Ink(color, "");
            plans.edit(() -> {
                for (Point point : preview) {
                    if (gesture == Tool.Erase) layer.cells.remove(point);
                    else layer.cells.put(point, ink);
                }
            });
        }
    }

    private String measure() {
        int dx = Math.abs(last.x() - start.x()), dz = Math.abs(last.z() - start.z());
        return (dx + 1) + " x " + (dz + 1) + " | " + preview.size() + " cells | "
            + String.format(Locale.ROOT, "%.1f m", Math.hypot(dx, dz));
    }

    private void press(ScreenEvent.MouseButtonPressed.Pre event) {
        if (!(event.getScreen() instanceof Fullscreen) || plans == null || view == null) return;
        double mx = event.getMouseX(), my = event.getMouseY();
        if (typing != null || captured) {
            event.setCanceled(true);
            return;
        }
        for (Button button : buttons) {
            if (button.contains(mx / panelScale, my / panelScale - panelY)) {
                event.setCanceled(true);
                if (event.getButton() == 0) attempt(button.action);
                captured = true;
                return;
            }
        }
        if (!editing || pan || event.getButton() > 1) return;
        if (mx / panelScale >= 2 && mx / panelScale <= 121 && my / panelScale >= panelY - 3
            && my / panelScale < panelY + (selection == null ? 170 : 184)) {
            event.setCanceled(true);
            captured = true;
            return;
        }
        event.setCanceled(true);
        captured = true;
        if (view.size() < 1) {
            show("Zoom in to at least one pixel per block");
            return;
        }
        Point point = pick(mx, my);
        Layer layer = plans.current();
        if (event.getButton() == 1 && selection != null) {
            cancel();
            return;
        }
        Tool chosen = event.getButton() == 1 ? Tool.Erase : tool;
        if (chosen != Tool.Select && chosen != Tool.Ruler && !writable(layer)) return;
        if (chosen == Tool.Stamp && selection != null) {
            attempt(() -> {
                plans.edit(() -> selection.place(layer, point));
                if (selection.move) cancel();
            });
        } else if (chosen == Tool.Label) {
            labelPoint = point;
            typing = layer.cells.getOrDefault(point, new Ink(color, "")).label();
        } else {
            selection = null;
            gesture = chosen;
            start = point;
            stroke(point);
        }
    }

    private Point pick(double mx, double my) {
        return view.pick(mx * view.width() / game.getWindow().getGuiScaledWidth(),
            my * view.height() / game.getWindow().getGuiScaledHeight());
    }

    private void scroll(ScreenEvent.MouseScrolled.Pre event) {
        if (event.getScreen() instanceof Fullscreen && (start != null || typing != null)) event.setCanceled(true);
    }

    private void drag(ScreenEvent.MouseDragged.Pre event) {
        if (!(event.getScreen() instanceof Fullscreen) || !captured) return;
        event.setCanceled(true);
        stroke(pick(event.getMouseX(), event.getMouseY()));
    }

    private void release(ScreenEvent.MouseButtonReleased.Pre event) {
        if (!(event.getScreen() instanceof Fullscreen) || !captured) return;
        event.setCanceled(true);
        stroke(pick(event.getMouseX(), event.getMouseY()));
        if (start != null) attempt(this::finish);
        stopStroke();
    }

    private void character(ScreenEvent.CharacterTyped.Pre event) {
        if (!(event.getScreen() instanceof Fullscreen) || typing == null) return;
        event.setCanceled(true);
        char c = event.getCodePoint();
        if (c >= 32 && c < 127 && typing.length() < (labelPoint == null ? 24 : 48)) typing += c;
    }

    private void key(ScreenEvent.KeyPressed.Pre event) {
        if (!(event.getScreen() instanceof Fullscreen) || !editing || plans == null) return;
        int key = event.getKeyCode();
        if (typing != null) {
            event.setCanceled(true);
            if (key == GLFW_KEY_ESCAPE) cancel();
            else if (key == GLFW_KEY_BACKSPACE && !typing.isEmpty()) typing = typing.substring(0, typing.length() - 1);
            else if (key == GLFW_KEY_ENTER || key == GLFW_KEY_KP_ENTER) {
                attempt(() -> plans.edit(() -> {
                    if (labelPoint == null) {
                        if (!typing.isBlank()) plans.current().name = typing;
                    } else if (typing.isBlank()) plans.current().cells.remove(labelPoint);
                    else plans.current().cells.put(labelPoint, new Ink(color, typing));
                }));
                cancel();
            }
            return;
        }
        if (key == GLFW_KEY_ESCAPE) {
            if (selection == null && start == null) editing = false;
            cancel();
        } else if (Screen.hasControlDown() && (key == GLFW_KEY_Z || key == GLFW_KEY_Y)) {
            attempt(() -> history(key == GLFW_KEY_Y || Screen.hasShiftDown()));
        } else if (key == GLFW_KEY_R && selection != null) selection.transform(true);
        else if (key == GLFW_KEY_M && selection != null) selection.transform(false);
        else return;
        event.setCanceled(true);
    }

    private void button(int column, int row, int columns, String name, boolean active, Action action) {
        buttons.add(new Button(5 + column * 38, row * 14, columns * 38 - 1, name, active, -1, action));
    }

    private void toolbar() {
        buttons.clear();
        button(editing ? 0 : 1, 0, 1, editing ? "Done" : "Draft", editing, () -> {
            editing = !editing;
            pan = false;
            if (editing || stamp() == null) cancel();
        });
        if (!editing) return;
        Layer layer = plans.current();
        button(1, 0, 1, "Pan", pan, () -> pan = !pan);
        button(2, 0, 1, "Grid", grid, () -> grid = !grid);
        for (Tool choice : Tool.values()) {
            if (choice == Tool.Stamp) continue;
            int i = choice.ordinal();
            button(i % 3, 1 + i / 3, 1, choice.name(), tool == choice && !pan, () -> select(choice));
        }
        button(1, 4, 1, "Undo", false, () -> history(false));
        button(2, 4, 1, "Redo", false, () -> history(true));
        for (int i = 0; i < COLORS.length; i++) {
            int rgb = COLORS[i];
            buttons.add(new Button(5 + i * 12, 70, 11, "", rgb == color, rgb, () -> color = rgb));
        }
        button(0, 6, 1, "W " + brush + "+", false, () -> brush = Math.min(15, brush + 1));
        button(1, 6, 1, "W -", false, () -> brush = Math.max(1, brush - 1));
        button(2, 6, 1, layer.opacity + "%", false,
            () -> plans.edit(() -> layer.opacity = layer.opacity % 100 + 10));
        button(0, 7, 3, (plans.active + 1) + "/" + plans.layers.size() + " " + layer.name, true, () -> {
            cancel();
            typing = layer.name;
        });
        button(0, 8, 1, "Prev", false, () -> cycle(-1));
        button(1, 8, 1, "Next", false, () -> cycle(1));
        button(2, 8, 1, "New", false, () -> {
            cancel();
            plans.edit(() -> {
                Layer added = new Layer("Layer " + (plans.layers.size() + 1));
                added.height = game.player.getBlockY();
                plans.add(added);
            });
            typing = plans.current().name;
        });
        button(0, 9, 1, layer.visible ? "Shown" : "Hidden", layer.visible,
            () -> plans.edit(() -> layer.visible = !layer.visible));
        button(1, 9, 1, "Lock", layer.locked, () -> plans.edit(() -> layer.locked = !layer.locked));
        button(2, 9, 1, "Ghost", layer.project, () -> plans.edit(() -> layer.project = !layer.project));
        button(0, 10, 1, "Y-", false, () -> plans.edit(() -> layer.height = Math.max(-1000000, layer.height - 1)));
        button(1, 10, 1, "Y" + layer.height, false, () -> plans.edit(() -> layer.height = game.player.getBlockY()));
        button(2, 10, 1, "Y+", false, () -> plans.edit(() -> layer.height = Math.min(1000000, layer.height + 1)));
        if (selection != null) {
            button(0, 11, 1, "Move", selection.move, () -> {
                selection.move = true;
                tool = Tool.Stamp;
            });
            button(1, 11, 1, "Copy", tool == Tool.Stamp && !selection.move, () -> {
                selection.move = false;
                tool = Tool.Stamp;
            });
            button(2, 11, 1, "Cancel", false, this::cancel);
            button(0, 12, 1, "Turn", false, () -> selection.transform(true));
            button(1, 12, 1, "Mirror", false, () -> selection.transform(false));
            button(2, 12, 1, "Delete", false, () -> {
                if (writable(layer)) {
                    plans.edit(() -> selection.original.forEach(layer.cells::remove));
                    cancel();
                }
            });
        } else {
            button(0, 11, 1, "Export", false, () -> {
                game.keyboardHandler.setClipboard(plans.exportLayer());
                show("Layer copied to clipboard");
            });
            button(1, 11, 1, "Import", false, () -> plans.importLayer(game.keyboardHandler.getClipboard().trim()));
            button(2, 11, 1, "Drop", false, () -> {
                if (!Screen.hasShiftDown()) show("Shift-click to delete layer");
                else if (plans.layers.size() > 1 && !layer.locked) plans.edit(() -> {
                    plans.layers.remove(layer);
                    plans.active = Math.max(0, plans.active - 1);
                });
            });
        }
    }

    private void cycle(int step) {
        cancel();
        plans.active = Math.floorMod(plans.active + step, plans.layers.size());
    }

    private void render(ScreenEvent.Render.Post event) {
        if (!(event.getScreen() instanceof Fullscreen map) || world == null || level != game.level) return;
        var dimension = Fullscreen.state().getDimension();
        if (dimension == null) return;
        try {
            Plans next = load(dimension.location().toString());
            if (next != plans) {
                cancel();
                plans = next;
            }
        } catch (IOException failure) {
            plans = null;
            event.getGuiGraphics().drawString(game.font, "Cannot read draft: " + failure.getMessage(), 4, 40, -1);
            return;
        }
        var window = game.getWindow();
        var graphics = event.getGuiGraphics();
        view = new View(map.getCenterBlockX(true), map.getCenterBlockZ(true), map.getZoom() / 512.0,
            window.getScreenWidth(), window.getScreenHeight());
        cursor = view.pick(game.mouseHandler.xpos(), game.mouseHandler.ypos());
        graphics.pose().pushPose();
        graphics.pose().translate(0, 0, 350);
        graphics.pose().pushPose();
        graphics.pose().scale((float) graphics.guiWidth() / view.width(),
            (float) graphics.guiHeight() / view.height(), 1);
        drawMap(graphics);
        graphics.pose().popPose();
        panelScale = Math.min(1, (graphics.guiHeight() - 28) / 190.0);
        panelY = editing ? (int) (graphics.guiHeight() / panelScale - 182) / 2
            : (int) (graphics.guiHeight() / panelScale / 2) - 7;
        toolbar();
        graphics.pose().pushPose();
        graphics.pose().scale((float) panelScale, (float) panelScale, 1);
        graphics.pose().translate(0, panelY, 1);
        if (editing) graphics.fill(2, -3, 121, selection == null ? 170 : 184, 0xf0121c25);
        for (Button b : buttons) {
            boolean hover = b.contains(event.getMouseX() / panelScale, event.getMouseY() / panelScale - panelY);
            int fill = b.swatch != -1 ? b.swatch : b.active ? 0x186b67 : hover ? 0x455a6c : 0x243745;
            graphics.fill(b.x, b.y, b.x + b.width, b.y + 13, 0xff000000 | fill);
            if (hover || b.active) graphics.renderOutline(b.x, b.y, b.width, 13, hover ? -1 : 0xff94fbe0);
            graphics.drawCenteredString(game.font, game.font.plainSubstrByWidth(b.text, b.width - 2),
                b.x + b.width / 2, b.y + 3, -1);
        }
        graphics.pose().popPose();
        if (editing) {
            String info = "X " + cursor.x() + "  Z " + cursor.z() + " | " + plans.current().cells.size() + " cells";
            if (start != null && last != null) info = measure();
            else if (System.currentTimeMillis() < expires) info = message;
            else if (selection != null) info = selection.width + " x " + selection.depth + " | R rotate / M mirror";
            if (typing != null) info = (labelPoint == null ? "Layer: " : "Label: ") + typing + "_  [Enter]";
            if (plans.dirty) info = "UNSAVED | " + info;
            int x = graphics.guiWidth() / 2, y = graphics.guiHeight() - 31;
            if (graphics.guiHeight() < 245) {
                x += 55;
                info = game.font.plainSubstrByWidth(info, graphics.guiWidth() - 124);
            }
            int half = game.font.width(info) / 2 + 5;
            graphics.fill(x - half, y - 2, x + half, y + 11, 0xed121c25);
            graphics.drawCenteredString(game.font, info, x, y, 0xffa9ffec);
        }
        graphics.pose().popPose();
    }

    private void drawMap(GuiGraphics graphics) {
        if (editing && grid && view.size() >= 6) {
            Point corner = view.pick(0, 0);
            for (int x = corner.x(); view.x(x) < view.width(); x++) {
                graphics.fill(view.x(x), 0, view.x(x) + 1, view.height(), x % 16 == 0 ? 0x82ffffff : 0x30ffffff);
            }
            for (int z = corner.z(); view.y(z) < view.height(); z++) {
                graphics.fill(0, view.y(z), view.width(), view.y(z) + 1, z % 16 == 0 ? 0x82ffffff : 0x30ffffff);
            }
        }
        for (Layer layer : plans.layers) {
            if (!layer.visible) continue;
            int alpha = layer.opacity * 255 / 100 << 24;
            layer.cells.forEach((point, ink) -> {
                if (selection != null && selection.move && layer == plans.current()
                    && selection.original.contains(point)) return;
                cell(graphics, point, alpha | (ink.color() & 0xffffff));
            });
            layer.cells.forEach((point, ink) -> {
                if (!ink.label().isEmpty() && view.size() >= 1) {
                    graphics.drawString(game.font, ink.label(), view.x(point.x()), view.y(point.z()), -1);
                }
            });
        }
        if (!editing || pan) return;
        if (selection != null) {
            Point anchor = tool == Tool.Stamp ? cursor : selection.origin;
            selection.pattern.forEach((p, ink) -> cell(graphics, anchor.offset(p.x(), p.z()),
                0xe0000000 | (ink.color() & 0xffffff)));
            graphics.renderOutline(view.x(anchor.x()), view.y(anchor.z()),
                (int) Math.round(selection.width * view.size()), (int) Math.round(selection.depth * view.size()), -1);
        }
        int tint = gesture == Tool.Erase ? 0xffff3854 : 0xcd000000 | color;
        for (Point point : preview) cell(graphics, point, tint);
        if (view.size() >= 1) graphics.renderOutline(view.x(cursor.x()), view.y(cursor.z()),
            (int) view.size(), (int) view.size(), -1);
    }

    private void cell(GuiGraphics graphics, Point point, int argb) {
        int x = view.x(point.x()), y = view.y(point.z());
        int size = Math.max(1, (int) view.size());
        if (x >= view.width() || y >= view.height() || x + size < 0 || y + size < 0) return;
        graphics.fill(x, y, x + size, y + size, argb);
    }
}
