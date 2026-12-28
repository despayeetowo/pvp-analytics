package dev.pvpanalytics.gui;

import dev.pvpanalytics.KeybindHandler;
import dev.pvpanalytics.PvPAnalyticsClient;
import dev.pvpanalytics.stats.StatsData;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.CharacterEvent;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.FontDescription;
import net.minecraft.resources.Identifier;
import org.lwjgl.glfw.GLFW;
import java.awt.Color;
import java.util.Locale;

public final class AnalyticsScreen extends Screen {
    private static final int W = 600, H = 500;
    private int BG, CARD, LINE, TEXT, MUTED, BRIGHT, SELECTED, ACCENT, SECONDARY;
    private static final FontDescription FONT = new FontDescription.Resource(
            Identifier.fromNamespaceAndPath("pvpanalytics", "normal"));
    private float scale = 1, left, top, hue, saturation, brightness;
    private boolean moving, confirming, editingHex, replaceHex, draggingHud, pickerReady;
    private int slider, binding;
    private long modalOpened, modalClosing;
    private Runnable modalAction;
    private double hoverX, hoverY;
    private final java.util.Map<Long, ButtonMotion> buttonMotion = new java.util.HashMap<>();
    private static final class ButtonMotion {
        float amount;
        long last;
        float update(boolean hovered, long now) {
            if (last == 0) last = now;
            float dt = Math.min(.05f, (now - last) / 1e9f);
            last = now;
            amount += ((hovered ? 1f : 0f) - amount) * (1 - (float)Math.exp(-18 * dt));
            return amount;
        }
    }
    private final long openedAt = System.nanoTime();
    private long closingAt;
    private float dragX, dragY;
    private String hex = "";

