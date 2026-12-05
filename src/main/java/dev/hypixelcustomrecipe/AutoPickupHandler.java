package dev.hypixelcustomrecipe;

import net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.event.player.PlayerBlockBreakEvents;
import net.minecraft.core.BlockPos;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.phys.AABB;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Collects only item entities spawned by a player's own block breaks or mob kills.
 * Existing ground items are excluded by taking an entity snapshot before the action.
 */
public final class AutoPickupHandler {
    private AutoPickupHandler() {}

    private record PendingDrops(ServerLevel level, ServerPlayer player, AABB area,
                                Set<UUID> existingEntities, int ticksRemaining) {}

    private static final ConcurrentHashMap<UUID, Set<UUID>> BREAK_SNAPSHOTS =
            new ConcurrentHashMap<>();
    private static final ConcurrentHashMap<UUID, Set<UUID>> DEATH_SNAPSHOTS =
            new ConcurrentHashMap<>();
    private static final List<PendingDrops> PENDING = new ArrayList<>();

    public static void initialize() {
        PlayerBlockBreakEvents.BEFORE.register((world, player, pos, state, blockEntity) -> {
            if (world instanceof ServerLevel level && player instanceof ServerPlayer serverPlayer
                    && SkyblockPlayerState.get(serverPlayer).autoPickupEnabled()) {
                BREAK_SNAPSHOTS.put(serverPlayer.getUUID(),
                        snapshot(level, new AABB(pos).inflate(2.0D)));
            }
            return true;
        });

        PlayerBlockBreakEvents.AFTER.register((world, player, pos, state, blockEntity) -> {
            if (!(world instanceof ServerLevel level) || !(player instanceof ServerPlayer serverPlayer)
                    || !SkyblockPlayerState.get(serverPlayer).autoPickupEnabled()) return;
            Set<UUID> existing = BREAK_SNAPSHOTS.remove(serverPlayer.getUUID());
            if (existing == null) existing = Set.of();
            schedule(level, serverPlayer, new AABB(pos).inflate(2.0D), existing);
        });

        ServerLivingEntityEvents.ALLOW_DEATH.register((entity, damageSource, damageAmount) -> {
            if (entity.level() instanceof ServerLevel level
                    && damageSource.getEntity() instanceof ServerPlayer player
                    && SkyblockPlayerState.get(player).autoPickupEnabled()) {
                DEATH_SNAPSHOTS.put(entity.getUUID(),
                        snapshot(level, entity.getBoundingBox().inflate(3.0D)));
            }
            return true;
        });

        ServerLivingEntityEvents.AFTER_DEATH.register((entity, damageSource) -> {
            if (!(entity.level() instanceof ServerLevel level)
                    || !(damageSource.getEntity() instanceof ServerPlayer player)
                    || !SkyblockPlayerState.get(player).autoPickupEnabled()) return;
            Set<UUID> existing = DEATH_SNAPSHOTS.remove(entity.getUUID());
            if (existing == null) existing = Set.of();
            schedule(level, player, entity.getBoundingBox().inflate(3.0D), existing);
        });

        ServerTickEvents.END_SERVER_TICK.register(server -> {
            for (ServerPlayer player : server.getPlayerList().getPlayers()) {
                // Personal Deletor behaves like /clear.
                PersonalDeletorHandler.clearMatchingInventory(player);
            }
            processPending(server);
        });
    }

    private static Set<UUID> snapshot(ServerLevel level, AABB area) {
        Set<UUID> result = new HashSet<>();
        for (ItemEntity item : level.getEntitiesOfClass(ItemEntity.class, area)) {
            if (item.isAlive()) result.add(item.getUUID());
        }
        return result;
    }

    private static void schedule(ServerLevel level, ServerPlayer player, AABB area,
                                 Set<UUID> existingEntities) {
        synchronized (PENDING) {
            PENDING.add(new PendingDrops(level, player, area, existingEntities, 2));
        }
    }

    private static void processPending(MinecraftServer server) {
        synchronized (PENDING) {
            List<PendingDrops> next = new ArrayList<>();
            for (PendingDrops pending : PENDING) {
                if (pending.player().isRemoved() || !pending.player().isAlive()
                        || pending.player().level() != pending.level()) continue;

                boolean foundFresh = false;
                for (ItemEntity drop : pending.level().getEntitiesOfClass(
                        ItemEntity.class, pending.area(),
                        item -> item.isAlive() && !pending.existingEntities().contains(item.getUUID())
                                && !item.getItem().isEmpty())) {
                    foundFresh = true;
                    ItemStackCollector.collect(pending.player(), drop);
                }
                if (!foundFresh && pending.ticksRemaining() > 1) {
                    next.add(new PendingDrops(pending.level(), pending.player(), pending.area(),
                            pending.existingEntities(), pending.ticksRemaining() - 1));
                }
            }
            PENDING.clear();
            PENDING.addAll(next);
        }
    }

    private static final class ItemStackCollector {
        private static void collect(ServerPlayer player, ItemEntity drop) {
            if (!drop.isAlive() || drop.getItem().isEmpty()) return;
            var stack = drop.getItem();
            if (SackHandler.storeIfSupported(player, stack)) {
                drop.discard();
                return;
            }
            player.getInventory().add(stack);
            if (stack.isEmpty()) drop.discard();
            else drop.setItem(stack);
            PersonalDeletorHandler.clearMatchingInventory(player);
        }
    }
}
