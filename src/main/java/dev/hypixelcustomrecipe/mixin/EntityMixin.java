package dev.hypixelcustomrecipe.mixin;

import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Prevent short-lived visual helper entities from being written to chunk saves. */
@Mixin(Entity.class)
public abstract class EntityMixin {
    @Inject(method = "shouldBeSaved", at = @At("HEAD"), cancellable = true)
    private void hypixelcustomrecipe$skipTransientDisplaySave(CallbackInfoReturnable<Boolean> cir) {
        Entity entity = (Entity) (Object) this;
        if (entity.getTags().contains("hypixel_transient_display")
                || entity.getTags().contains("hypixel_pet_display")) {
            cir.setReturnValue(false);
        }
    }
}
