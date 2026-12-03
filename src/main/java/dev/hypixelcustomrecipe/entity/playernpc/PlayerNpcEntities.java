package dev.hypixelcustomrecipe.entity.playernpc;

import net.fabricmc.fabric.api.object.builder.v1.entity.FabricDefaultAttributeRegistry;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.target.HurtByTargetGoal;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.monster.zombie.Zombie;
import net.minecraft.world.item.ItemStack;
import net.minecraft.network.chat.Component;
import net.minecraft.world.level.Level;

import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Server-side player-like NPC foundation with basic social interaction.
 * It is a real mob entity, not a fake ServerPlayer connection.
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
        private static final Map<UUID, UUID> FOLLOW_TARGETS = new ConcurrentHashMap<>();
        private static final Map<String, Integer> TRUST = new ConcurrentHashMap<>();
        private int followRefresh;

        public PlayerNpc(EntityType<? extends Zombie> type, Level level) {
            super(type, level);
            setCanPickUpLoot(true);
            setPersistenceRequired();
        }

        @Override
        protected void registerGoals() {
            super.registerGoals();
            // Remove the zombie's automatic player-targeting; this NPC is peaceful until attacked.
            targetSelector.removeAllGoals(goal -> true);
            targetSelector.addGoal(1, new HurtByTargetGoal(this));
        }

        @Override
        protected InteractionResult mobInteract(Player player, InteractionHand hand) {
            if (level().isClientSide()) {
                return InteractionResult.SUCCESS;
            }

            UUID npcId = getUUID();
            UUID playerId = player.getUUID();
            int trust = TRUST.merge(npcId + ":" + playerId, 1, (oldValue, one) -> Math.min(100, oldValue + 1));

            UUID currentTarget = FOLLOW_TARGETS.get(npcId);
            if (playerId.equals(currentTarget)) {
                FOLLOW_TARGETS.remove(npcId);
                getNavigation().stop();
                player.sendSystemMessage(Component.literal("Player: Okay, I'll stay here."));
            } else {
                FOLLOW_TARGETS.put(npcId, playerId);
                player.sendSystemMessage(Component.literal(
                        trust < 3 ? "Player: Hey! I'll come with you." :
                                trust < 8 ? "Player: Good to see you again. Where are we going?" :
                                        "Player: You're becoming a pretty good friend. I'll follow you!"
                ));
            }
            return InteractionResult.SUCCESS;
        }

        @Override
        public void tick() {
            super.tick();
            if (level().isClientSide() || ++followRefresh < 10) {
                return;
            }
            followRefresh = 0;
            UUID targetId = FOLLOW_TARGETS.get(getUUID());
            if (targetId == null) {
                return;
            }
            Player target = level().getPlayerByUUID(targetId);
            if (target == null || !target.isAlive() || target.distanceToSqr(this) > 48.0D * 48.0D) {
                FOLLOW_TARGETS.remove(getUUID());
                getNavigation().stop();
                return;
            }
            if (distanceToSqr(target) > 3.0D * 3.0D) {
                getNavigation().moveTo(target, 1.15D);
            } else {
                getNavigation().stop();
            }
        }

        @Override
        public void remove(RemovalReason reason) {
            FOLLOW_TARGETS.remove(getUUID());
            super.remove(reason);
        }
    }
}
