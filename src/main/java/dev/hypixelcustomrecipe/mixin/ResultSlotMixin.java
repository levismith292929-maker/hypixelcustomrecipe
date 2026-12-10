package dev.hypixelcustomrecipe.mixin;

import dev.hypixelcustomrecipe.BulkDiamondCrafting;
import dev.hypixelcustomrecipe.SkyblockAdvancements;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.inventory.ResultSlot;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ResultSlot.class)
public abstract class ResultSlotMixin {
    @Inject(method = "onTake", at = @At("HEAD"))
    private void hypixelcustomrecipe$consumeBulkDiamondIngredients(Player player, ItemStack stack, CallbackInfo ci) {
        if (player instanceof ServerPlayer serverPlayer
                && BuiltInRegistries.ITEM.getKey(stack.getItem()).equals(
                        Identifier.fromNamespaceAndPath("hypixel", "compact_deepslate_emerald_ore"))) {
            SkyblockAdvancements.award(serverPlayer, "items", "rarest_block");
        }
        if (BulkDiamondCrafting.isBulkOutput(stack.getItem())) {
            var resultSlot = (ResultSlotAccessor) this;
            BulkDiamondCrafting.consumeExtra(resultSlot.hypixelcustomrecipe$getCraftSlots(), stack.getItem());
        }
    }
}
