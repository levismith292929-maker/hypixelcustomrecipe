package dev.hypixelcustomrecipe.mixin;

import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.AreaEffectCloud;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.BottleItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameEvent;
import net.minecraft.world.level.Level;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(BottleItem.class)
public abstract class VoidriddenDragonBreathBottleMixin {
    private static final String VOID_BREATH_TAG = "hypixel_voidridden_dragon_breath";

    @Inject(method = "use", at = @At("HEAD"), cancellable = true)
    private void hypixelcustomrecipe$collectVoidriddenBreath(
            Level level,
            Player player,
            InteractionHand hand,
            CallbackInfoReturnable<InteractionResultHolder<ItemStack>> cir
    ) {
        ItemStack bottle = player.getItemInHand(hand);
        if (!bottle.is(Items.GLASS_BOTTLE)) {
            return;
        }

        AreaEffectCloud cloud = level.getEntitiesOfClass(
                AreaEffectCloud.class,
                player.getBoundingBox().inflate(2.0D),
                candidate -> candidate.getTags().contains(VOID_BREATH_TAG) && candidate.getRadius() > 0.0F
        ).stream().findFirst().orElse(null);

        if (cloud == null) {
            return;
        }

        if (!level.isClientSide()) {
            cloud.setRadius(Math.max(0.0F, cloud.getRadius() - 0.5F));
            if (cloud.getRadius() <= 0.0F) {
                cloud.discard();
            }

            if (!player.getAbilities().instabuild) {
                bottle.shrink(1);
            }

            ItemStack dragonBreath = new ItemStack(Items.DRAGON_BREATH);
            if (bottle.isEmpty()) {
                player.setItemInHand(hand, dragonBreath);
            } else if (!player.getInventory().add(dragonBreath)) {
                player.drop(dragonBreath, false);
            }

            if (level instanceof ServerLevel serverLevel) {
                serverLevel.playSound(null, player.blockPosition(), SoundEvents.BOTTLE_FILL_DRAGONBREATH, player.getSoundSource(), 1.0F, 1.0F);
                serverLevel.gameEvent(player, GameEvent.FLUID_PICKUP, player.position());
            }
        }

        cir.setReturnValue(InteractionResultHolder.sidedSuccess(player.getItemInHand(hand), level.isClientSide()));
    }
}
