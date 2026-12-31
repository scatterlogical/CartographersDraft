package plotter;

import java.io.IOException;
import java.util.function.IntConsumer;
import net.minecraft.client.gui.screens.Screen;
import static plotter.Geometry.*;
import static plotter.Panel.*;
import static plotter.Plans.*;

// All editor chrome lives here. Map coordinates and document mutations stay in Draft and Plans.
final class DraftWindow {
    private static final int DRAWER = 145;
    private boolean compact;
    private int height, toolWidth;
    private static final Tool[] TOOLS = {
        Tool.Pen, Tool.Erase, Tool.Line, Tool.Box, Tool.Fill, Tool.Oval,
        Tool.Disc, Tool.Curve, Tool.Road, Tool.Ruler, Tool.Label, Tool.Select
    };
    private final Draft d;
    private final Panel ui;
    private Preferences prefs;
    private int x, y, dx, dy;
    boolean dragging;

    DraftWindow(Draft draft) {
        d = draft;
        ui = draft.ui;
    }

    private int width() {
        return toolWidth + (prefs.layers || d.library || d.picker ? DRAWER : 0);
    }

    void grab(double mx, double my) {
        dx = (int) (mx / ui.scale) - x;
        dy = (int) (my / ui.scale) - y;
    }

    void move(double mx, double my) {
        prefs.left = Math.clamp((int) (mx / ui.scale) - dx, 2, ui.width - width() - 3);
        prefs.top = Math.clamp((int) (my / ui.scale) - dy, 2, ui.height - height - 3);
    }

    void draw() {
        prefs = d.prefs;
        compact = ui.height < 286;
        height = compact ? 184 : 228;
        toolWidth = compact ? 84 : 72;
        if (!d.editing) {
            ui.badge(28, ui.height / 2 - 9, 39, "Draft", "Open Cartographer's Draft", () -> {
                d.cancel();
                d.pan = false;
                d.editing = true;
                d.reveal();
            });
            return;
        }
        x = Math.clamp(prefs.left, 2, ui.width - width() - 3);
        y = Math.clamp(prefs.top < 0 ? (ui.height - height) / 2 : prefs.top, 2, ui.height - height - 3);
        d.right = x + toolWidth;
        ui.background(x, y, width(), height);
        ui.cut(x + 2, y + 2, width() - 4, 19, 0xff302431);
        ui.hit(x, y, width(), 21, "Drag to move the window", () -> dragging = true);
        for (int i = 0; i < 3; i++) {
            ui.graphics.fill(x + 5, y + 7 + 4 * i, x + 9, y + 8 + 4 * i, EDGE);
        }
        ui.label(x + 15, y + 8, "Draft", GOLD);
        ui.icon(x + toolWidth - 21, y + 3, "Cancel", false, "Finish editing and return to JourneyMap", d::done);
        tools();
        if (width() > toolWidth) {
            ui.graphics.fill(d.right, y + 3, d.right + 1, y + height - 3, DIVIDER);
            if (d.picker) colours();
            else if (d.library) stamps();
            else layers();
        }
        status();
    }

    private String hint(Tool tool) {
        return switch (tool) {
            case Pen -> "Pencil  |  Ctrl + wheel sizes brush, middle-click samples ink";
            case Erase -> "Eraser  |  Right-drag with any drawing tool";
            case Line -> "Line  |  Shift snaps to 45 degrees";
            case Box -> "Rectangle  |  Shift for square, Alt from centre";
            case Fill -> "Filled rectangle  |  Shift for square, Alt from centre";
            case Oval -> "Ellipse  |  Shift for circle, Alt from centre";
            case Disc -> "Filled ellipse  |  Shift for disc, Alt from centre";
            case Ruler -> "Ruler  |  Drag to measure, Shift snaps to 45 degrees";
            case Label -> "Label  |  Click a block, type, then Enter";
            case Select -> "Select  |  Drag to move, Ctrl-drag to duplicate, arrows nudge";
            case Curve -> "Bezier curve  |  Drag endpoints, adjust handles, Enter applies";
            case Road -> "Road  |  Brush width plus signed parallel offsets";
            case Stamp -> "Stamp";
        };
    }

