package dev.hypixelcustomrecipe;

import com.mojang.serialization.Codec;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;
import net.minecraft.resources.Identifier;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.boss.wither.WitherBoss;
import net.minecraft.world.entity.boss.enderdragon.EnderDragon;
import net.minecraft.world.entity.monster.warden.Warden;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.level.saveddata.SavedDataType;

import java.util.ArrayList;
import java.util.List;

/**
 * World-wide enemy progression. Player damage is sampled every ten seconds,
 * persisted in the Overworld, and deliberately decays at only 1/25 of its
 * increase rate. Mob health is fixed when each mob first spawns.
 */
public final class EnemyHealthScaling {
    private static final int REFRESH_TICKS = 200;
    private static final double TWIN_THRESHOLD = 750.0D;
    private static volatile double cachedWorldDamage;
    private static boolean initialized;

    private EnemyHealthScaling() {}

    public static void initialize() {
        ServerTickEvents.END_SERVER_TICK.register(server -> {
            if (server.getTickCount() % REFRESH_TICKS == 0) refreshWorldDamage(server);
        });
    }

    private static void refreshWorldDamage(MinecraftServer server) {
        List<ServerPlayer> players = server.getPlayerList().getPlayers();
        if (players.isEmpty()) return;
        double total = 0.0D;
        for (ServerPlayer player : players) total += effectiveDamage(player);
        double measuredAverage = total / players.size();

        WorldProgression data = WorldProgression.get(server.overworld());
        if (!data.initialized) {
            data.progression = measuredAverage;
            data.lastMeasured = measuredAverage;
            data.initialized = true;
            data.setDirty();
        } else {
            double change = measuredAverage - data.lastMeasured;
            if (change > 0.0D) data.progression += change;
            else if (change < 0.0D) data.progression += change / 25.0D;
            data.progression = Math.max(0.0D, data.progression);
            data.lastMeasured = measuredAverage;
            data.setDirty();
        }
        cachedWorldDamage = data.progression;
        initialized = true;
    }

    /** Uses the same full stat snapshot as combat, including armor, accessories,
     * gemstones, player/category levels, pets and active buffs. */
    private static double effectiveDamage(ServerPlayer player) {
        SkyblockPlayerState state = SkyblockPlayerState.get(player);
        SkyblockStats stats = VengenceHandler.applyActiveBuff(player, state.stats());

        double melee = stats.calculateWeaponDamage(false)
                * state.activePet().damageMultiplier()
                * AccessoryBag.damageBonusMultiplier(player);
        int critChance = Math.max(0, Math.min(100, stats.critChance()));
        melee *= 1.0D + (critChance / 100.0D) * (stats.criticalMultiplier() - 1.0D);

        double ability = SkyblockAbilityHandler.estimateHighestAbilityDamage(player);
        return Math.max(0.0D, Math.max(melee, ability));
    }

    public static double getWorldAverageDamage(ServerLevel level) {
        if (!initialized) {
            WorldProgression data = WorldProgression.get(level.getServer().overworld());
            cachedWorldDamage = data.progression;
            initialized = true;
        }
        return cachedWorldDamage;
    }

    public static boolean twinsUnlocked(ServerLevel level) {
        return getWorldAverageDamage(level) >= TWIN_THRESHOLD;
    }

    public static void applyOnFirstTick(LivingEntity entity) {
        if (!(entity.level() instanceof ServerLevel level)
                || !(entity instanceof Mob mob)
                || mob.getType().getCategory() != MobCategory.MONSTER
                || isExcluded(entity)) return;

        double damage = getWorldAverageDamage(level);
        if (damage <= 0.0D) return;

        AttributeInstance maxHealth = entity.getAttribute(Attributes.MAX_HEALTH);
        if (maxHealth == null) return;
        double originalMaximum = maxHealth.getBaseValue();
        if (originalMaximum <= 0.0D) return;

        double targetHealth = desiredHealth(entity, originalMaximum, damage, level);
        if (targetHealth <= originalMaximum) return;

        maxHealth.setBaseValue(Math.min(1.0E9D, targetHealth));
        float current = entity.getHealth();
        double scaledCurrent = current * (targetHealth / originalMaximum);
        entity.setHealth((float) Math.min(targetHealth, scaledCurrent));
    }

