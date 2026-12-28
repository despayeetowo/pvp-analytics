package dev.pvpanalytics.gui;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Properties;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public final class HudConfig {
    public enum Mode { BOTH, ANCHOR, CRYSTAL }
    public enum ColorSlot { BACKGROUND, ANCHOR, CRYSTAL, TEXT, OUTLINE }
    public enum Theme {
        MONO(0x171719, 0xE4E4E7, 0xA1A1AA, 0xF4F4F5, 0x52525B),
        PURPLE(0x1A1824, 0xA66BFF, 0xFF6BBD, 0xF2F0F7, 0x514866),
        OCEAN(0x102333, 0x59C8FF, 0x56E0C1, 0xE6F6FF, 0x37657C),
        FOREST(0x17241D, 0x8EDB90, 0xE7C879, 0xF1F7E9, 0x4C7055),
        ROSE(0x291822, 0xF59ACB, 0xFF8F80, 0xFFF0F5, 0x795367);
        final int[] colors;
        Theme(int... colors) { this.colors = colors; }
    }
    private static final Logger LOG = LoggerFactory.getLogger("pvpanalytics");
    private final Path file;
    public float x = 12, y = 60, scale = 1;
    public Mode mode = Mode.BOTH;
    public boolean smooth = true, normalFont = true, outline;
    public volatile boolean tracking;
    private int[] colors = Theme.PURPLE.colors.clone();
    private int[] menuColors = Theme.PURPLE.colors.clone();
    private int menuButtonColor = Theme.PURPLE.colors[1];
    private int pickedColor = Theme.PURPLE.colors[1];
    public int pickedColor() { return pickedColor; }
    public int menuColor(ColorSlot slot) { return menuColors[slot.ordinal()]; }
    public int menuButtonColor() { return menuButtonColor; }
    public void menuButtonColor(int rgb) { menuButtonColor = rgb & 0xFFFFFF; }
    public int color(ColorSlot slot) { return colors[slot.ordinal()]; }
    public void color(ColorSlot slot, int rgb) { colors[slot.ordinal()] = rgb & 0xFFFFFF; }
    public void theme(Theme theme) {
        colors = theme.colors.clone();
        menuColors = theme.colors.clone();
        menuButtonColor = theme.colors[1];
        pickedColor = theme.colors[1];
    }
    private static int blend(int a, int b, float t) {
        int r = Math.round(((a >> 16) & 255) * (1-t) + ((b >> 16) & 255) * t);
        int g = Math.round(((a >> 8) & 255) * (1-t) + ((b >> 8) & 255) * t);
        int v = Math.round((a & 255) * (1-t) + (b & 255) * t);
        return (r << 16) | (g << 8) | v;
    }
    /** Generate a readable dark palette from the chosen accent. */
    public void pickedColor(int rgb) {
        pickedColor = rgb & 0xFFFFFF;
        int background = blend(0x151519, pickedColor, .13f);
        int secondary = blend(pickedColor, 0xFFFFFF, .23f);
        int text = blend(0xFFFFFF, pickedColor, .09f);
        int outline = blend(background, pickedColor, .34f);
        colors = new int[] { background, pickedColor, secondary, text, outline };
        menuColors = colors.clone();
        menuButtonColor = pickedColor;
    }
    public int opacity = 90, menuOpacity = 100;
    public boolean glass, hudGlass, minimal;
    public boolean buttonAnimations = true;

    public HudConfig(Path file) {
        this.file = file;
        if (!Files.exists(file)) return;
        try (var in = Files.newInputStream(file)) {
            Properties p = new Properties();
            p.load(in);
            x = Math.max(0, Float.parseFloat(p.getProperty("x", "12")));
            y = Math.max(0, Float.parseFloat(p.getProperty("y", "60")));
            scale = Math.max(0.5f, Math.min(2f, Float.parseFloat(p.getProperty("scale", "1"))));
            mode = Mode.valueOf(p.getProperty("mode", "BOTH"));
            tracking = Boolean.parseBoolean(p.getProperty("tracking", "false"));
            outline = Boolean.parseBoolean(p.getProperty("outline", "false"));
            for (ColorSlot slot : ColorSlot.values()) {
                String value = p.getProperty("color." + slot.name());
                if (value != null && value.matches("[0-9a-fA-F]{6}")) color(slot, Integer.parseInt(value, 16));
            }
            // Move the previous stock default to Purple once. Explicit Mono choices persist.
            if (!p.containsKey("paletteVersion") &&
                    java.util.Arrays.equals(colors, Theme.MONO.colors)) theme(Theme.PURPLE);
            // Recover the closest stock menu palette for older settings.
            Theme nearest = Theme.PURPLE;
            for (Theme theme : Theme.values())
                if (theme.colors[0] == colors[0]) { nearest = theme; break; }
            menuColors = nearest.colors.clone();
            for (ColorSlot slot : ColorSlot.values()) {
                String value = p.getProperty("menu.color." + slot.name());
                if (value != null && value.matches("[0-9a-fA-F]{6}"))
                    menuColors[slot.ordinal()] = Integer.parseInt(value, 16);
            }
            String button = p.getProperty("menu.buttonColor");
            menuButtonColor = button != null && button.matches("[0-9a-fA-F]{6}")
                    ? Integer.parseInt(button, 16) : menuColors[ColorSlot.ANCHOR.ordinal()];
            String picked = p.getProperty("pickedColor", "");
            pickedColor = picked.matches("[0-9a-fA-F]{6}") ? Integer.parseInt(picked, 16) : color(ColorSlot.ANCHOR);
            buttonAnimations = Boolean.parseBoolean(p.getProperty("buttonAnimations", "true"));
            minimal = Boolean.parseBoolean(p.getProperty("minimal", "false"));
            smooth = Boolean.parseBoolean(p.getProperty("smooth", "true"));
            normalFont = Boolean.parseBoolean(p.getProperty("normalFont", "true"));
            opacity = Math.max(0, Math.min(100, Integer.parseInt(p.getProperty("opacity", "90"))));
            menuOpacity = Math.max(20, Math.min(100, Integer.parseInt(p.getProperty("menuOpacity", "100"))));
            glass = Boolean.parseBoolean(p.getProperty("glass", "false"));
            hudGlass = Boolean.parseBoolean(p.getProperty("hudGlass", "false"));
            if (!Float.isFinite(x) || !Float.isFinite(y) || !Float.isFinite(scale)) throw new IllegalArgumentException();
        } catch (IOException | RuntimeException e) {
            LOG.warn("Could not read HUD settings", e);
            x = 12; y = 60; scale = 1; mode = Mode.BOTH; tracking = false; outline = false;
            smooth = true; normalFont = true; opacity = 90; menuOpacity = 100; glass = false; hudGlass = false; minimal = false; buttonAnimations = true; theme(Theme.PURPLE);
        }
    }

    public void save() {
        Properties p = new Properties();
        p.setProperty("x", Float.toString(x));
        p.setProperty("y", Float.toString(y));
        p.setProperty("scale", Float.toString(scale));
        p.setProperty("mode", mode.name());
        p.setProperty("paletteVersion", "1");
        p.setProperty("pickedColor", String.format(java.util.Locale.ROOT, "%06X", pickedColor));
        p.setProperty("tracking", Boolean.toString(tracking));
        p.setProperty("outline", Boolean.toString(outline));
        for (ColorSlot slot : ColorSlot.values())
            p.setProperty("color." + slot.name(), String.format(java.util.Locale.ROOT, "%06X", color(slot)));
        for (ColorSlot slot : ColorSlot.values())
            p.setProperty("menu.color." + slot.name(), String.format(java.util.Locale.ROOT, "%06X", menuColor(slot)));
        p.setProperty("menu.buttonColor", String.format(java.util.Locale.ROOT, "%06X", menuButtonColor()));
        p.setProperty("smooth", Boolean.toString(smooth));
        p.setProperty("normalFont", Boolean.toString(normalFont));
        p.setProperty("opacity", Integer.toString(opacity));
        p.setProperty("menuOpacity", Integer.toString(menuOpacity));
        p.setProperty("buttonAnimations", Boolean.toString(buttonAnimations));
        p.setProperty("minimal", Boolean.toString(minimal));
        p.setProperty("glass", Boolean.toString(glass));
        p.setProperty("hudGlass", Boolean.toString(hudGlass));
        try (var out = Files.newOutputStream(file)) {
            p.store(out, "PvP Analytics HUD");
        } catch (IOException e) {
            LOG.warn("Could not save HUD settings", e);
        }
    }
}







