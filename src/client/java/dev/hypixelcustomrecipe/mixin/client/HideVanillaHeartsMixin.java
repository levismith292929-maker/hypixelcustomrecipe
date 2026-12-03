package dev.hypixelcustomrecipe.mixin.client;

import net.minecraft.client.gui.Hud;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Removes vanilla hearts while leaving the player's actual health untouched. */
@Mixin(Hud.class)
public abstract class HideVanillaHeartsMixin {
    @Inject(method = "extractHearts", at = @At("HEAD"), cancellable = true)
    private void hypixelcustomrecipe$hideVanillaHearts(CallbackInfo ci) {
        ci.cancel();
    }
}