    private static double desiredHealth(LivingEntity entity, double baseHealth,
                                        double damage, ServerLevel level) {
        if (entity instanceof Warden) return Math.max(baseHealth, damage * 10.0D);
        if (entity instanceof WitherBoss) return Math.max(baseHealth, damage * 15.0D);
        if (entity instanceof EnderDragon) return Math.max(baseHealth, damage * 25.0D);

        String id = BuiltInRegistries.ENTITY_TYPE.getKey(entity.getType()).getPath();
        if (isCommonMob(id)) {
            // Around 35 damage, ordinary mobs land near 40 HP (usually 1-2 hits).
            double hits = 1.15D + Math.max(0.0D, damage - 250.0D) / 500.0D;
            return Math.max(baseHealth, damage * hits);
        }

        if (level.dimension().equals(Level.NETHER)) {
            // Nether enemies become increasingly durable once players reach
            // the hundreds of damage, rather than remaining common-mob fodder.
            double hits = 2.0D + Math.max(0.0D, damage - 100.0D) / 100.0D;
            return Math.max(baseHealth, damage * hits);
        }

        if (isToughMob(id)) {
            double hits = 2.0D + Math.max(0.0D, damage - 50.0D) / 100.0D;
            return Math.max(baseHealth, damage * hits);
        }

        // Other hostile families scale between ordinary and elite mobs.
        double hits = 1.5D + Math.max(0.0D, damage - 100.0D) / 200.0D;
        return Math.max(baseHealth, damage * hits);
    }

    private static boolean isCommonMob(String id) {
        return switch (id) {
            case "zombie", "skeleton", "spider", "creeper", "stray", "husk",
                    "drowned", "cave_spider", "silverfish", "endermite",
                    "witch", "pillager", "phantom" -> true;
            default -> false;
        };
    }

    private static boolean isToughMob(String id) {
        return switch (id) {
            case "ravager", "vex", "evoker", "vindicator", "illusioner",
                    "shulker", "elder_guardian", "guardian", "piglin_brute",
                    "hoglin", "zoglin", "wither_skeleton", "blaze",
                    "ghast", "magma_cube", "breeze", "bogged" -> true;
            default -> false;
        };
    }