    public AnalyticsScreen() { this(false); }
    public AnalyticsScreen(boolean reset) { super(Component.literal("PvP Analytics")); if (reset) showModal(true, 0); }
    private HudConfig config() { return PvPAnalyticsClient.hud; }
    @Override public boolean isPauseScreen() { return false; }
    @Override public void renderBackground(GuiGraphics g, int x, int y, float delta) {
        if (!config().glass) g.fill(0, 0, width, height, 0x33000000);
    }
    private static int mix(int a, int b, float t) {
        int r = Math.round(((a >> 16) & 255) * (1-t) + ((b >> 16) & 255) * t);
        int g = Math.round(((a >> 8) & 255) * (1-t) + ((b >> 8) & 255) * t);
        int v = Math.round((a & 255) * (1-t) + (b & 255) * t);
        return (r << 16) | (g << 8) | v;
    }
    private void palette() {
        int bg = config().menuColor(HudConfig.ColorSlot.BACKGROUND);
        int accent = config().menuColor(HudConfig.ColorSlot.ANCHOR);
        int text = config().menuColor(HudConfig.ColorSlot.TEXT);
        ACCENT = 0xFF000000 | accent;
        SECONDARY = 0xFF000000 | config().menuColor(HudConfig.ColorSlot.CRYSTAL);
        BG = bg;
        CARD = mix(bg, text, .065f);
        LINE = 0xFF000000 | mix(bg, config().menuColor(HudConfig.ColorSlot.OUTLINE), .65f);
        SELECTED = 0xFF000000 | mix(bg, config().menuButtonColor(), .38f);
        TEXT = 0xFFF0F0F2;
        MUTED = 0xFFB5B5BD;
        BRIGHT = 0xFFF0F0F2;
    }
    private Component menuText(String s) {
        return config().normalFont ? Component.literal(s).withStyle(style -> style.withFont(FONT)) : Component.literal(s);
    }
    private void label(GuiGraphics g, String s, int x, int y, int color) {
        g.drawString(font, menuText(s), x, y, color == MUTED ? MUTED : TEXT, false);
    }
    private void box(GuiGraphics g, int x, int y, int w, int h, int color) {
        GraphRenderer.round(g, x, y, w, h, Math.min(5, h / 2), color);
    }
    private void card(GuiGraphics g, int x, int y, int w, int h) {
        int alpha = config().glass ? 65 : Math.min(255, config().menuOpacity * 255 / 100);
        box(g, x, y, w, h, (alpha << 24) | CARD);
    }
    private void button(GuiGraphics g, int x, int y, int w, String s, boolean selected) {
        float hover = 0;
        if (config().buttonAnimations) {
            long key = ((long)x << 32) | (y & 0xFFFFFFFFL);
            var motion = buttonMotion.computeIfAbsent(key, k -> new ButtonMotion());
            hover = motion.update(hit(hoverX, hoverY, x, y, w, 18), System.nanoTime());
        }
        float size = .98f + .055f * hover;
        g.pose().pushMatrix();
        if (config().buttonAnimations) {
            g.pose().translate(x + w / 2f, y + 9f);
            g.pose().scale(size, size);
            g.pose().translate(-(x + w / 2f), -(y + 9f));
        }
        box(g, x, y, w, 18, selected ? SELECTED : (0xFF000000 | mix(BG, config().menuButtonColor(), .20f + .13f * hover)));
        var component = menuText(s);
        int textWidth = font.width(component);
        g.drawString(font, component, x + (w - textWidth) / 2, y + (18 - font.lineHeight) / 2, selected ? TEXT : BRIGHT, false);
        g.pose().popMatrix();
    }
    private boolean hit(double x, double y, int bx, int by, int w, int h) {
        return x >= bx && x < bx + w && y >= by && y < by + h;
    }
    private void slider(GuiGraphics g, int y, String label, float value) {
        label(g, label, 320, y, MUTED);
        g.fill(420, y + 5, 574, y + 8, LINE);
        g.fill(420, y + 5, 420 + Math.round(154 * value), y + 8, BRIGHT);
        box(g, 416 + Math.round(154 * value), y + 2, 8, 9, TEXT);
    }
    private int editingColor() { return config().pickedColor(); }
    private void syncPicker() {
        int c = editingColor();
        float[] hsv = Color.RGBtoHSB((c >> 16) & 255, (c >> 8) & 255, c & 255, null);
        hue = hsv[0]; saturation = hsv[1]; brightness = hsv[2]; pickerReady = true;
    }
    private void applyPicker() {
        int rgb = Color.HSBtoRGB(hue, saturation, brightness);
        config().pickedColor(rgb);
    }
    private void picker(GuiGraphics g) {
        if (!pickerReady) syncPicker();
        int x = 320, y = 232, w = 202, h = 88;
        int pure = 0xFF000000 | (Color.HSBtoRGB(hue, 1, 1) & 0xFFFFFF);
        for (int i = 0; i < w; i++) {
            float s = i / (float)(w - 1);
            g.fill(x + i, y, x + i + 1, y + h, Color.HSBtoRGB(hue, s, 1));
        }
        g.fillGradient(x, y, x + w, y + h, 0x00000000, 0xFF000000);
        for (int i = 0; i < h; i++)
            g.fill(530, y + i, 546, y + i + 1, Color.HSBtoRGB(i / (float)(h - 1), 1, 1));
        int cx = x + Math.round(saturation * (w - 1)), cy = y + Math.round((1 - brightness) * (h - 1));
        g.fill(cx - 3, cy - 3, cx + 4, cy + 4, 0xFF000000);
        g.fill(cx - 2, cy - 2, cx + 3, cy + 3, 0xFFFFFFFF);
        g.fill(cx - 1, cy - 1, cx + 2, cy + 2, 0xFF000000 | editingColor());
        int hy = y + Math.round(hue * (h - 1));
        g.fill(527, hy - 1, 549, hy + 2, 0xFFFFFFFF);
        box(g, 554, 232, 20, 20, 0xFF000000 | editingColor());
    }
    @Override public void render(GuiGraphics g, int mouseX, int mouseY, float delta) {
        palette();
        if (!config().buttonAnimations) buttonMotion.clear();
        if (moving) {
            hoverX = mouseX; hoverY = mouseY;
            AnalyticsHud.render(g, config());
            box(g, 8, 8, 224, 24, 0xFF000000 | BG);
            label(g, "Drag HUD to move it", 16, 13, TEXT);
            button(g, 164, 11, 62, "Done", true);
            return;
        }
        float progress = closingAt == 0
                ? Math.min(1f, (System.nanoTime() - openedAt) / 240_000_000f)
                : Math.max(0f, 1f - (System.nanoTime() - closingAt) / 180_000_000f);
        if (closingAt != 0 && progress <= 0) { finishClose(); return; }
        float eased = 1 - (float)Math.pow(1 - progress, 3);
        float fit = Math.max(.1f, Math.min(1f, Math.min(width / (W + 12f), height / (H + 12f))));
        scale = fit * (.92f + .08f * eased);
        left = (width - W * scale) / 2; top = (height - H * scale) / 2 + 12 * (1 - eased);
        hoverX = (mouseX - left) / scale; hoverY = (mouseY - top) / scale;
        if (config().glass) MenuGlass.render(g, (int)left, (int)top,
                (int)Math.ceil(left + W * scale), (int)Math.ceil(top + H * scale));
        g.pose().pushMatrix(); g.pose().translate(left, top); g.pose().scale(scale, scale);
        int alpha = config().glass ? Math.min(105, config().menuOpacity * 255 / 100) : config().menuOpacity * 255 / 100;

        box(g, 0, 0, W, H, (alpha << 24) | BG);
        if (config().glass) g.fill(6, 0, W - 6, 1, (0x88 << 24) | (BRIGHT & 0xFFFFFF));
        label(g, "PvP Analytics", 14, 8, TEXT);
        label(g, "Performance dashboard", 14, 22, MUTED);
        button(g, 358, 10, 94, config().tracking ? "Tracking ON" : "Tracking OFF", config().tracking);
        button(g, 458, 10, 62, "Reset", false);
        button(g, 526, 10, 62, "Close", false);
        g.fill(12, 38, 588, 39, LINE);
        stats(g, PvPAnalyticsClient.stats.data());
        settings(g);
        if (!confirming && hit(hoverX, hoverY, 381, 273, 18, 18)) {
            box(g, 326, 294, 254, 44, 0xFF000000 | CARD);
            label(g, "The accent color adjusts HUD and", 334, 300, TEXT);
            label(g, "menu colors automatically.", 334, 316, TEXT);
        }
        if (confirming || binding != 0) {
            float p = modalClosing == 0 ? Math.min(1f, (System.nanoTime() - modalOpened) / 180_000_000f)
                    : Math.max(0f, 1f - (System.nanoTime() - modalClosing) / 140_000_000f);
            if (modalClosing != 0 && p <= 0) {
                confirming = false; binding = 0; modalClosing = 0;
                Runnable action = modalAction; modalAction = null;
                if (action != null) action.run();
            } else {
                float ease = 1 - (float)Math.pow(1 - p, 3);
                g.fill(0, 0, W, H, (Math.round(155 * ease) << 24));
                g.pose().pushMatrix();
                g.pose().translate(300, 204);
                float size = .90f + .10f * ease;
                g.pose().scale(size, size);
                g.pose().translate(-300, -204 + 5 * (1 - ease));
                box(g, 185, 158, 230, 92, 0xFF000000 | CARD);
                if (confirming) {
                    label(g, "Reset all statistics?", 199, 170, TEXT);
                    label(g, "This cannot be undone.", 199, 186, MUTED);
                    button(g, 199, 217, 85, "Cancel", false);
                    button(g, 294, 217, 85, "Reset", true);
                } else {
                    label(g, binding == 1 ? "Bind menu key" : "Bind reset key", 199, 170, TEXT);
                    var key = binding == 1 ? KeybindHandler.open : KeybindHandler.reset;
                    label(g, "Press any key to bind", 199, 185, TEXT);
                    label(g, "Current: " + key.getTranslatedKeyMessage().getString(), 199, 199, MUTED);
                    button(g, 199, 217, 85, "Cancel", false);
                    button(g, 294, 217, 85, "Unbind", false);
                }
                g.pose().popMatrix();
            }
        }
        g.pose().popMatrix();
    }
    private void stats(GuiGraphics g, StatsData d) {
        card(g, 12, 44, 290, 140);
        label(g, "Anchors", 22, 51, ACCENT);
        int n = d.recentAnchors.size();
        String last = n == 0 ? "-" : String.format(Locale.ROOT, "%.2f ms / %d t",
                d.recentAnchors.get(n - 1) / 1e6, d.recentAnchorTicks.get(n - 1));
        String best = d.anchors == 0 ? "-" : String.format(Locale.ROOT, "%.2f ms / %d t", d.fastestNanos / 1e6, d.fastestTicks);
        String avg = d.anchors == 0 ? "-" : String.format(Locale.ROOT, "%.2f ms / %.2f t",
                d.anchorSumNanos / (double)d.anchors / 1e6, d.anchorTickSum / (double)d.anchors);
        label(g, "Last", 22, 73, MUTED); label(g, last, 112, 73, TEXT);
        label(g, "Fastest", 22, 92, MUTED); label(g, best, 112, 92, TEXT);
        label(g, "Average", 22, 111, MUTED); label(g, avg, 112, 111, TEXT);
        label(g, "Total", 22, 130, MUTED); label(g, Long.toString(d.anchors), 112, 130, TEXT);
        label(g, "Consistency", 22, 149, MUTED); label(g, AnalyticsHud.score(d.anchorConsistency()), 112, 149, TEXT);

        card(g, 12, 190, 290, 100);
        label(g, "Crystals", 22, 197, SECONDARY);
        var r = d.crystalSequences;
        label(g, "Current " + r.current() + "/s", 22, 217, BRIGHT);
        label(g, "Top " + r.peak + "/s", 155, 217, BRIGHT);
        label(g, String.format(Locale.ROOT, "Average %.1f/s", r.average()), 22, 237, TEXT);
        label(g, "Total " + r.total, 155, 237, TEXT);
        label(g, "Consistency " + AnalyticsHud.score(d.crystalConsistency()), 22, 260, TEXT);

        card(g, 12, 296, 290, 72);
        label(g, "Recent anchors", 22, 302, TEXT);
        for (int i = 0; i < 3 && i < n; i++) {
            int index = n - 1 - i;
            label(g, "#" + (i + 1), 22, 320 + 15 * i, MUTED);
            label(g, String.format(Locale.ROOT, "%.2f ms / %d t", d.recentAnchors.get(index) / 1e6,
                    d.recentAnchorTicks.get(index)), 112, 320 + 15 * i, TEXT);
        }
        if (n == 0) label(g, "No anchors recorded yet.", 22, 320, MUTED);

        card(g, 12, 374, 290, 118);
        label(g, "Interface", 22, 380, TEXT);
        button(g, 22, 397, 130, config().buttonAnimations ? "Motion ON" : "Motion OFF", config().buttonAnimations);
        button(g, 158, 397, 134, config().glass ? "Menu blur ON" : "Menu blur OFF", config().glass);
        label(g, "Opacity " + config().menuOpacity + "%", 22, 425, MUTED);
        float opacity = (config().menuOpacity - 20) / 80f;
        g.fill(140, 430, 286, 433, LINE);
        g.fill(140, 430, 140 + Math.round(146 * opacity), 433, BRIGHT);
        box(g, 136 + Math.round(146 * opacity), 427, 8, 9, TEXT);
        button(g, 22, 452, 130, "Menu key", binding == 1);
        button(g, 158, 452, 134, "Reset key", binding == 2);

    }
    private void settings(GuiGraphics g) {
        card(g, 308, 44, 280, 172);
        label(g, "HUD settings", 320, 49, TEXT);
        button(g, 320, 63, 76, "Both", config().mode == HudConfig.Mode.BOTH);
        button(g, 400, 63, 80, "Anchor", config().mode == HudConfig.Mode.ANCHOR);
        button(g, 484, 63, 90, "Crystal", config().mode == HudConfig.Mode.CRYSTAL);
        slider(g, 87, "Scale " + Math.round(config().scale * 100) + "%", (config().scale - .5f) / 1.5f);
        slider(g, 110, "HUD opacity " + config().opacity + "%", config().opacity / 100f);
        button(g, 320, 132, 116, config().normalFont ? "Font: Plex" : "Font: Minecraft", config().normalFont);
        button(g, 440, 132, 68, config().smooth ? "Round ON" : "Round OFF", config().smooth);
        button(g, 512, 132, 62, config().outline ? "Line ON" : "Line OFF", config().outline);
        button(g, 320, 157, 120, "Move HUD", false);
        button(g, 446, 157, 128, "Reset position", false);
        button(g, 320, 183, 120, config().hudGlass ? "HUD blur ON" : "HUD blur OFF", config().hudGlass);
        button(g, 446, 183, 128, config().minimal ? "Minimal ON" : "Minimal OFF", config().minimal);

        card(g, 308, 222, 280, 42);
        label(g, "Theme", 320, 226, TEXT);
        String[] themes = {"Mono", "Purple", "Ocean", "Forest", "Rose"};
        for (int i = 0; i < themes.length; i++) button(g, 320 + i * 52, 240, 49, themes[i], false);

        card(g, 308, 270, 280, 184);
        label(g, "Accent color", 320, 277, TEXT);
        g.blit(Identifier.fromNamespaceAndPath("pvpanalytics", "textures/gui/info.png"),
                384, 276, 396, 288, 0f, 1f, 0f, 1f);
        label(g, "Choose a color or enter a hex code", 320, 296, MUTED);
        g.pose().pushMatrix(); g.pose().translate(0, 78); picker(g); g.pose().popMatrix();
        box(g, 320, 414, 110, 20, editingHex ? SELECTED : LINE);
        label(g, "#" + (editingHex ? hex : String.format(Locale.ROOT, "%06X", editingColor())), 327, 417, TEXT);
        label(g, "Edit hex", 440, 418, MUTED);
        if ((config().glass || config().hudGlass) && MenuGlass.unavailable()) label(g, "Blur unavailable", 320, 438, MUTED);
    }
    private void setSlider(double x, double y) {
        float v = (float)Math.max(0, Math.min(1, (x - 420) / 154));
        if (slider == 1) config().scale = .5f + 1.5f * v;
        if (slider == 2) config().opacity = Math.round(v * 100);
        if (slider == 3) config().menuOpacity = 20 + Math.round(80 * (float)Math.max(0, Math.min(1, (x - 140) / 146)));
        if (slider == 4) {
            saturation = (float)Math.max(0, Math.min(1, (x - 320) / 201));
            brightness = 1 - (float)Math.max(0, Math.min(1, (y - 310) / 87));
            applyPicker();
        }
        if (slider == 5) {
            hue = (float)Math.max(0, Math.min(1, (y - 310) / 87));
            applyPicker();
        }
    }
    private void showModal(boolean reset, int keyBinding) {
        confirming = reset; binding = keyBinding;
        modalOpened = System.nanoTime(); modalClosing = 0; modalAction = null;
    }
    private void dismissModal(Runnable action) {
        if (modalClosing == 0) { modalClosing = System.nanoTime(); modalAction = action; }
    }
    private void save() { config().save(); }
    @Override public boolean mouseClicked(MouseButtonEvent e, boolean doubled) {
        if (closingAt != 0) return true;
        if (e.button() != 0) return false;
        if (moving) {
            if (hit(e.x(), e.y(), 164, 11, 62, 18)) { moving = false; save(); return true; }
            var c = config();
            if (hit(e.x(), e.y(), (int)c.x, (int)c.y,
                    Math.round(AnalyticsHud.width(c) * c.scale), Math.round(AnalyticsHud.height(c) * c.scale))) {
                draggingHud = true; dragX = (float)e.x() - c.x; dragY = (float)e.y() - c.y; return true;
            }
            return false;
        }
        double x = (e.x() - left) / scale, y = (e.y() - top) / scale;
        if (confirming || binding != 0) {
            if (modalClosing != 0) return true;
            if (hit(x,y,199,217,85,18)) dismissModal(null);
            if (hit(x,y,294,217,85,18)) {
                if (confirming) dismissModal(() -> PvPAnalyticsClient.stats.reset());
                else {
                    boolean resetKey = binding == 2;
                    dismissModal(() -> KeybindHandler.bind(resetKey,
                            com.mojang.blaze3d.platform.InputConstants.UNKNOWN));
                }
            }
            return true;
        }
        if (hit(x,y,22,452,130,18)) { showModal(false, 1); return true; }
        if (hit(x,y,158,452,134,18)) { showModal(false, 2); return true; }
        editingHex = false;
        if (hit(x,y,358,10,94,18)) { PvPAnalyticsClient.setTracking(!config().tracking); return true; }
        if (hit(x,y,458,10,62,18)) { showModal(true, 0); return true; }
        if (hit(x,y,526,10,62,18)) { onClose(); return true; }
        if (hit(x,y,320,63,76,18)) config().mode = HudConfig.Mode.BOTH;
        else if (hit(x,y,400,63,80,18)) config().mode = HudConfig.Mode.ANCHOR;
        else if (hit(x,y,484,63,90,18)) config().mode = HudConfig.Mode.CRYSTAL;
        else if (hit(x,y,416,84,162,20)) slider = 1;
        else if (hit(x,y,416,107,162,20)) slider = 2;
        else if (hit(x,y,136,423,154,20)) slider = 3;
        else if (hit(x,y,320,310,202,88)) slider = 4;
        else if (hit(x,y,530,310,16,88)) slider = 5;
        else if (hit(x,y,320,132,116,18)) config().normalFont = !config().normalFont;
        else if (hit(x,y,440,132,68,18)) config().smooth = !config().smooth;
        else if (hit(x,y,512,132,62,18)) config().outline = !config().outline;
        else if (hit(x,y,320,157,120,18)) {
            var c = config();
            c.x = Math.max(0, Math.min(c.x, width - AnalyticsHud.width(c) * c.scale));
            c.y = Math.max(0, Math.min(c.y, height - AnalyticsHud.height(c) * c.scale));
            moving = true; save(); return true;
        } else if (hit(x,y,446,157,128,18)) { config().x = 12; config().y = 60; }
        else if (hit(x,y,320,183,120,18)) config().hudGlass = !config().hudGlass;
        else if (hit(x,y,446,183,128,18)) config().minimal = !config().minimal;
        else if (y >= 240 && y < 258 && x >= 320 && x < 580) {
            config().theme(HudConfig.Theme.values()[Math.min(4, (int)(x-320)/52)]); syncPicker();
        } else if (hit(x,y,22,397,130,18)) config().buttonAnimations = !config().buttonAnimations;
        else if (hit(x,y,158,397,134,18)) config().glass = !config().glass;
        else if (hit(x,y,320,414,110,20)) {
            hex = String.format(Locale.ROOT, "%06X", editingColor());
            editingHex = replaceHex = true; return true;
        }
        if (slider != 0) { setSlider(x,y); return true; }
        save(); return true;
    }
    @Override public boolean mouseDragged(MouseButtonEvent e, double dx, double dy) {
        if (slider != 0) { setSlider((e.x() - left) / scale, (e.y() - top) / scale); return true; }
        if (draggingHud) {
            config().x = Math.max(0, Math.min((float)e.x() - dragX, width - AnalyticsHud.width(config()) * config().scale));
            config().y = Math.max(0, Math.min((float)e.y() - dragY, height - AnalyticsHud.height(config()) * config().scale));
            return true;
        }
        return false;
    }
    @Override public boolean mouseReleased(MouseButtonEvent e) {
        boolean handled = slider != 0 || draggingHud;
        slider = 0; draggingHud = false;
        if (handled) save();
        return handled;
    }
    private void commitHex(String value) {
        int rgb = Integer.parseInt(value, 16);
        config().pickedColor(rgb);
        syncPicker(); save(); editingHex = false;
    }
    @Override public boolean charTyped(CharacterEvent e) {
        if (!editingHex) return super.charTyped(e);
        String s = e.codepointAsString().toUpperCase(Locale.ROOT);
        if (s.matches("[0-9A-F]")) {
            if (replaceHex) { hex = ""; replaceHex = false; }
            if (hex.length() < 6) hex += s;
            if (hex.length() == 6) commitHex(hex);
        }
        return true;
    }
    @Override public boolean keyPressed(KeyEvent e) {
        if (confirming || binding != 0) {
            if (modalClosing != 0) return true;
            if (e.key() == GLFW.GLFW_KEY_ESCAPE) dismissModal(null);
            else if (binding != 0) {
                boolean resetKey = binding == 2;
                var key = com.mojang.blaze3d.platform.InputConstants.getKey(e);
                dismissModal(() -> KeybindHandler.bind(resetKey, key));
            }
            return true;
        }
        if (editingHex) {
            if (e.isPaste()) {
                String s = minecraft.keyboardHandler.getClipboard().trim().replaceFirst("^#", "");
                if (s.matches("[0-9a-fA-F]{6}")) commitHex(s);
            } else if (e.key() == GLFW.GLFW_KEY_ESCAPE || e.key() == GLFW.GLFW_KEY_ENTER) editingHex = false;
            else if (e.key() == GLFW.GLFW_KEY_BACKSPACE) {
                if (replaceHex) { hex = ""; replaceHex = false; }
                else if (!hex.isEmpty()) hex = hex.substring(0, hex.length()-1);
            }
            return true;
        }
        if (e.key() == GLFW.GLFW_KEY_ESCAPE && (moving || confirming)) {
            moving = confirming = false; save(); return true;
        }
        return super.keyPressed(e);
    }
    @Override public void onClose() {
        if (closingAt == 0) { closingAt = System.nanoTime(); save(); KeybindHandler.suppressUntilRelease(); }
    }
    private void finishClose() {
        MenuGlass.release(); super.onClose();
    }
}



