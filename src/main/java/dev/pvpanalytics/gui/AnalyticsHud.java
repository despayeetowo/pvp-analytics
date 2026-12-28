package dev.pvpanalytics.gui;

import dev.pvpanalytics.PvPAnalyticsClient;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.FontDescription;
import net.minecraft.resources.Identifier;
import java.util.Locale;

public final class AnalyticsHud {
    public static final int WIDTH = 206;
    private static final FontDescription NORMAL = new FontDescription.Resource(
            Identifier.fromNamespaceAndPath("pvpanalytics", "normal"));
    private AnalyticsHud() {}
    public static int width(HudConfig c) { return c.minimal ? 190 : WIDTH; }
    public static int height(HudConfig c) {
        int anchors = c.mode == HudConfig.Mode.CRYSTAL ? 0 : (c.minimal ? 38 : 52);
        int crystals = c.mode == HudConfig.Mode.ANCHOR ? 0 : (c.minimal ? 28 : 52);
        return anchors + crystals;
    }
    public static String score(double value) {
        return value < 0 ? "-" : String.format(Locale.ROOT, "%.0f%%", value);
    }
    private static void text(GuiGraphics g, HudConfig c, String text, int x, int y, int color) {
        color = 0xFFF0F0F2;
        var font = Minecraft.getInstance().font;
        if (c.normalFont) {
            var component = Component.literal(text).withStyle(style -> style.withFont(NORMAL));
            g.drawString(font, component, x, y, color, false);
        } else {
            g.drawString(font, text, x, y, color, false);
        }
    }

    private static void background(GuiGraphics g, int w, int h, int color, boolean smooth) {
        if (!smooth) { g.fill(0, 0, w, h, color); return; }
        int r = 7;
        g.fill(r, 0, w - r, h, color);
        g.fill(0, r, r, h - r, color);
        g.fill(w - r, r, w, h - r, color);
        for (int y = 0; y < r; y++) for (int x = 0; x < r; x++) {
            int inside = 0;
            for (int sy = 0; sy < 4; sy++) for (int sx = 0; sx < 4; sx++) {
                double dx = r - x - (sx + 0.5) / 4, dy = r - y - (sy + 0.5) / 4;
                if (dx * dx + dy * dy <= r * r) inside++;
            }
            if (inside == 0) continue;
            int pixel = (color & 0xFFFFFF) | (((color >>> 24) * inside / 16) << 24);
            g.fill(x, y, x + 1, y + 1, pixel);
            g.fill(w - x - 1, y, w - x, y + 1, pixel);
            g.fill(x, h - y - 1, x + 1, h - y, pixel);
            g.fill(w - x - 1, h - y - 1, w - x, h - y, pixel);
        }
    }

    private static void outline(GuiGraphics g, int w, int h, int color, boolean smooth) {
        if (!smooth) {
            g.fill(0, 0, w, 1, color); g.fill(0, h - 1, w, h, color);
            g.fill(0, 1, 1, h - 1, color); g.fill(w - 1, 1, w, h - 1, color);
            return;
        }
        int r = 7;
        g.fill(r, 0, w - r, 1, color); g.fill(r, h - 1, w - r, h, color);
        g.fill(0, r, 1, h - r, color); g.fill(w - 1, r, w, h - r, color);
        for (int y = 0; y < r; y++) for (int x = 0; x < r; x++) {
            int coverage = 0;
            for (int sy = 0; sy < 4; sy++) for (int sx = 0; sx < 4; sx++) {
                double dx = r - x - (sx + 0.5) / 4, dy = r - y - (sy + 0.5) / 4;
                double d = dx * dx + dy * dy;
                if (d <= r * r && d >= (r - 1) * (r - 1)) coverage++;
            }
            if (coverage == 0) continue;
            int pixel = (color & 0xFFFFFF) | ((255 * coverage / 16) << 24);
            g.fill(x, y, x + 1, y + 1, pixel);
            g.fill(w - x - 1, y, w - x, y + 1, pixel);
            g.fill(x, h - y - 1, x + 1, h - y, pixel);
            g.fill(w - x - 1, h - y - 1, w - x, h - y, pixel);
        }
    }

