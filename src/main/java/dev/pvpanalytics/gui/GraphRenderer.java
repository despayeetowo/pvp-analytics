package dev.pvpanalytics.gui;

import net.minecraft.client.gui.GuiGraphics;

public final class GraphRenderer {
    private GraphRenderer() {}

    /** Filled rectangle with rounded corners. */
    static void round(GuiGraphics g, int x, int y, int w, int h, int r, int color) {
        for (int i = 0; i < r; i++) {
            double dy = r - i - 0.5;
            int inset = r - (int) Math.round(Math.sqrt(r * r - dy * dy));
            g.fill(x + inset, y + i, x + w - inset, y + i + 1, color);
            g.fill(x + inset, y + h - i - 1, x + w - inset, y + h - i, color);
        }
        g.fill(x, y + r, x + w, y + h - r, color);
    }

    static void bars(GuiGraphics g, int x, int y, int w, int h, float[] values, int slots, int color) {
        g.fill(x, y + h, x + w, y + h + 1, color & 0x55FFFFFF);
        float max = 1;
        for (float v : values) max = Math.max(max, v);
        int step = w / slots;
        for (int i = 0; i < values.length && i < slots; i++) {
            int bar = Math.round(values[i] / max * h);
            if (bar > 0) g.fill(x + i * step, y + h - bar, x + i * step + step - 1, y + h, color);
        }
    }
    static void pairedBars(GuiGraphics g, int x, int y, int w, int h,
                           float[] placed, float[] broken, int placeColor, int breakColor) {
        float max = 1;
        for (float v : placed) max = Math.max(max, v);
        for (float v : broken) max = Math.max(max, v);
        int slots = Math.min(placed.length, broken.length);
        for (int i = 0; i < slots; i++) {
            int left = x + i * w / slots;
            int right = x + (i + 1) * w / slots;
            int mid = (left + right) / 2;
            int a = Math.round(placed[i] / max * h);
            int b = Math.round(broken[i] / max * h);
            if (a > 0) g.fill(left, y + h - a, mid, y + h, placeColor);
            if (b > 0) g.fill(mid, y + h - b, right - 1, y + h, breakColor);
        }
        g.fill(x, y + h, x + w, y + h + 1, placeColor & 0x55FFFFFF);
    }
}
