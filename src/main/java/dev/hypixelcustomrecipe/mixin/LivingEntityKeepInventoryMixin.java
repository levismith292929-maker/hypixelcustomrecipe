package dev.hypixelcustomrecipe.mixin;

import dev.hypixelcustomrecipe.SkyblockPlayerState;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Suppresses inventory drops only for players who enabled their personal toggle. */
@Mixin(LivingEntity.class)
public abstract class LivingEntityKeepInventoryMixin {
    @Inject(method = "dropAllDeathLoot", at = @At("HEAD"), cancellable = true)
    private void hypixelcustomrecipe$keepPlayerInventory(ServerLevel level, DamageSource source, CallbackInfo ci) {
        if ((Object) this instanceof ServerPlayer player
                && SkyblockPlayerState.get(player).keepInventoryEnabled()) {
            ci.cancel();
        }
    }
}