    private static int rgb(HudConfig c, HudConfig.ColorSlot slot) { return 0xFF000000 | c.color(slot); }
    public static void renderWithGlass(GuiGraphics g, HudConfig config) {
        if (config.hudGlass) {
            float x = Math.max(0, Math.min(config.x, g.guiWidth() - width(config) * config.scale));
            float y = Math.max(0, Math.min(config.y, g.guiHeight() - height(config) * config.scale));
            g.nextStratum();
            MenuGlass.renderHud(g, (int)Math.floor(x), (int)Math.floor(y),
                    (int)Math.ceil(x + width(config) * config.scale), (int)Math.ceil(y + height(config) * config.scale));
        }
        render(g, config);
    }

    public static void render(GuiGraphics g, HudConfig config) {
        var client = Minecraft.getInstance();
        if (client.font == null || PvPAnalyticsClient.stats == null) return;
        var d = PvPAnalyticsClient.stats.data();
        float scale = config.scale;
        float x = Math.max(0, Math.min(config.x, g.guiWidth() - width(config) * scale));
        float y = Math.max(0, Math.min(config.y, g.guiHeight() - height(config) * scale));
        g.pose().pushMatrix();
        g.pose().translate(x, y);
        g.pose().scale(scale, scale);
        background(g, width(config), height(config), (((config.hudGlass ? Math.min(config.opacity, 55) : config.opacity) * 255 / 100) << 24) | config.color(HudConfig.ColorSlot.BACKGROUND), config.smooth);
        if (config.outline) outline(g, width(config), height(config), rgb(config, HudConfig.ColorSlot.OUTLINE), config.smooth);

        int row = 0;
        if (config.mode != HudConfig.Mode.CRYSTAL) {
            long last = d.recentAnchors.isEmpty() ? -1 : d.recentAnchors.get(d.recentAnchors.size() - 1);
            long lastTicks = d.recentAnchorTicks.isEmpty() ? 0 : d.recentAnchorTicks.get(d.recentAnchorTicks.size() - 1);
            String current = last < 0 ? "-" : String.format(Locale.ROOT, "%.2f ms / %d t", last / 1e6, lastTicks);
            String best = d.anchors == 0 ? "-" : String.format(Locale.ROOT, "%.2f ms / %d t", d.fastestNanos / 1e6, d.fastestTicks);
            if (config.minimal) {
                text(g, config, "Anchors", 8, 3, rgb(config, HudConfig.ColorSlot.ANCHOR));
                text(g, config, "Last " + current, 8, 14, rgb(config, HudConfig.ColorSlot.TEXT));
                text(g, config, "Best " + best, 8, 25, rgb(config, HudConfig.ColorSlot.TEXT));
            } else {
                g.fill(2, 8, 4, 44, rgb(config, HudConfig.ColorSlot.ANCHOR));
                text(g, config, "Anchors", 8, 4, rgb(config, HudConfig.ColorSlot.ANCHOR));
                text(g, config, "Last " + current, 8, 15, rgb(config, HudConfig.ColorSlot.TEXT));
                text(g, config, "Best " + best, 8, 26, rgb(config, HudConfig.ColorSlot.TEXT));
                text(g, config, "Consistency " + score(d.anchorConsistency()), 8, 37, rgb(config, HudConfig.ColorSlot.TEXT));
            }
            row = config.minimal ? 38 : 52;
        }
        if (config.mode != HudConfig.Mode.ANCHOR) {
            var r = d.crystalSequences;
            if (config.minimal) {
                text(g, config, "Crystals", 8, row + 3, rgb(config, HudConfig.ColorSlot.CRYSTAL));
                text(g, config, r.current() + "/s  Best " + r.peak + "/s", 8, row + 14, rgb(config, HudConfig.ColorSlot.TEXT));
            } else {
                g.fill(2, row + 8, 4, row + 44, rgb(config, HudConfig.ColorSlot.CRYSTAL));
                text(g, config, "Crystals", 8, row + 4, rgb(config, HudConfig.ColorSlot.CRYSTAL));
                text(g, config, "Now " + r.current() + "/s   Top " + r.peak + "/s", 8, row + 15, rgb(config, HudConfig.ColorSlot.TEXT));
                text(g, config, String.format(Locale.ROOT, "Average %.1f/s", r.average()), 8, row + 26, rgb(config, HudConfig.ColorSlot.TEXT));
                text(g, config, "Consistency " + score(d.crystalConsistency()), 8, row + 37, rgb(config, HudConfig.ColorSlot.TEXT));
            }
        }
        g.pose().popMatrix();
    }
}



