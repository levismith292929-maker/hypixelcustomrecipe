package dev.hypixelcustomrecipe.mixin;

import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.AreaEffectCloud;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(net.minecraft.world.item.BottleItem.class)
public abstract class VoidriddenDragonBreathBottleMixin {
    private static final String VOID_BREATH_MARKER = "hypixel_voidridden_dragon_breath";

    @Inject(method = "use", at = @At("HEAD"), cancellable = true)
    private void hypixelcustomrecipe$collectVoidriddenBreath(
            Level level,
            Player player,
            InteractionHand hand,
            CallbackInfoReturnable<InteractionResult> cir
    ) {
        ItemStack bottle = player.getItemInHand(hand);
        if (!bottle.is(Items.GLASS_BOTTLE)) {
            return;
        }

        AreaEffectCloud cloud = level.getEntitiesOfClass(
                AreaEffectCloud.class,
                player.getBoundingBox().inflate(2.0D),
                candidate -> candidate.hasCustomName()
                        && candidate.getCustomName().getString().equals(VOID_BREATH_MARKER)
                        && candidate.getRadius() > 0.0F
        ).stream().findFirst().orElse(null);

        if (cloud == null) {
            return;
        }

        if (!level.isClientSide()) {
            cloud.discard();
            ItemStack dragonBreath = new ItemStack(Items.DRAGON_BREATH);

            // Replace a single bottle directly in-hand. For stacked bottles,
            // consume one and insert the filled bottle as a separate item.
            if (player.getAbilities().instabuild) {
                if (!player.getInventory().add(dragonBreath)) {
                    player.drop(dragonBreath, false);
                }
            } else if (bottle.getCount() == 1) {
                player.setItemInHand(hand, dragonBreath);
            } else {
                bottle.shrink(1);
                if (!player.getInventory().add(dragonBreath)) {
                    player.drop(dragonBreath, false);
                }
            }

            player.containerMenu.broadcastChanges();
            if (level instanceof ServerLevel serverLevel) {
                serverLevel.playSound(null, player.blockPosition(), SoundEvents.BOTTLE_FILL_DRAGONBREATH, player.getSoundSource(), 1.0F, 1.0F);
            }
        }

        cir.setReturnValue(InteractionResult.SUCCESS);
    }
}
