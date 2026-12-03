package dev.hypixelcustomrecipe.mixin.client;

import net.minecraft.client.gui.Gui;
import net.minecraft.client.gui.GuiGraphics;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Removes the vanilla heart HUD; custom SkyBlock health displays remain untouched. */
@Mixin(Gui.class)
public abstract class HideVanillaHeartsMixin {
    @Inject(method = "renderHealth", at = @At("HEAD"), cancellable = true)
    private void hypixelcustomrecipe$hideVanillaHearts(GuiGraphics graphics, CallbackInfo ci) {
        ci.cancel();
    }
}
