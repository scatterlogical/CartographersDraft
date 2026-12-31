package plotter;

import net.minecraft.client.gui.GuiGraphics;

final class Icons {
    // Each pair gives one vertex in a 13 by 13 icon. Spaces separate paths.
    static String path(String name) {
        return switch (name) {
            case "Pen" -> "1b1971b54b1b 6385 194b";
            case "Erase" -> "1871b55b3a18 4769 6bbb";
            case "Line" -> "19393b1b19 9193b3b191 3993";
            case "Box" -> "12b2ba1a12";
            case "Fill" -> "12b2ba1a12 1532 1852 1a92 4ab3 7ab6 9ab8";
            case "Oval" -> "1624336193a4b6a8996b392816";
            case "Disc" -> "4282 3393 24a4 15b5 16b6 17b7 28a8 3999 4a8a";
            case "Ruler" -> "1881b44b18 4769 6587 8395";
            case "Label" -> "1311b1b3 616b 4b8b";
            case "Select" -> "141141 71b1b4 171b4b b7bb7b 557b8555";
            case "Curve" -> "1a182645738592b1 191b3b3919 9193b3b191 1922 91aa 1213333212";
            case "Road" -> "1b41 bb81 6163 6567 696b";
            case "Stamp" -> "475352415181827477 2729a9a727 1bbb";
            case "Grid" -> "11b1bb1b11 414b 818b 14b4 18b8";
            case "Pan" -> "16b6 616b 436183 496b89 341638 94b698";
            case "Undo" -> "521557 15a5b6b89a4a";
            case "Redo" -> "72b577 b52516183a8a";
            case "Eye" -> "16346594b698693816 5564766755";
            case "Blind" -> "18346594a5 386a98b6 1bb1";
            case "Lock" -> "353351719395 25a5ab2b25 6769";
            case "Open" -> "25a5ab2b25 3533618193 6769";
            case "Ghost" -> "1b14234181a2b4bb996b391b 4547 8587";
            case "Plus" -> "1666b6 616b";
            case "Minus" -> "16b6";
            case "Bin" -> "13b3 43517183 344b8b94 5559 7579";
            case "Copy" -> "28218183 45b5bb4b45";
            case "Paste" -> "43131bbbb383 4143838141 4686 4888";
            case "Merge" -> "1365b3 1668b6 196bb9";
            case "Turn" -> "2624438193a6a9895a39 222666";
            case "Mirror" -> "616b 421a4a42 82ba8a82";
            case "Save" -> "1181b4bb1b11 31358581 3b38888b";
            case "Palette" -> "15234191b3b69877698b4b193815 4445 7374 9697 3738";
            case "Layers" -> "1561b56915 176bb7";
            case "Mountain" -> "1a52787995ba1a 456575";
            case "Solo" -> "34266392a6996a382634 5557777555";
            case "Check" -> "163869b2";
            case "Cancel" -> "22aa 2aa2";
            case "Left" -> "82468a";
            case "Right" -> "42864a";
            case "Export" -> "171bbbb7 6168 336193";
            case "Import" -> "171bbbb7 6168 356895";
            case "Offset" -> "19a0 3bb3 2659 7396";
            case "Focus" -> "141141 71b1b4 171b4b b7bb7b 464888844446";
            default -> "";
        };
    }

    static void draw(GuiGraphics graphics, String icon, int x, int y, int color) {
        int previousX = -1, previousY = 0;
        String vertices = path(icon);
        for (int i = 0; i < vertices.length();) {
            if (vertices.charAt(i) == ' ') {
                previousX = -1;
                i++;
                continue;
            }
            int px = x + Character.digit(vertices.charAt(i++), 16);
            int py = y + Character.digit(vertices.charAt(i++), 16);
            if (previousX >= 0) line(graphics, previousX, previousY, px, py, color);
            previousX = px;
            previousY = py;
        }
    }

    static void line(GuiGraphics graphics, int x, int y, int endX, int endY, int color) {
        int steps = Math.max(1, Math.max(Math.abs(endX - x), Math.abs(endY - y)));
        for (int i = 0; i <= steps; i++) {
            int px = x + Math.round((endX - x) * i / (float) steps);
            int py = y + Math.round((endY - y) * i / (float) steps);
            graphics.fill(px, py, px + 1, py + 1, color);
        }
    }
}
