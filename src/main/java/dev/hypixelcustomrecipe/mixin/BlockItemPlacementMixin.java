package dev.hypixelcustomrecipe.mixin;

import dev.hypixelcustomrecipe.PlayerPlacedBlockData;
import dev.hypixelcustomrecipe.BossArena;
import dev.hypixelcustomrecipe.EasyBossAltarBlock;
import dev.hypixelcustomrecipe.EasyBossEncounter;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.context.BlockPlaceContext;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Marks successful block placements made by players. */
@Mixin(BlockItem.class)
public abstract class BlockItemPlacementMixin {
    @Inject(method = "place", at = @At("HEAD"), cancellable = true)
    private void hypixelcustomrecipe$restrictWitherArenaBuilding(
            BlockPlaceContext context,
            CallbackInfoReturnable<InteractionResult> cir
    ) {
        // Sacks use a player-head Polymer fallback for their appearance. Reject
        // placement on both client and server so there is no one-tick ghost block.
        String heldName = context.getItemInHand().get(net.minecraft.core.component.DataComponents.CUSTOM_NAME) == null
                ? "" : context.getItemInHand().get(net.minecraft.core.component.DataComponents.CUSTOM_NAME).getString();
        if (heldName.equals("Mining Sack") || heldName.equals("Combat Sack") || heldName.equals("Farming Sack")) {
            cir.setReturnValue(InteractionResult.FAIL);
            return;
        }
        if (context.getPlayer() instanceof ServerPlayer player
                && context.getLevel() instanceof ServerLevel
                && !BossArena.canPlaceBlock(player, context.getClickedPos())) {
            player.sendSystemMessage(net.minecraft.network.chat.Component.literal(
                    "Building is disabled inside the Wither Trial arena!"));
            cir.setReturnValue(InteractionResult.FAIL);
        }
    }

    @Inject(method = "place", at = @At("RETURN"))
    private void hypixelcustomrecipe$recordPlayerPlacement(
            BlockPlaceContext context,
            CallbackInfoReturnable<InteractionResult> cir
    ) {
        if (!cir.getReturnValue().consumesAction()) return;
        if (!(context.getLevel() instanceof ServerLevel level)) return;
        if (!(context.getPlayer() instanceof ServerPlayer player)) return;
        if (level.getBlockState(context.getClickedPos()).is(EasyBossAltarBlock.BLOCK)) {
            EasyBossEncounter.altarPlaced(player, level, context.getClickedPos());
            return;
        }
        PlayerPlacedBlockData.get(level).add(level, context.getClickedPos());
    }
}
