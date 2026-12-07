package dev.hypixelcustomrecipe.entity.voidridden;

import dev.hypixelcustomrecipe.HypixelCustomRecipe;
import dev.hypixelcustomrecipe.ModItems;
import dev.hypixelcustomrecipe.NecronEncounter;
import net.fabricmc.fabric.api.object.builder.v1.entity.FabricDefaultAttributeRegistry;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerEntityEvents;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.monster.Creeper;
import net.minecraft.world.entity.monster.Ravager;
import net.minecraft.world.entity.monster.EnderMan;
import net.minecraft.world.entity.monster.skeleton.Skeleton;
import net.minecraft.world.entity.monster.spider.Spider;
import net.minecraft.world.entity.monster.zombie.Zombie;
import net.minecraft.server.level.ServerLevel;
import net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;

public final class VoidriddenMobs {
    public static final double ZOMBIE_HEALTH = 13_000.0D;
    public static final double SKELETON_HEALTH = 17_000.0D;
    public static final double ENDERMAN_HEALTH = 200_000.0D;
    public static final double SPIDER_HEALTH = 8_000.0D;
    public static final double CREEPER_HEALTH = 6_000.0D;
    public static final double RAVAGER_HEALTH = 1_000_000.0D;

    /** Returns the intended fixed maximum for a Voidridden mob, or -1 for other entities. */
    public static double configuredMaxHealth(LivingEntity entity) {
        if (entity instanceof VoidriddenZombie) return ZOMBIE_HEALTH;
        if (entity instanceof VoidriddenSkeleton) return SKELETON_HEALTH;
        if (entity instanceof VoidriddenEnderman) return ENDERMAN_HEALTH;
        if (entity instanceof VoidriddenSpider) return SPIDER_HEALTH;
        if (entity instanceof VoidriddenCreeper) return CREEPER_HEALTH;
        if (entity instanceof VoidriddenRavager) return RAVAGER_HEALTH;
        return -1.0D;
    }
    public static final EntityType<VoidriddenZombie> VOIDRIDDEN_ZOMBIE = register(
            "voidridden_zombie",
            EntityType.Builder.of(VoidriddenZombie::new, MobCategory.MONSTER).sized(0.6F, 1.95F)
    );
    public static final EntityType<VoidriddenSkeleton> VOIDRIDDEN_SKELETON = register(
            "voidridden_skeleton",
            EntityType.Builder.of(VoidriddenSkeleton::new, MobCategory.MONSTER).sized(0.6F, 1.99F)
    );
    public static final EntityType<VoidriddenEnderman> VOIDRIDDEN_ENDERMAN = register(
            "voidridden_enderman",
            EntityType.Builder.of(VoidriddenEnderman::new, MobCategory.MONSTER).sized(0.6F, 2.9F)
    );
    public static final EntityType<VoidriddenSpider> VOIDRIDDEN_SPIDER = register(
            "voidridden_spider",
            EntityType.Builder.of(VoidriddenSpider::new, MobCategory.MONSTER).sized(1.4F, 0.9F)
    );
    public static final EntityType<VoidriddenCreeper> VOIDRIDDEN_CREEPER = register(
            "voidridden_creeper",
            EntityType.Builder.of(VoidriddenCreeper::new, MobCategory.MONSTER).sized(0.6F, 1.7F)
    );
    public static final EntityType<VoidriddenRavager> VOIDRIDDEN_RAVAGER = register(
            "voidridden_ravager",
            EntityType.Builder.of(VoidriddenRavager::new, MobCategory.MONSTER).sized(1.95F, 2.2F)
    );
    public static final EntityType<VoidballEntity> VOIDBALL = register(
            "voidball",
            EntityType.Builder.of(VoidballEntity::new, MobCategory.MISC)
                    .sized(0.25F, 0.25F).clientTrackingRange(4).updateInterval(10)
    );

    private VoidriddenMobs() {
    }

    private static <T extends Entity> EntityType<T> register(String name, EntityType.Builder<T> builder) {
        ResourceKey<EntityType<?>> key = ResourceKey.create(
                Registries.ENTITY_TYPE,
                Identifier.fromNamespaceAndPath("hypixel", name)
        );
        return Registry.register(BuiltInRegistries.ENTITY_TYPE, key, builder.build(key));
    }

