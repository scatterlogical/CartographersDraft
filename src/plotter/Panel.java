package plotter;

import java.util.*;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;

final class Panel {
    static final int TEXT = 0xfff8ebd6, MUTED = 0xffbab2af, GOLD = 0xffffc964, DARK = 0xff100f17;
    record Hit(int x, int y, int width, int height, String hint, Draft.Action action) {
        boolean contains(double px, double py) {
            return px >= x && px < x + width && py >= y && py < y + height;
        }
    }

    int width, height, mx, my;
    float scale;
    GuiGraphics graphics;
    Font font;
    private String hover = "";
    private long since;
    final List<Hit> hits = new ArrayList<>();

    void begin(GuiGraphics target) {
        var game = Minecraft.getInstance();
        font = game.font;
        graphics = target;
        // Minecraft already gives us GUI-scaled coordinates. Only shrink for an undersized viewport.
        scale = Math.min(1f, Math.min(target.guiHeight() / 236f, target.guiWidth() / 240f));
        width = (int) (target.guiWidth() / scale);
        height = (int) (target.guiHeight() / scale);
        mx = (int) (game.mouseHandler.xpos() * width / game.getWindow().getScreenWidth());
        my = (int) (game.mouseHandler.ypos() * height / game.getWindow().getScreenHeight());
        graphics.pose().pushPose();
        graphics.pose().scale(scale, scale, 1);
    }

    Hit at(double x, double y) {
        for (int i = hits.size() - 1; i >= 0; i--) if (hits.get(i).contains(x, y)) return hits.get(i);
        return null;
    }

    boolean hit(int x, int y, int w, int h, String hint, Draft.Action action) {
        Hit area = new Hit(x, y, w, h, hint, action);
        hits.add(area);
        return area.contains(mx, my);
    }

    static final int EDGE = 0xffa67741, DIVIDER = 0xff49372a, TRACK = 0xff201e29;

    void cut(int x, int y, int w, int h, int color) {
        graphics.fill(x + 2, y, x + w - 2, y + h, color);
        graphics.fill(x + 1, y + 1, x + w - 1, y + h - 1, color);
        graphics.fill(x, y + 2, x + w, y + h - 2, color);
    }

    void frame(int x, int y, int w, int h, int border, int fill) {
        cut(x, y, w, h, border);
        cut(x + 1, y + 1, w - 2, h - 2, fill);
    }

    void background(int x, int y, int w, int h) {
        hit(x, y, w, h, "", () -> {});
        cut(x + 1, y + 2, w, h, 0x78000000);
        frame(x, y, w, h, EDGE, DARK);
    }

    void face(int x, int y, int w, int h, boolean over, boolean active) {
        int edge = over ? TEXT : active ? 0xffecb859 : 0xff6f583f;
        frame(x, y, w, h, edge, active ? 0xff4a331d : over ? 0xff38303a : 0xff211e29);
        if (active) graphics.fill(x + 3, y + h - 2, x + w - 3, y + h - 1, EDGE);
    }

    void icon(int x, int y, String image, boolean active, String hint, Draft.Action action) {
        boolean over = hit(x, y, 17, 17, hint, action);
        face(x, y, 17, 17, over, active);
        int tint = image.equals("Bin") ? 0xffff8275 : active ? GOLD : over ? TEXT : 0xffddcfbd;
        Icons.draw(graphics, image, x + 2, y + 2, tint);
    }

    void badge(int x, int y, int w, String text, String hint, Draft.Action action) {
        boolean over = hit(x, y, w, 17, hint, action);
        face(x, y, w, 17, over, false);
        graphics.drawCenteredString(font, font.plainSubstrByWidth(text, w - 3), x + w / 2, y + 5, GOLD);
    }

    String fit(String text, int pixels) {
        if (font.width(text) <= pixels) return text;
        return font.plainSubstrByWidth(text, pixels - font.width("...")) + "...";
    }

    void label(int x, int y, String text, int color) {
        graphics.drawString(font, text, x, y, color, false);
    }

    void bubble(int x, int y, String text) {
        int w = Math.min(width - 8, font.width(text) + 10);
        x = Math.clamp(x, 3, width - w - 3);
        y = Math.clamp(y, 3, height - 20);
        frame(x, y, w, 16, EDGE, DARK);
        label(x + 5, y + 4, font.plainSubstrByWidth(text, w - 8), TEXT);
    }

    void end(boolean tips) {
        Hit target = at(mx, my);
        String hint = target == null ? "" : target.hint;
        long now = System.currentTimeMillis();
        if (!hint.equals(hover)) {
            hover = hint;
            since = now;
        }
        if (tips && !hint.isBlank() && now - since >= 420) {
            graphics.pose().translate(0, 0, 15);
            bubble(mx + 10, my > height - 48 ? my - 22 : my + 16, hint);
        }
        graphics.pose().popPose();
        graphics = null;
    }
}
