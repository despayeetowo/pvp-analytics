package dev.pvpanalytics;

import com.mojang.blaze3d.platform.InputConstants;
import dev.pvpanalytics.gui.AnalyticsScreen;
import net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.resources.Identifier;
import org.lwjgl.glfw.GLFW;

/** Polls the physical key so that vanilla sneak never has its input consumed. */
public final class KeybindHandler {
    private static final long TAP_NANOS = 200_000_000L;
    public static KeyMapping open, reset;
    private static boolean wasDown;
    private static boolean tainted;
    private static boolean suppressed;
    private static long pressedAt;

    private KeybindHandler() {}

    static void register() {
        KeyMapping.Category category = KeyMapping.Category.register(
                Identifier.fromNamespaceAndPath("pvpanalytics", "tracker"));
        open = KeyBindingHelper.registerKeyBinding(new KeyMapping(
                "key.pvpanalytics.open", InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_RIGHT_SHIFT, category));
        reset = KeyBindingHelper.registerKeyBinding(new KeyMapping(
                "key.pvpanalytics.reset", InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_UNKNOWN, category));
    }

    /** Stops the key press that closed the screen from reopening it. */
    public static void suppressUntilRelease() {
        suppressed = true;
    }

    static void tick(Minecraft client) {
        boolean down = isDown(client);
        while (reset.consumeClick()) { 
            if (client.screen == null && client.player != null && PvPAnalyticsClient.stats != null) PvPAnalyticsClient.stats.reset();
        }
        // Sharing the sneak key: open on a short tap only, so holding sneak does nothing.
        boolean tapMode = open.same(client.options.keyShift);
        boolean free = client.screen == null && client.player != null;

        if (down && !wasDown) {
            pressedAt = System.nanoTime();
            tainted = !free;
            if (!tapMode && free && !suppressed) openScreen(client);
        }
        if (down && (!free || client.options.keyAttack.isDown() || client.options.keyUse.isDown())) {
            tainted = true;
        }
        if (!down && wasDown && tapMode && free && !tainted && !suppressed
                && System.nanoTime() - pressedAt <= TAP_NANOS) {
            openScreen(client);
        }
        if (!down) suppressed = false;
        wasDown = down;
    }

    public static void bind(boolean resetBinding, InputConstants.Key key) {
        (resetBinding ? reset : open).setKey(key);
        KeyMapping.resetMapping();
        Minecraft.getInstance().options.save();
    }

    private static void openScreen(Minecraft client) {
        client.setScreen(new AnalyticsScreen());
    }

    private static boolean isDown(Minecraft client) {
        InputConstants.Key key = KeyBindingHelper.getBoundKeyOf(open);
        if (key.getValue() < 0) return false; // unbound
        if (key.getType() == InputConstants.Type.MOUSE) {
            return GLFW.glfwGetMouseButton(client.getWindow().handle(), key.getValue()) == GLFW.GLFW_PRESS;
        }
        return key.getType() == InputConstants.Type.KEYSYM
                && InputConstants.isKeyDown(client.getWindow(), key.getValue());
    }
}