    private void tools() {
        int left = x + (compact ? 6 : 7), row = y + (compact ? 22 : 25);
        int columns = compact ? 4 : 3, pitch = compact ? 18 : 20;
        for (int i = 0; i < TOOLS.length; i++) {
            Tool tool = TOOLS[i];
            ui.icon(left + pitch * (i % columns), row + 18 * (i / columns), tool.name(),
                d.tool == tool && !d.pan, hint(tool), () -> d.select(tool));
        }
        row += compact ? 54 : 72;
        ui.icon(left, row, "Stamp", d.library, "Saved stamps", () -> {
            d.library = !d.library;
            d.picker = false;
        });
        ui.icon(left + pitch, row, "Pan", d.pan || d.space, "Pan  |  Hold Space temporarily", () -> d.pan = !d.pan);
        ui.icon(left + 2 * pitch, row, "Grid", prefs.grid != 0, "Grid spacing: " + prefs.grid + "  |  Click to cycle",
            () -> prefs.grid = prefs.grid == 16 ? 0 : Math.max(1, prefs.grid * 2));
        int undoX = compact ? left + 54 : left;
        if (!compact) row += 18;
        ui.icon(undoX, row, "Undo", false, "Undo  |  Ctrl+Z", () -> d.history(false));
        if (compact) row += 18;
        ui.icon(compact ? left + 54 : left + 20, row, "Redo", false, "Redo  |  Ctrl+Y", () -> d.history(true));
        if (!compact) ui.icon(left + 40, row, "Palette", d.picker, "Custom colour and recent swatches", () -> {
            d.picker = !d.picker;
            d.library = false;
            d.custom = prefs.color;
        });
        if (!compact) row += 22;
        ui.icon(left, row, "Minus", false, "Smaller brush  |  Ctrl + wheel", () -> d.changeBrush(-1));
        ui.graphics.drawCenteredString(ui.font, "" + prefs.brush, left + (compact ? 26 : 28), row + 5, GOLD);
        ui.icon(left + pitch * 2, row, "Plus", false, "Larger brush  |  Ctrl + wheel", () -> d.changeBrush(1));
        row += compact ? 18 : 20;
        if (compact) left += 7;
        for (int i = 0; i < 10; i++) {
            int colour = i < Draft.COLORS.length ? Draft.COLORS[i] : prefs.color;
            swatch(left + i % 5 * 12, row + i / 5 * 12, colour, i == 9);
        }
        context(left, y + height - 45);
        Layer layer = d.plans.current();
        String foldHint = layer.name + "  |  Layers and projection";
        boolean over = ui.hit(x + 4, y + height - 26, toolWidth - 8, 22, foldHint, () -> {
            prefs.layers = d.picker || d.library || !prefs.layers;
            d.picker = d.library = false;
            d.reveal();
        });
        ui.face(x + 4, y + height - 26, toolWidth - 8, 22, over, prefs.layers && !d.picker && !d.library);
        ui.label(x + 9, y + height - 23, "Layers", GOLD);
        ui.graphics.fill(x + 9, y + height - 13, x + 14, y + height - 8, layer.accent | 0xff000000);
        ui.label(x + 16, y + height - 14, ui.fit(layer.name, toolWidth - 26), TEXT);
        Icons.draw(ui.graphics, prefs.layers ? "Left" : "Right", x + toolWidth - 19, y + height - 26, GOLD);
    }

    private void context(int left, int row) {
        if (d.selection != null) {
            ui.icon(left, row, "Copy", false, "Copy to clipboard  |  Ctrl+C", d::copy);
            ui.icon(left + 20, row, "Save", false, "Save selection as a stamp", () -> d.prompt("Stamp", ""));
            if (d.tool == Tool.Stamp) ui.icon(left + 40, row, "Cancel", false, "Stop stamping", d::cancel);
            else ui.icon(left + 40, row, "Bin", false, "Delete selection  |  Delete", d::deleteMarks);
        } else if (d.tool == Tool.Curve || d.tool == Tool.Road) {
            ui.icon(left, row, "Offset", true, "Signed offsets, e.g. -4,4. Clear for none.",
                () -> d.prompt("Offsets", prefs.offsets));
            if (d.tool == Tool.Curve) {
                ui.icon(left + 20, row, "Road", prefs.roadEdges, "Toggle curve offsets", () -> {
                    prefs.roadEdges = !prefs.roadEdges;
                    if (d.curve != null) d.fitCurve();
                });
                ui.icon(left + 40, row, "Check", d.curve != null, "Apply curve  |  Enter", d::applyCurve);
            } else ui.badge(left + 20, row, 37, prefs.offsets, "Edit road offsets",
                () -> d.prompt("Offsets", prefs.offsets));
        } else {
            ui.badge(left, row, 39, hex(prefs.color), "Custom colour", () -> {
                d.custom = prefs.color;
                d.library = false;
                d.picker = true;
            });
            ui.icon(left + 40, row, "Paste", false, "Paste on current layer  |  Ctrl+V", d::paste);
        }
    }