    public static void initialize() {
        // Vanilla base health: zombie 20, skeleton 20, enderman 40, spider 16, creeper 20.
        // Keep Enderman at 5,000x while applying the requested per-mob multipliers.
        FabricDefaultAttributeRegistry.register(
                VOIDRIDDEN_ZOMBIE, Zombie.createAttributes().add(Attributes.MAX_HEALTH, ZOMBIE_HEALTH)
        );
        FabricDefaultAttributeRegistry.register(
                VOIDRIDDEN_SKELETON, Skeleton.createAttributes().add(Attributes.MAX_HEALTH, SKELETON_HEALTH)
        );
        FabricDefaultAttributeRegistry.register(
                VOIDRIDDEN_ENDERMAN, EnderMan.createAttributes().add(Attributes.MAX_HEALTH, ENDERMAN_HEALTH)
        );
        FabricDefaultAttributeRegistry.register(
                VOIDRIDDEN_SPIDER, Spider.createAttributes().add(Attributes.MAX_HEALTH, SPIDER_HEALTH)
        );
        FabricDefaultAttributeRegistry.register(
                VOIDRIDDEN_CREEPER, Creeper.createAttributes().add(Attributes.MAX_HEALTH, CREEPER_HEALTH)
        );
        FabricDefaultAttributeRegistry.register(
                VOIDRIDDEN_RAVAGER, Ravager.createAttributes().add(Attributes.MAX_HEALTH, RAVAGER_HEALTH)
        );

        ServerLivingEntityEvents.AFTER_DEATH.register((entity, damageSource) -> {
            EntityType<?> type = entity.getType();
            if (type == VOIDRIDDEN_ZOMBIE || type == VOIDRIDDEN_SKELETON
                    || type == VOIDRIDDEN_ENDERMAN || type == VOIDRIDDEN_SPIDER
                    || type == VOIDRIDDEN_CREEPER || type == VOIDRIDDEN_RAVAGER) {
                if (NecronEncounter.isNecronMinion(entity.getUUID())) return;
                if (entity.level() instanceof ServerLevel level) {
                    // Voidridden Endermen drop Void Shards; spiders have a 20% Void Fragment chance.
                    if (type == VOIDRIDDEN_ENDERMAN) {
                        ItemEntity shard = new ItemEntity(level, entity.getX(), entity.getY() + 0.5,
                                entity.getZ(), new ItemStack(ModItems.VOID_SHARD));
                        level.addFreshEntity(shard);
                    } else if (type != VOIDRIDDEN_SPIDER || level.getRandom().nextFloat() < 0.20F) {
                        ItemEntity fragment = new ItemEntity(level, entity.getX(), entity.getY() + 0.5,
                                entity.getZ(), new ItemStack(ModItems.VOID_FRAGMENT));
                        level.addFreshEntity(fragment);
                    }
                    // Soul Shards have a 25% chance from Voidridden Endermen and 10% from other variants.
                    float soulShardChance = type == VOIDRIDDEN_ENDERMAN ? 0.25F : 0.10F;
                    if (level.getRandom().nextFloat() < soulShardChance) {
                        ItemEntity soulShard = new ItemEntity(level, entity.getX(), entity.getY() + 0.5,
                                entity.getZ(), new ItemStack(ModItems.SOUL_SHARD));
                        level.addFreshEntity(soulShard);
                    }
                }
            }
        });

        // Existing mobs restored from world saves are deliberately not rerolled.
        ServerEntityEvents.ALLOW_LOAD.register(VoidriddenMobs::replaceVanillaMob);
        VoidTrailManager.initialize();
        HypixelCustomRecipe.LOGGER.info("Registered the six Voidridden mob types.");
    }

    private static boolean replaceVanillaMob(Entity entity, ServerLevel level,
                                             EntitySpawnReason reason, boolean isLoadedFromDisk) {
        if (isLoadedFromDisk || level.getRandom().nextFloat() >= 0.05F) {
            return true;
        }

        EntityType<?> originalType = entity.getType();
        Entity replacement = null;
        EntitySpawnReason spawnReason = reason == null ? EntitySpawnReason.MOB_SUMMONED : reason;

        // Exact type comparisons intentionally exclude Zombie Villagers.
        if (originalType == EntityTypes.ZOMBIE) {
            replacement = VOIDRIDDEN_ZOMBIE.create(level, spawnReason);
        } else if (originalType == EntityTypes.SKELETON) {
            replacement = VOIDRIDDEN_SKELETON.create(level, spawnReason);
        } else if (originalType == EntityTypes.ENDERMAN) {
            replacement = VOIDRIDDEN_ENDERMAN.create(level, spawnReason);
        } else if (originalType == EntityTypes.SPIDER) {
            replacement = VOIDRIDDEN_SPIDER.create(level, spawnReason);
        } else if (originalType == EntityTypes.CREEPER) {
            replacement = VOIDRIDDEN_CREEPER.create(level, spawnReason);
        }

        if (replacement == null) {
            return true;
        }

        replacement.snapTo(entity.getX(), entity.getY(), entity.getZ(), entity.getYRot(), entity.getXRot());
        replacement.setDeltaMovement(entity.getDeltaMovement());
        replacement.setCustomName(entity.getCustomName());
        replacement.setCustomNameVisible(entity.isCustomNameVisible());
        replacement.setSilent(entity.isSilent());
        replacement.setInvulnerable(entity.isInvulnerable());
        replacement.setGlowingTag(entity.isCurrentlyGlowing());
        replacement.setUUID(entity.getUUID());

        if (replacement instanceof Mob replacementMob && entity instanceof Mob originalMob) {
            replacementMob.setNoAi(originalMob.isNoAi());
            if (originalMob.isPersistenceRequired()) {
                replacementMob.setPersistenceRequired();
            }
        }

        if (replacement instanceof LivingEntity replacementLiving && entity instanceof LivingEntity originalLiving) {
            for (EquipmentSlot slot : EquipmentSlot.values()) {
                replacementLiving.setItemSlot(slot, originalLiving.getItemBySlot(slot).copy());
            }
            replacementLiving.setHealth(replacementLiving.getMaxHealth());
        }

        // If insertion fails, let the original entity load instead.
        return !level.addFreshEntity(replacement);
    }
}
