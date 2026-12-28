package dev.pvpanalytics.mixin;

import dev.pvpanalytics.gui.MenuGlass;
import net.minecraft.client.gui.render.GuiRenderer;
import net.minecraft.client.renderer.GameRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

@Mixin(GuiRenderer.class)
public class GuiRendererMixin {
    @Redirect(method = "draw", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/renderer/GameRenderer;processBlurEffect()V"))
    private void pvpanalytics$menuBlur(GameRenderer renderer) {
        MenuGlass.processBlur(renderer);
    }
}