    private String hex(int rgb) {
        return String.format(java.util.Locale.ROOT, "%06X", rgb & 0xffffff);
    }

    private void swatch(int left, int row, int colour, boolean custom) {
        boolean over = ui.hit(left, row, 11, 11, custom ? "Current ink  |  Edit RGB" : "#" + hex(colour), () -> {
            if (custom) {
                d.custom = prefs.color;
                d.library = false;
                d.picker = true;
            } else prefs.choose(colour);
        });
        ui.frame(left, row, 11, 11, over || colour == prefs.color ? TEXT : DARK, 0xff000000 | colour);
        if (custom) ui.graphics.fill(left + 4, row + 4, left + 7, row + 7, DARK);
    }

    private void header(String title) {
        ui.label(d.right + 8, y + 8, title, GOLD);
        ui.icon(d.right + 124, y + 3, "Left", false, "Fold away", () -> {
            d.library = d.picker = prefs.layers = false;
        });
    }

    private void slider(int row, String title, int value, int min, int max, int tint, IntConsumer setter) {
        int left = d.right + 9, length = 126;
        boolean inline = compact && max != 255;
        String caption = inline ? title.split(" ")[0] : title;
        ui.label(left, row, caption, TEXT);
        String number = value + (max == 100 ? "%" : "");
        ui.label(left + length - ui.font.width(number), row, number, GOLD);
        int start = inline ? left + 32 : left;
        int span = inline ? 64 : length;
        int track = inline ? row - 1 : row + 9;
        ui.hit(start - 2, track, span + 5, 11, title, () -> {
            d.sliderStart = start;
            d.sliderLength = span;
            d.minimum = min;
            d.maximum = max;
            d.opacityDrag = setter == null;
            d.slide = setter == null ? ignored -> {} : setter;
        });
        int thumb = start + (value - min) * span / (max - min);
        ui.graphics.fill(start, track + 3, start + span, track + 7, TRACK);
        ui.graphics.fill(start, track + 3, thumb, track + 7, tint);
        ui.frame(thumb - 2, track, 6, 10, EDGE, TEXT);
    }

    private void colours() {
        header("Ink colour");
        int left = d.right + 9;
        ui.frame(left, y + 24, 126, 14, TEXT, 0xff000000 | d.custom);
        ui.label(left, y + 41, "#" + hex(d.custom), GOLD);
        for (int i = 0; i < 3; i++) {
            int shift = 16 - 8 * i;
            slider(y + 53 + i * 23, new String[]{"Red", "Green", "Blue"}[i], d.custom >> shift & 255,
                0, 255, 0xff000000 | 255 << shift, value -> d.custom = d.custom & ~(255 << shift) | value << shift);
        }
        ui.label(left, y + 123, "Recent", MUTED);
        for (int i = 0; i < prefs.recent.size(); i++) {
            int colour = prefs.recent.get(i);
            int px = left + 18 * i;
            ui.frame(px, y + 134, 16, 16, EDGE, 0xff000000 | colour);
            ui.hit(px, y + 134, 16, 16, "#" + hex(colour), () -> d.custom = colour);
        }
        ui.badge(left, y + 156, 126, "Use colour", "Apply to new strokes", () -> {
            prefs.choose(d.custom);
            d.picker = false;
        });
    }

