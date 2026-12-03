package dev.hypixelcustomrecipe.mixin;

import dev.hypixelcustomrecipe.HolyWarHandler;
import dev.hypixelcustomrecipe.ModArmorItems;
import dev.hypixelcustomrecipe.SkyblockPlayerState;
import net.minecraft.network.chat.Component;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.core.registries.BuiltInRegistries;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(DamageSource.class)
public abstract class DamageSourceMixin {
    @Inject(method = "getLocalizedDeathMessage", at = @At("HEAD"), cancellable = true)
    private void hypixelcustomrecipe$customPlayerDeathMessages(
            LivingEntity victim, CallbackInfoReturnable<Component> cir) {
        DamageSource source = (DamageSource) (Object) this;
        if (!(victim instanceof net.minecraft.server.level.ServerPlayer)
                || !(source.getEntity() instanceof LivingEntity attacker)) return;

        String victimName = victim.getDisplayName().getString();
        String enemyName = attacker.getDisplayName().getString();
        ItemStack weapon = attacker.getMainHandItem();
        if (weapon.isEmpty()) weapon = attacker.getOffhandItem();
        String itemId = BuiltInRegistries.ITEM.getKey(weapon.getItem()).getPath();

        if (HolyWarHandler.isHolyEnemy(attacker)) {
            cir.setReturnValue(Component.literal(victimName + "'s head was chopped off by " + enemyName));
            return;
        }
        if (itemId.equals("aotd")) {
            cir.setReturnValue(Component.literal(victimName + " was burnt to a crisp by " + enemyName + "'s Dragon Breath"));
            return;
        }
        if (itemId.equals("hyperion")) {
            cir.setReturnValue(Component.literal(victimName + " had their mind blown by " + enemyName + "'s Hyperion"));
            return;
        }
        if (itemId.equals("soul_blade")) {
            cir.setReturnValue(Component.literal(victimName + "'s soul was ripped from their vessel by " + enemyName));
            return;
        }
        if (itemId.equals("necrons_scythe")) {
            cir.setReturnValue(Component.literal(victimName + "'s life force was forcibly taken by " + enemyName));
            return;
        }
        if (itemId.equals("dark_claymore") && attacker instanceof net.minecraft.server.level.ServerPlayer player
                && SkyblockPlayerState.get(player).activePet() == SkyblockPlayerState.Pet.GOLDOR) {
            cir.setReturnValue(Component.literal(victimName + " was crushed by " + enemyName + "'s goldor pet"));
            return;
        }
        if (ModArmorItems.isWearingFullDarkRoaringSet(attacker)
                && attacker instanceof net.minecraft.server.level.ServerPlayer) {
            cir.setReturnValue(Component.literal(victimName + " was erased from this world by " + enemyName));
            return;
        }
        if (ModArmorItems.isWearingFullRoaringSet(attacker)) {
            cir.setReturnValue(Component.literal(victimName + " was killed by the darkness of " + enemyName));
            return;
        }
        // Custom slicing text is reserved for modded weapons; vanilla weapons
        // keep Minecraft's normal localized death messages.
        if (!"minecraft".equals(BuiltInRegistries.ITEM.getKey(weapon.getItem()).getNamespace())
                && (itemId.contains("sword") || itemId.contains("katana")
                || itemId.contains("dagger") || itemId.contains("claymore")
                || itemId.contains("blade"))) {
            cir.setReturnValue(Component.literal(victimName + " was sliced by " + enemyName));
        }
    }
}