    private static void spawnTwin(ServerLevel level, Mob original, ServerPlayer summoner) {\n        EntityType<?> type = original.getType();\n        if (type.getCategory() != MobCategory.MONSTER || isBossOrCustom(original)) return;\n        @SuppressWarnings("unchecked") EntityType<? extends Mob> mobType = (EntityType<? extends Mob>) type;\n        Mob twin = mobType.create(level, EntitySpawnReason.MOB_SUMMONED);\n        if (twin == null) return;\n        Vec3 position;\n        if (summoner != null) {\n            position = summoner.position().add(summoner.getLookAngle().normalize().scale(3.0D));\n        } else {\n            position = original.position().add(1.5D, 0.0D, 0.0D);\n        }\n        twin.snapTo(position.x, position.y, position.z, original.getYRot(), original.getXRot());\n        twin.addTag("hypixel_twin_variant");\n        twin.setCustomName(Component.literal("Twin ").append(original.getDisplayName()));\n        twin.setCustomNameVisible(true);\n        twin.setPersistenceRequired();\n        twin.setSilent(original.isSilent());\n        twin.setNoAi(original.isNoAi());\n        for (EquipmentSlot slot : EquipmentSlot.values()) {\n            twin.setItemSlot(slot, original.getItemBySlot(slot).copy());\n        }\n        AttributeInstance twinHealth = twin.getAttribute(Attributes.MAX_HEALTH);\n        if (twinHealth != null) {\n            double base = original.getAttribute(Attributes.MAX_HEALTH) == null\n                    ? original.getMaxHealth() : original.getAttribute(Attributes.MAX_HEALTH).getBaseValue();\n            twinHealth.setBaseValue(Math.max(1.0D, Math.min(1.0E9D, base * 100.0D)));\n            twin.setHealth((float) twinHealth.getBaseValue());\n        }\n        AttributeInstance scale = twin.getAttribute(Attributes.SCALE);\n        if (scale != null) scale.setBaseValue(1.5D);\n        level.addFreshEntity(twin);\n    }\n\n    private static boolean isBossOrCustom(LivingEntity entity) {\n        if (entity instanceof WitherBoss || entity instanceof EnderDragon || entity instanceof Warden\n                || entity instanceof dev.hypixelcustomrecipe.entity.voidridden.VoidriddenZombie\n                || entity instanceof dev.hypixelcustomrecipe.entity.voidridden.VoidriddenSkeleton\n                || entity instanceof dev.hypixelcustomrecipe.entity.voidridden.VoidriddenEnderman\n                || entity instanceof dev.hypixelcustomrecipe.entity.voidridden.VoidriddenSpider\n                || entity instanceof dev.hypixelcustomrecipe.entity.voidridden.VoidriddenCreeper\n                || entity instanceof dev.hypixelcustomrecipe.entity.voidridden.VoidriddenRavager) return true;\n        String id = BuiltInRegistries.ENTITY_TYPE.getKey(entity.getType()).getPath();\n        return id.startsWith("voidridden_") || id.equals("maxor") || id.equals("storm")\n                || id.equals("goldor") || id.equals("necron");\n    }\n\n    public static boolean summonTwin(ServerPlayer player, String entityId) {\n        Identifier id = Identifier.tryParse(entityId);\n        if (id == null) return false;\n        EntityType<?> raw = BuiltInRegistries.ENTITY_TYPE.get(id);\n        if (raw == null || raw == EntityType.PLAYER || raw.getCategory() != MobCategory.MONSTER) return false;\n        if (id.getNamespace().equals(HypixelCustomRecipe.MOD_ID)\n                && (id.getPath().startsWith("voidridden_") || id.getPath().equals("maxor")\n                || id.getPath().equals("storm") || id.getPath().equals("goldor") || id.getPath().equals("necron"))) return false;\n        Mob sample = raw.create((ServerLevel) player.level(), EntitySpawnReason.MOB_SUMMONED);\n        if (sample == null || isBossOrCustom(sample)) return false;\n        spawnTwin((ServerLevel) player.level(), sample, player);\n        sample.discard();\n        return true;\n    }\n\n    private static boolean isExcluded(LivingEntity entity) {
        if (entity instanceof ServerPlayer
                || entity instanceof dev.hypixelcustomrecipe.entity.voidridden.VoidriddenZombie
                || entity instanceof dev.hypixelcustomrecipe.entity.voidridden.VoidriddenSkeleton
                || entity instanceof dev.hypixelcustomrecipe.entity.voidridden.VoidriddenEnderman
                || entity instanceof dev.hypixelcustomrecipe.entity.voidridden.VoidriddenSpider
                || entity instanceof dev.hypixelcustomrecipe.entity.voidridden.VoidriddenCreeper
                || entity instanceof dev.hypixelcustomrecipe.entity.voidridden.VoidriddenRavager
                || entity instanceof WitherBoss || entity instanceof EnderDragon
                || entity instanceof Warden || entity.getTags().contains("hypixel_twin_variant")) return true;
        String id = BuiltInRegistries.ENTITY_TYPE.getKey(entity.getType()).getPath();
        return id.startsWith("voidridden_") || id.startsWith("twin_")
                || id.equals("maxor") || id.equals("storm")
                || id.equals("goldor") || id.equals("necron");
    }

    private static final class WorldProgression extends SavedData {
        private static final Codec<WorldProgression> CODEC = Codec.DOUBLE.listOf().xmap(
                values -> new WorldProgression(
                        values.size() > 0 ? values.get(0) : 0.0D,
                        values.size() > 1 ? values.get(1) : 0.0D,
                        values.size() > 2 && values.get(2) > 0.0D),
                data -> List.of(data.progression, data.lastMeasured, data.initialized ? 1.0D : 0.0D));
        private static final SavedDataType<WorldProgression> TYPE = new SavedDataType<>(
                Identifier.fromNamespaceAndPath(HypixelCustomRecipe.MOD_ID, "enemy_world_progression"),
                WorldProgression::new, CODEC, null);

        private double progression;
        private double lastMeasured;
        private boolean initialized;

        private WorldProgression() {}
        private WorldProgression(double progression, double lastMeasured, boolean initialized) {
            this.progression = Math.max(0.0D, progression);
            this.lastMeasured = Math.max(0.0D, lastMeasured);
            this.initialized = initialized;
        }
        private static WorldProgression get(ServerLevel overworld) {
            return overworld.getDataStorage().computeIfAbsent(TYPE);
        }
    }
}