    private void stamps() {
        header("Stamps");
        int left = d.right + 7;
        d.stampScroll = Math.clamp(d.stampScroll, 0, Math.max(0, prefs.stamps.size() - 7));
        if (prefs.stamps.isEmpty()) {
            ui.label(left, y + 39, "Select a footprint,", MUTED);
            ui.label(left, y + 51, "then click Save.", MUTED);
        }
        int i = 0;
        for (String name : prefs.stamps.keySet()) {
            int index = i++ - d.stampScroll;
            if (index < 0 || index >= 7) continue;
            int row = y + 24 + 19 * index;
            ui.badge(left, row, 109, name, "Stamp " + name, () -> {
                d.clipboard = Plans.readStamp(prefs.stamps.get(name));
                d.paste();
            });
            ui.icon(left + 112, row, "Bin", false, "Shift-click to remove saved stamp", () -> {
                if (!Screen.hasShiftDown()) d.show("Shift-click to remove saved stamp");
                else {
                    prefs.stamps.remove(name);
                    prefs.save();
                }
            });
        }
        ui.label(left, y + height - 26, "Wheel to scroll", MUTED);
        ui.label(left, y + 206, "R turn / M mirror", GOLD);
    }

    private void layers() {
        Plans plans = d.plans;
        Layer active = plans.current();
        int left = d.right + 5;
        header("Layers  " + plans.layers.size());
        d.rowStart = y + (compact ? 22 : 25);
        int size = plans.layers.size();
        d.layerScroll = Math.clamp(d.layerScroll, 0, Math.max(0, size - d.rows));
        for (int i = 0; i < d.rows; i++) {
            int index = size - d.layerScroll - 1 - i;
            if (index < 0) break;
            Layer layer = plans.layers.get(index);
            int row = d.rowStart + i * 18;
            boolean over = ui.hit(left, row, 77, 17, layer.name + "  |  Drag to reorder, double-click to rename",
                () -> d.pickLayer(layer));
            ui.face(left, row, 77, 17, over, active == layer);
            for (int j = 0; j < 3; j++) {
                ui.graphics.fill(left + 3, row + 5 + 3 * j, left + 6, row + 6 + 3 * j, MUTED);
            }
            ui.graphics.fill(left + 9, row + 5, left + 16, row + 12, 0xff000000 | layer.accent);
            ui.hit(left + 7, row, 11, 17, "Set layer marker to current ink",
                () -> plans.edit(() -> layer.accent = prefs.color));
            ui.label(left + 19, row + 5, ui.fit(layer.name, 57), active == layer ? GOLD : TEXT);
            ui.icon(left + 78, row, d.shown(layer) ? "Eye" : "Blind", d.isolated == layer,
                "Visibility  |  Alt-click to isolate or restore", () -> d.visibility(layer));
            ui.icon(left + 96, row, layer.locked ? "Lock" : "Open", layer.locked,
                layer.locked ? "Unlock" : "Lock", () -> plans.edit(() -> layer.locked = !layer.locked));
            ui.icon(left + 114, row, "Ghost", layer.project, "Project " + layer.name + " in the world",
                () -> plans.edit(() -> layer.project = !layer.project));
            if (d.rowDrag >= 0 && ui.my >= row && ui.my < row + 18) {
                ui.graphics.fill(left, row, left + 131, row + 1, GOLD);
            }
        }
        if (size > d.rows) {
            int thumb = 72 * d.rows / size;
            int start = d.rowStart + d.layerScroll * (72 - thumb) / (size - d.rows);
            ui.graphics.fill(left + 133, d.rowStart, left + 135, d.rowStart + 72, TRACK);
            ui.graphics.fill(left + 133, start, left + 135, start + thumb, GOLD);
        }
        int row = y + (compact ? 95 : 100);
        ui.icon(left, row, "Plus", false, "Add layer", () -> d.addLayer(false));
        ui.icon(left + 19, row, "Copy", false, "Duplicate layer", () -> d.addLayer(true));
        ui.icon(left + 38, row, "Merge", false, "Merge down using lower layer settings", () -> {
            d.cancel();
            d.isolated = null;
            plans.merge();
            d.reveal();
        });
        ui.icon(left + 57, row, "Export", false, "Copy layer code to clipboard", () -> {
            d.game.keyboardHandler.setClipboard(plans.exportLayer());
            d.show("Layer code copied");
        });
        ui.icon(left + 76, row, "Import", false, "Import layer code from clipboard", () -> {
            d.cancel();
            d.isolated = null;
            plans.importLayer(d.game.keyboardHandler.getClipboard().trim());
            d.reveal();
        });
        ui.icon(left + 95, row, "Solo", prefs.solo, "Project only the active layer", () -> prefs.solo = !prefs.solo);
        String tip = active.locked ? "Unlock before deleting" : size == 1 ? "Keep at least one layer"
            : "Delete " + active.name + "  |  Ctrl+Z to restore";
        ui.icon(left + 114, row, "Bin", false, tip, () -> {
            d.cancel();
            d.isolated = null;
            plans.delete();
            d.reveal();
            d.show("Deleted " + active.name + "  |  Ctrl+Z to restore");
        });
        int opacity = d.opacityDrag ? d.sliderValue : active.opacity;
        slider(y + (compact ? 116 : 121), "Map opacity", opacity, 10, 100, GOLD, null);
        row = y + (compact ? 128 : 144);
        ui.icon(left, row, "Mountain", active.terrain, "Follow terrain  |  Toggle off to reset samples",
            () -> plans.edit(() -> {
                active.terrain = !active.terrain;
                active.elevations.clear();
            }));
        if (active.terrain) ui.label(left + 22, row + 5, "Terrain", GOLD);
        else {
            ui.icon(left + 19, row, "Minus", false, "Lower projection",
                () -> plans.edit(() -> active.height = Math.max(-1000000, active.height - 1)));
            ui.badge(left + 38, row, 54, "Y " + active.height, "Set to feet height",
                () -> plans.edit(() -> active.height = d.game.player.getBlockY()));
            ui.icon(left + 94, row, "Plus", false, "Raise projection",
                () -> plans.edit(() -> active.height = Math.min(1000000, active.height + 1)));
        }
        ui.icon(left + 114, row, "Check", prefs.complete, "Highlight occupied blocks in green",
            () -> prefs.complete = !prefs.complete);
        slider(y + (compact ? 148 : 165), "Ghost opacity", prefs.alpha, 5, 100, GOLD, value -> prefs.alpha = value);
        slider(y + (compact ? 160 : 186), "Range (blocks)", prefs.range, 8, 192, EDGE, value -> prefs.range = value);
        String status = "X " + d.cursor.x() + "  Z " + d.cursor.z() + "  W " + prefs.brush;
        ui.label(left + 3, y + height - 12, ui.font.plainSubstrByWidth(status, 130), MUTED);
    }

