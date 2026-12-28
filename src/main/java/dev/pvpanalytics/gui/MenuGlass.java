package dev.pvpanalytics.gui;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.textures.FilterMode;
import com.mojang.blaze3d.textures.GpuTexture;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.texture.AbstractTexture;
import net.minecraft.resources.Identifier;

/** Restricts Minecraft's GUI blur to the dashboard by restoring the surrounding scene. */
public final class MenuGlass {
    private static final Identifier ID = Identifier.fromNamespaceAndPath("pvpanalytics", "menu_snapshot");
    private static Snapshot snapshot, hudBlurred;
    private static final Identifier HUD_ID = Identifier.fromNamespaceAndPath("pvpanalytics", "hud_blurred");
    private static boolean hudCapture;
    private static com.mojang.blaze3d.resource.CrossFrameResourcePool pool;
    private static boolean captureRequested, failed;
    private static final org.slf4j.Logger LOG = org.slf4j.LoggerFactory.getLogger("pvpanalytics");

    private static final class Snapshot extends AbstractTexture {
        final int width, height;
        Snapshot(GpuTexture source) {
            width = source.getWidth(0); height = source.getHeight(0);
            var device = RenderSystem.getDevice();
            texture = device.createTexture("PvP Analytics menu snapshot",
                    GpuTexture.USAGE_COPY_DST | GpuTexture.USAGE_COPY_SRC | GpuTexture.USAGE_TEXTURE_BINDING,
                    source.getFormat(), width, height, 1, 1);
            textureView = device.createTextureView(texture);
            sampler = RenderSystem.getSamplerCache().getClampToEdge(FilterMode.LINEAR);
        }
        GpuTexture rawTexture() { return texture; }
        void capture(GpuTexture source) {
            RenderSystem.getDevice().createCommandEncoder().copyTextureToTexture(
                    source, texture, 0, 0, 0, 0, 0, width, height);
        }
    }

    private MenuGlass() {}
    static boolean render(GuiGraphics g, int x, int y, int right, int bottom) {
        var client = Minecraft.getInstance();
        if (client.level == null || failed) return false;
        var source = client.getMainRenderTarget().getColorTexture();
        if (source == null) return false;
        int w = source.getWidth(0), h = source.getHeight(0);
        if (snapshot == null || snapshot.width != w || snapshot.height != h) {
            if (snapshot != null) client.getTextureManager().release(ID);
            snapshot = new Snapshot(source);
            client.getTextureManager().register(ID, snapshot);
        }

        try { g.blurBeforeThisStratum(); }
        catch (IllegalStateException alreadyBlurred) { /* Another screen layer requested blur. */ }
        captureRequested = true;
        // Restore the sharp scene outside the menu after the vanilla blur pass.
        int sw = g.guiWidth(), sh = g.guiHeight();
        restore(g, 0, 0, sw, y, sw, sh);
        restore(g, 0, bottom, sw, sh, sw, sh);
        restore(g, 0, y, x, bottom, sw, sh);
        restore(g, right, y, sw, bottom, sw, sh);
        return true;
    }
    /** Draw only the HUD portion of the blurred frame. The world is restored on the GPU. */
    static boolean renderHud(GuiGraphics g, int x, int y, int right, int bottom) {
        var client = Minecraft.getInstance();
        if (client.level == null || failed) return false;
        var source = client.getMainRenderTarget().getColorTexture();
        if (source == null) return false;
        int w = source.getWidth(0), h = source.getHeight(0);
        if (snapshot == null || snapshot.width != w || snapshot.height != h) {
            if (snapshot != null) client.getTextureManager().release(ID);
            snapshot = new Snapshot(source);
            client.getTextureManager().register(ID, snapshot);
        }
        if (hudBlurred == null || hudBlurred.width != w || hudBlurred.height != h) {
            if (hudBlurred != null) client.getTextureManager().release(HUD_ID);
            hudBlurred = new Snapshot(source);
            client.getTextureManager().register(HUD_ID, hudBlurred);
        }
        try { g.blurBeforeThisStratum(); }
        catch (IllegalStateException alreadyBlurred) { return false; }
        hudCapture = true;
        captureRequested = true;
        int sw = g.guiWidth(), sh = g.guiHeight();
        g.enableScissor(x, y, right, bottom);
        g.blit(HUD_ID, 0, 0, sw, sh, 0f, 1f, 1f, 0f);
        g.disableScissor();
        return true;
    }
    private static void restore(GuiGraphics g, int x, int y, int r, int b, int w, int h) {
        if (r <= x || b <= y) return;
        g.enableScissor(x, y, r, b);
        g.blit(ID, 0, 0, w, h, 0f, 1f, 1f, 0f);
        g.disableScissor();
    }
    /** Called after pre-blur GUI draws. Uses a fixed radius independent of Minecraft's blur setting. */
    public static void processBlur(net.minecraft.client.renderer.GameRenderer renderer) {
        if (!captureRequested || snapshot == null) {
            renderer.processBlurEffect();
            return;
        }
        if (hudCapture) {
            hudCapture = false;
            captureRequested = false;
            var client = Minecraft.getInstance();
            var main = client.getMainRenderTarget().getColorTexture();
            snapshot.capture(main);
            try {
                var chain = client.getShaderManager().getPostChain(
                        Identifier.fromNamespaceAndPath("pvpanalytics", "menu_blur"),
                        net.minecraft.client.renderer.LevelTargetBundle.MAIN_TARGETS);
                if (chain == null) throw new IllegalStateException("Blur shader unavailable");
                if (pool == null) pool = new com.mojang.blaze3d.resource.CrossFrameResourcePool(3);
                chain.process(client.getMainRenderTarget(), pool);
                pool.endFrame();
                hudBlurred.capture(main);
            } catch (RuntimeException e) {
                failed = true;
                LOG.warn("HUD glass rendering unavailable", e);
                hudBlurred.capture(main);
            } finally {
                RenderSystem.getDevice().createCommandEncoder().copyTextureToTexture(
                        snapshot.rawTexture(), main, 0, 0, 0, 0, 0, snapshot.width, snapshot.height);
            }
            return;
        }
        captureRequested = false;
        var client = Minecraft.getInstance();
        try {
            snapshot.capture(client.getMainRenderTarget().getColorTexture());
            var chain = client.getShaderManager().getPostChain(
                    Identifier.fromNamespaceAndPath("pvpanalytics", "menu_blur"),
                    net.minecraft.client.renderer.LevelTargetBundle.MAIN_TARGETS);
            if (chain != null) {
                if (pool == null) pool = new com.mojang.blaze3d.resource.CrossFrameResourcePool(3);
                chain.process(client.getMainRenderTarget(), pool);
                pool.endFrame();
                return;
            }
            failed = true;
            LOG.warn("Menu blur shader unavailable; using Minecraft blur");
        } catch (RuntimeException e) {
            failed = true;
            LOG.warn("Menu glass rendering unavailable", e);
        }
        renderer.processBlurEffect();
    }
    static boolean unavailable() { return failed; }
    static void release() {
        captureRequested = false; hudCapture = false; failed = false;
        if (hudBlurred != null) { Minecraft.getInstance().getTextureManager().release(HUD_ID); hudBlurred = null; }
        if (pool != null) { pool.close(); pool = null; }
        if (snapshot != null) {
            Minecraft.getInstance().getTextureManager().release(ID);
            snapshot = null;
        }
    }
}





