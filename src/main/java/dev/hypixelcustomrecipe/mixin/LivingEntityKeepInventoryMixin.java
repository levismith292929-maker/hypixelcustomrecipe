package dev.hypixelcustomrecipe.mixin;

import dev.hypixelcustomrecipe.SkyblockPlayerState;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.player.Player;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Suppresses the actual player-inventory drop path for the personal Keep Inventory toggle. */
@Mixin(Player.class)
public abstract class LivingEntityKeepInventoryMixin {
    @Inject(method = "dropInventory", at = @At("HEAD"), cancellable = true)
    private void hypixelcustomrecipe$keepPlayerInventory(ServerLevel level, CallbackInfo ci) {
        if ((Object) this instanceof ServerPlayer player
                && SkyblockPlayerState.get(player).keepInventoryEnabled()) {
            ci.cancel();
        }
    }
}