    private void status() {
        String info = "";
        if (d.selection != null) {
            var selection = d.selection;
            info = selection.width + " x " + selection.depth + "  |  " + selection.pattern.size() + " blocks";
            if (d.tool != Tool.Stamp) {
                int sx = Math.clamp(d.screenX(d.anchor) - 3, 1, ui.width - 38);
                int sy = Math.clamp(d.screenY(d.anchor) - 24, 1, ui.height - 18);
                if (sx > x + width() || sx + 37 < x || sy + 17 < y || sy > y + height) {
                    ui.icon(sx, sy, "Turn", false, "Rotate clockwise  |  R", () -> d.transform(true));
                    ui.icon(sx + 19, sy, "Mirror", false, "Mirror  |  M", () -> d.transform(false));
                }
            }
        }
        if (d.curve != null) info = "Drag handles  |  Enter applies  |  Esc cancels";
        if (System.currentTimeMillis() < d.expires) info = d.message;
        if (d.plans.dirty) info = "Unsaved  |  " + info;
        int bottom = ui.height - 42;

        if (!info.isEmpty()) {
            int messageX = (ui.width - ui.font.width(info)) / 2 - 5;
            int available = Math.max(x, ui.width - x - width());
            if (available < ui.font.width(info) + 14 && compact && d.curve != null) {
                info = "Enter applies / Esc cancels";
            }
            if (x + width() < ui.width - ui.font.width(info) - 14) {
                messageX = Math.max(x + width() + 2, messageX);
            } else if (x > ui.font.width(info) + 14) {
                messageX = Math.min(messageX, x - ui.font.width(info) - 14);
            }
            ui.bubble(messageX, bottom, info);
        }
        if (d.typing != null) {
            String text = d.prompt + "   " + d.typing + "_  [Enter]";
            ui.bubble((ui.width - ui.font.width(text)) / 2 - 5, ui.height / 2, text);
        }
    }
}
