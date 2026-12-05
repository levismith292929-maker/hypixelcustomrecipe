package dev.hypixelcustomrecipe;

import net.fabricmc.fabric.api.event.player.PlayerBlockBreakEvents;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;

import java.util.HashSet;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/** Applies Greed's extra drop multiplier to fresh drops from player-mined blocks. */
public final class GreedHandler {
    private GreedHandler() {}

    private record BreakSnapshot(ServerLevel level, BlockPos pos, BlockState state, Set<UUID> existing) {}
    private static final ConcurrentHashMap<UUID, BreakSnapshot> SNAPSHOTS = new ConcurrentHashMap<>();

    public static void initialize() {
        PlayerBlockBreakEvents.BEFORE.register((world, player, pos, state, blockEntity) -> {
            if (world instanceof ServerLevel level && player instanceof ServerPlayer serverPlayer) {
                AABB area = new AABB(pos).inflate(2.0D);
                Set<UUID> existing = new HashSet<>();
                for (ItemEntity item : level.getEntitiesOfClass(ItemEntity.class, area)) {
                    if (item.isAlive()) existing.add(item.getUUID());
                }
                SNAPSHOTS.put(serverPlayer.getUUID(),
                        new BreakSnapshot(level, pos.immutable(), state, existing));
            }
            return true;
        });

        PlayerBlockBreakEvents.AFTER.register((world, player, pos, state, blockEntity) -> {
            if (!(world instanceof ServerLevel level) || !(player instanceof ServerPlayer serverPlayer)) return;
            BreakSnapshot snapshot = SNAPSHOTS.remove(serverPlayer.getUUID());
            if (snapshot == null || snapshot.level() != level || !snapshot.pos().equals(pos)) return;

            int greed = Math.min(4, EnchantmentSupport.level(serverPlayer,
                    serverPlayer.getMainHandItem(), "greed"));
            if (greed <= 0) return;

            boolean goldOre = snapshot.state().is(Blocks.GOLD_ORE)
                    || snapshot.state().is(Blocks.DEEPSLATE_GOLD_ORE)
                    || snapshot.state().is(Blocks.NETHER_GOLD_ORE);
            int multiplier = goldOre
                    ? new int[]{0, 5, 7, 11, 25}[greed]
                    : new int[]{0, 3, 5, 8, 15}[greed];

            AABB area = new AABB(pos).inflate(2.0D);
            for (ItemEntity drop : level.getEntitiesOfClass(ItemEntity.class, area,
                    item -> item.isAlive() && !snapshot.existing().contains(item.getUUID())
                            && !item.getItem().isEmpty())) {
                multiplyDrop(level, drop, multiplier);
            }
        });
    }

    private static void multiplyDrop(ServerLevel level, ItemEntity drop, int multiplier) {
        ItemStack original = drop.getItem().copy();
        int remaining = original.getCount() * multiplier;
        int max = original.getMaxStackSize();
        drop.setItem(original.copyWithCount(Math.min(remaining, max)));
        remaining -= Math.min(remaining, max);

        while (remaining > 0) {
            int amount = Math.min(remaining, max);
            ItemEntity extra = new ItemEntity(level, drop.getX(), drop.getY(), drop.getZ(),
                    original.copyWithCount(amount));
            extra.setDefaultPickUpDelay();
            level.addFreshEntity(extra);
            remaining -= amount;
        }
    }
}
