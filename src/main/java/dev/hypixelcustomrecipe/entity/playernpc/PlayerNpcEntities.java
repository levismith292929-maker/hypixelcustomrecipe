package dev.hypixelcustomrecipe.entity.playernpc;

import net.fabricmc.fabric.api.object.builder.v1.entity.FabricDefaultAttributeRegistry;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.target.HurtByTargetGoal;
import net.minecraft.world.entity.monster.zombie.Zombie;
import net.minecraft.world.level.Level;

/**
 * Server-side foundation for the player-like NPC.
 *
 * This first stage deliberately uses vanilla humanoid mob navigation and combat.
 * A dedicated player-skin renderer and social/chat behavior are separate follow-up
 * stages; the entity is not represented as a fake ServerPlayer.
 */
public final class PlayerNpcEntities {
    public static final EntityType<PlayerNpc> PLAYER = register();

    private PlayerNpcEntities() {}

    private static EntityType<PlayerNpc> register() {
        ResourceKey<EntityType<?>> key = ResourceKey.create(
                Registries.ENTITY_TYPE,
                Identifier.fromNamespaceAndPath("hypixel", "player")
        );
        return Registry.register(
                BuiltInRegistries.ENTITY_TYPE,
                key,
                EntityType.Builder.of(PlayerNpc::new, MobCategory.CREATURE)
                        .sized(0.6F, 1.95F)
                        .clientTrackingRange(8)
                        .build(key)
        );
    }

    public static void initialize() {
        FabricDefaultAttributeRegistry.register(PLAYER, Zombie.createAttributes()
                .add(Attributes.MAX_HEALTH, 20.0D)
                .add(Attributes.MOVEMENT_SPEED, 0.25D)
                .add(Attributes.ATTACK_DAMAGE, 2.0D));
    }

    public static final class PlayerNpc extends Zombie {
        public PlayerNpc(EntityType<? extends Zombie> type, Level level) {
            super(type, level);
            setCanPickUpLoot(true);
            setPersistenceRequired();
        }

        @Override
        protected void registerGoals() {
            super.registerGoals();
            // A neutral NPC only fights back after being attacked.
            targetSelector.removeAllGoals(goal -> true);
            targetSelector.addGoal(1, new HurtByTargetGoal(this));
        }
    }
}
