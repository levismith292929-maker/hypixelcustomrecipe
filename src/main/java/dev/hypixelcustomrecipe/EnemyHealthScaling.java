package dev.hypixelcustomrecipe;

import net.minecraft.server.level.ServerLevel;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.item.ItemStack;

/**
 * Scales ordinary hostile mob health to the average progression of players
 * online when the mob spawns. The multiplier is applied once per mob.
 */
public final class EnemyHealthScaling {
    private static final double MAX_MULTIPLIER = 12.0D;

    private EnemyHealthScaling() {}

    public static void applyOnFirstTick(LivingEntity entity) {
        if (!(entity.level() instanceof ServerLevel level)
                || !(entity instanceof Mob mob)
                || mob.getType().getCategory() != MobCategory.MONSTER
                || isExcluded(entity)) return;

        AttributeInstance maxHealth = entity.getAttribute(Attributes.MAX_HEALTH);
        if (maxHealth == null) return;
        double multiplier = averagePlayerMultiplier(level);
        if (multiplier <= 1.001D) return;

        double originalMaximum = maxHealth.getBaseValue();
        if (originalMaximum <= 0.0D) return;
        double newMaximum = Math.min(2048.0D, originalMaximum * multiplier);
        maxHealth.setBaseValue(newMaximum);
        // Newly spawned vanilla mobs are at full health. Preserve their
        // current-health percentage if a mod spawned one partially damaged.
        float current = entity.getHealth();
        float scaledCurrent = (float) (current * (newMaximum / originalMaximum));
        entity.setHealth(Math.min((float) newMaximum, scaledCurrent));
    }

    private static boolean isExcluded(LivingEntity entity) {
        if (entity instanceof ServerPlayer
                || entity instanceof dev.hypixelcustomrecipe.entity.voidridden.VoidriddenZombie
                || entity instanceof dev.hypixelcustomrecipe.entity.voidridden.VoidriddenSkeleton
                || entity instanceof dev.hypixelcustomrecipe.entity.voidridden.VoidriddenEnderman
                || entity instanceof dev.hypixelcustomrecipe.entity.voidridden.VoidriddenSpider
                || entity instanceof dev.hypixelcustomrecipe.entity.voidridden.VoidriddenCreeper
                || entity instanceof dev.hypixelcustomrecipe.entity.voidridden.VoidriddenRavager
                || entity instanceof net.minecraft.world.entity.boss.wither.WitherBoss
                || entity instanceof net.minecraft.world.entity.boss.enderdragon.EnderDragon
                || entity instanceof net.minecraft.world.entity.monster.warden.Warden) return true;
        String id = net.minecraft.core.registries.BuiltInRegistries.ENTITY_TYPE
                .getKey(entity.getType()).getPath();
        return id.startsWith("voidridden_") || id.equals("maxor") || id.equals("storm")
                || id.equals("goldor") || id.equals("necron");
    }

    private static int armorSlotIndex(ItemStack stack) {
        if (stack == null || stack.isEmpty()) return -1;
        String path = BuiltInRegistries.ITEM.getKey(stack.getItem()).getPath();
        if (path.endsWith("_helmet")) return 0;
        if (path.endsWith("_chestplate")) return 1;
        if (path.endsWith("_leggings")) return 2;
        if (path.endsWith("_boots")) return 3;
        return -1;
    }

    private static double averagePlayerMultiplier(ServerLevel level) {
        var players = level.getServer().getPlayerList().getPlayers();
        if (players.isEmpty()) return 1.0D;
        double total = 0.0D;
        int count = 0;
        for (ServerPlayer player : players) {
            int[] bestArmorPieces = new int[4]; // helmet, chestplate, leggings, boots
            int bestWeapon = 0;
            for (int slot = 0; slot < player.getInventory().getContainerSize(); slot++) {
                ItemStack stack = player.getInventory().getItem(slot);
                int armorSlot = armorSlotIndex(stack);
                if (armorSlot >= 0) {
                    bestArmorPieces[armorSlot] = Math.max(bestArmorPieces[armorSlot],
                            ModArmorItems.getProgressionArmorScore(stack));
                }
                VanillaWeaponStats.WeaponStats weapon = VanillaWeaponStats.get(stack);
                bestWeapon = Math.max(bestWeapon, weapon.damage()
                        + weapon.strength() * 2 + weapon.critDamage() / 2);
            }
            EquipmentSlot[] armorSlots = {
                    EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET
            };
            for (int i = 0; i < armorSlots.length; i++) {
                bestArmorPieces[i] = Math.max(bestArmorPieces[i],
                        ModArmorItems.getProgressionArmorScore(player.getItemBySlot(armorSlots[i])));
            }
            int bestArmor = bestArmorPieces[0] + bestArmorPieces[1]
                    + bestArmorPieces[2] + bestArmorPieces[3];
            bestWeapon = Math.max(bestWeapon, VanillaWeaponStats.get(player.getOffhandItem()).damage()
                    + VanillaWeaponStats.get(player.getOffhandItem()).strength() * 2);
            double playerMultiplier = 1.0D + SkyblockPlayerState.get(player).level() * 0.015D
                    + bestWeapon / 700.0D + bestArmor / 4000.0D;
            total += Math.min(MAX_MULTIPLIER, Math.max(1.0D, playerMultiplier));
            count++;
        }
        return Math.min(MAX_MULTIPLIER, Math.max(1.0D, total / Math.max(1, count)));
    }
}
