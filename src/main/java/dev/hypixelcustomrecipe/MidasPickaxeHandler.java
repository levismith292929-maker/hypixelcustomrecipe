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

/** Applies the Midas Pickaxe's 25-fold multiplier to every gold-ore drop. */
public final class MidasPickaxeHandler {
    private MidasPickaxeHandler() {}

    private record BreakKey(UUID playerId, BlockPos pos) {}
    private record BreakSnapshot(ServerLevel level, BlockPos pos, BlockState state, Set<UUID> existing) {}
    private static final ConcurrentHashMap<BreakKey, BreakSnapshot> SNAPSHOTS = new ConcurrentHashMap<>();

    public static void initialize() {
        PlayerBlockBreakEvents.BEFORE.register((world, player, pos, state, blockEntity) -> {
            if (world instanceof ServerLevel level && player instanceof ServerPlayer serverPlayer) {
                BlockPos immutablePos = pos.immutable();
                AABB area = new AABB(pos).inflate(2.0D);
                Set<UUID> existing = new HashSet<>();
                for (ItemEntity item : level.getEntitiesOfClass(ItemEntity.class, area)) {
                    if (item.isAlive()) existing.add(item.getUUID());
                }
                SNAPSHOTS.put(new BreakKey(serverPlayer.getUUID(), immutablePos),
                        new BreakSnapshot(level, immutablePos, state, existing));
            }
            return true;
        });

        // Registered after GreedHandler, so the Midas multiplier applies to the
        // final gold-ore stack, including any additive Greed bonus.
        PlayerBlockBreakEvents.AFTER.register((world, player, pos, state, blockEntity) -> {
            if (!(world instanceof ServerLevel level) || !(player instanceof ServerPlayer serverPlayer)) return;
            BreakSnapshot snapshot = SNAPSHOTS.remove(new BreakKey(serverPlayer.getUUID(), pos.immutable()));
            if (snapshot == null || snapshot.level() != level || !snapshot.pos().equals(pos)) return;
            if (!serverPlayer.getMainHandItem().is(DatapackItems.MIDAS_PICKAXE)
                    || !isGoldOre(snapshot.state())) return;

            multiplyFreshDrops(level, new AABB(pos).inflate(2.0D), snapshot.existing());
        });
    }

    /** Also used by Spread, whose additional block breaks do not fire block-break events. */
    public static void multiplySpreadDrops(ServerLevel level, ServerPlayer player, BlockState state,
                                           AABB area, Set<UUID> existing) {
        if (!player.getMainHandItem().is(DatapackItems.MIDAS_PICKAXE) || !isGoldOre(state)) return;
        multiplyFreshDrops(level, area, existing == null ? Set.of() : existing);
    }

    private static boolean isGoldOre(BlockState state) {
        return state.is(Blocks.GOLD_ORE)
                || state.is(Blocks.DEEPSLATE_GOLD_ORE)
                || state.is(Blocks.NETHER_GOLD_ORE);
    }

    private static void multiplyFreshDrops(ServerLevel level, AABB area, Set<UUID> existing) {
        for (ItemEntity drop : level.getEntitiesOfClass(ItemEntity.class, area,
                item -> item.isAlive() && !existing.contains(item.getUUID()) && !item.getItem().isEmpty())) {
            setDropCount(level, drop, drop.getItem().getCount() * 25);
        }
    }

    private static void setDropCount(ServerLevel level, ItemEntity drop, int count) {
        ItemStack original = drop.getItem().copy();
        int remaining = count;
        int first = Math.min(remaining, original.getMaxStackSize());
        drop.setItem(original.copyWithCount(first));
        remaining -= first;
        while (remaining > 0) {
            int amount = Math.min(remaining, original.getMaxStackSize());
            ItemEntity extra = new ItemEntity(level, drop.getX(), drop.getY(), drop.getZ(),
                    original.copyWithCount(amount));
            extra.setDefaultPickUpDelay();
            level.addFreshEntity(extra);
            remaining -= amount;
        }
    }
}
