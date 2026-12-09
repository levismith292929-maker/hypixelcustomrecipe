package dev.hypixelcustomrecipe;

import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.enchantment.Enchantment;
import net.minecraft.world.item.enchantment.EnchantmentHelper;
import net.minecraft.core.Holder;

/** Kill milestones and rare Slayer-material drops. */
public final class SlayerAccessoryHandler {
    private SlayerAccessoryHandler() {}

    public static void initialize() {}

    public static void onMobKill(ServerPlayer killer, LivingEntity defeated) {
        if (!(defeated instanceof Mob) || !(defeated.level() instanceof ServerLevel level)) return;
        String type = net.minecraft.core.registries.BuiltInRegistries.ENTITY_TYPE
                .getKey(defeated.getType()).getPath();

        if (isZombie(type)) {
            int kills = SkyblockPlayerState.get(killer).recordZombieKill();
            if (kills == 250) {
                give(killer, DatapackItems.ZOMBIE_RING);
                SkyblockAdvancements.award(killer, "items", "zombie_slayer_250");
            } else if (kills == 500) {
                give(killer, DatapackItems.ZOMBIE_RING_2);
                SkyblockAdvancements.award(killer, "items", "zombie_slayer_500");
            }
            if (killer.getRandom().nextFloat() < 0.05F) drop(level, defeated, DatapackItems.EXTRA_ROTTEN_FLESH);
        }

        if (isSpider(type)) {
            int kills = SkyblockPlayerState.get(killer).recordSpiderKill();
            if (kills == 250) {
                give(killer, DatapackItems.SPIDER_RING);
                SkyblockAdvancements.award(killer, "items", "spider_slayer_250");
            } else if (kills == 500) {
                give(killer, DatapackItems.SPIDER_RING_2);
                SkyblockAdvancements.award(killer, "items", "spider_slayer_500");
            }
            if (killer.getRandom().nextFloat() < 0.05F) drop(level, defeated, DatapackItems.WEAVER_SILK);
        }

        int looting = lootingLevel(killer);
        double redClawChance = 0.01D / (looting + 1.0D);
        if (killer.getRandom().nextDouble() < redClawChance) {
            drop(level, defeated, DatapackItems.RED_CLAW_TALISMAN);
        }
    }

    private static boolean isZombie(String type) {
        return java.util.Set.of("zombie", "husk", "drowned", "zombie_villager",
                "zombified_piglin", "zombie_horse").contains(type) || type.endsWith("_voidridden_zombie");
    }

    private static boolean isSpider(String type) {
        return type.equals("spider") || type.equals("cave_spider") || type.endsWith("_voidridden_spider");
    }

    private static int lootingLevel(ServerPlayer player) {
        var registry = player.registryAccess().lookupOrThrow(Registries.ENCHANTMENT);
        Holder<Enchantment> looting = registry.get(Identifier.withDefaultNamespace("looting")).orElse(null);
        return looting == null ? 0 : EnchantmentHelper.getItemEnchantmentLevel(looting, player.getMainHandItem());
    }

    private static void give(ServerPlayer player, net.minecraft.world.item.Item item) {
        ItemStack stack = new ItemStack(item);
        if (!player.getInventory().add(stack)) player.drop(stack, false);
    }

    private static void drop(ServerLevel level, LivingEntity entity, net.minecraft.world.item.Item item) {
        ItemEntity drop = new ItemEntity(level, entity.getX(), entity.getY() + 0.5D,
                entity.getZ(), new ItemStack(item));
        drop.setDefaultPickUpDelay();
        level.addFreshEntity(drop);
    }
}
