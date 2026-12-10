package dev.hypixelcustomrecipe.mixin;

import dev.hypixelcustomrecipe.SkyblockAbilityHandler;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.ServerGamePacketListenerImpl;
import net.minecraft.network.protocol.game.ServerboundUseItemPacket;
import net.minecraft.network.protocol.game.ServerboundChatPacket;
import net.minecraft.network.protocol.game.ServerboundChatCommandPacket;
import dev.hypixelcustomrecipe.SkyblockPlayerState;
import net.minecraft.world.InteractionHand;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Handles empty-hand right-clicks, which may bypass Fabric's item-use callback. */
@Mixin(ServerGamePacketListenerImpl.class)
public abstract class ServerGamePacketListenerMixin {
    @Shadow public ServerPlayer player;

    @Inject(method = "handleChat", at = @At("HEAD"))
    private void hypixelcustomrecipe$resetMafiaOnChat(ServerboundChatPacket packet, CallbackInfo ci) {
        SkyblockPlayerState.get(player).resetMafiaBazaarStreak();
    }

    @Inject(method = "handleChatCommand", at = @At("HEAD"))
    private void hypixelcustomrecipe$resetMafiaOnOtherCommands(ServerboundChatCommandPacket packet, CallbackInfo ci) {
        String command = packet.command();
        if (!command.matches("bazaar amount 1") && !command.matches("bazaar price [0-9]+")) {
            SkyblockPlayerState.get(player).resetMafiaBazaarStreak();
        }
    }

    @Inject(method = "handleUseItem", at = @At("HEAD"), cancellable = true)
    private void hypixelcustomrecipe$handleEmptyHandDash(ServerboundUseItemPacket packet, CallbackInfo ci) {
        if (packet.getHand() != InteractionHand.MAIN_HAND) return;
        if (player.getMainHandItem().isEmpty() && SkyblockAbilityHandler.tryDashWithEmptyHand(player)) {
            ci.cancel();
        }
    }
}
