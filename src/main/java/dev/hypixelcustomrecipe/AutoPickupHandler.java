package dev.hypixelcustomrecipe;

import net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.event.player.PlayerBlockBreakEvents;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.phys.AABB;

import java.util.ArrayList;
import java.util.List;

/**
 * Collects fresh loot created by a player's own block breaks and mob kills.
 * Player-thrown item entities are deliberately ignored (they have an owner).
 */
public final class AutoPickupHandler {
    private AutoPickupHandler() {}

    public static void initialize() {
        PlayerBlockBreakEvents.AFTER.register((world, player, pos, state, blockEntity) -> {
            if (world instanceof ServerLevel level && player instanceof ServerPlayer serverPlayer
                    && SkyblockPlayerState.get(serverPlayer).autoPickupEnabled()) {
                collectFreshDrops(level, serverPlayer,
                        new AABB(pos).inflate(1.75D), 4);
            }
        });

        ServerTickEvents.END_SERVER_TICK.register(server -> {
            for (ServerPlayer player : server.getPlayerList().getPlayers()) {
                // Personal Deletor behaves like /clear: items are removed from inventory
                // after pickup, and existing matching stacks are cleared too.
                PersonalDeletorHandler.clearMatchingInventory(player);

                var nearby = ((ServerLevel) player.level()).getEntitiesOfClass(ItemEntity.class,
                        player.getBoundingBox().inflate(1.25D),
                        item -> item.isAlive() && !item.getItem().isEmpty());
                for (ItemEntity item : nearby) {
                    // Sacks may collect dropped items directly; the Deletor does not kill
                    // item entities before they enter the player's inventory.
                    if (SackHandler.storeIfSupported(player, item.getItem())) item.discard();
                }
            }
        });

        ServerLivingEntityEvents.AFTER_DEATH.register((entity, damageSource) -> {
            if (!(entity.level() instanceof ServerLevel level)
                    || !(damageSource.getEntity() instanceof ServerPlayer player)
                    || !SkyblockPlayerState.get(player).autoPickupEnabled()) {
                return;
            }
            collectFreshDrops(level, player, entity.getBoundingBox().inflate(2.5D), 4);
        });

    }

    private static void collectFreshDrops(ServerLevel level, ServerPlayer player,
                                          AABB area, int maximumAgeTicks) {
        List<ItemEntity> drops = new ArrayList<>(
                level.getEntitiesOfClass(ItemEntity.class, area,
                        item -> item.isAlive() && item.tickCount <= maximumAgeTicks
                                && item.getOwner() == null && !item.getItem().isEmpty())
        );
        for (ItemEntity drop : drops) {
            if (!drop.isAlive() || drop.getOwner() != null) continue;
            var stack = drop.getItem();
            if (SackHandler.storeIfSupported(player, stack)) { drop.discard(); continue; }
            player.getInventory().add(stack);
            if (stack.isEmpty()) {
                drop.discard();
            } else {
                drop.setItem(stack);
            }
        }
        PersonalDeletorHandler.clearMatchingInventory(player);
    }
}
