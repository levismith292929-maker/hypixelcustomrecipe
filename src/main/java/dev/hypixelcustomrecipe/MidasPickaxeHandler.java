package dev.hypixelcustomrecipe;

import net.fabricmc.fabric.api.event.player.PlayerBlockBreakEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.server.MinecraftServer;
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
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/** Applies the Midas Pickaxe's 25-fold multiplier to every gold-ore drop. */
public final class MidasPickaxeHandler {
    private MidasPickaxeHandler() {}

    private record BreakKey(UUID playerId, BlockPos pos) {}
    private record BreakSnapshot(ServerLevel level, BlockPos pos, BlockState state, Set<UUID> existing) {}
    private static final ConcurrentHashMap<BreakKey, BreakSnapshot> SNAPSHOTS = new ConcurrentHashMap<>();
    private static final Map<UUID, BlockPos> NEAREST_GOLD = new ConcurrentHashMap<>();
    private static final Map<UUID, Integer> SCAN_COOLDOWNS = new ConcurrentHashMap<>();
    private static final int GOLD_SCAN_RADIUS = 32;
    private static final DustParticleOptions GOLD_GLOW = new DustParticleOptions(0xFFD700, 1.5F);

    public static void initialize() {
        ServerTickEvents.END_SERVER_TICK.register(MidasPickaxeHandler::tickGoldFinder);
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


    /** Finds and highlights the nearest gold ore while this pickaxe is held. */
    private static void tickGoldFinder(MinecraftServer server) {
        for (ServerPlayer player : server.getPlayerList().getPlayers()) {
            UUID id = player.getUUID();
            if (!player.getMainHandItem().is(DatapackItems.MIDAS_PICKAXE)) {
                NEAREST_GOLD.remove(id);
                SCAN_COOLDOWNS.remove(id);
                continue;
            }
            int cooldown = SCAN_COOLDOWNS.getOrDefault(id, 0) - 1;
            if (cooldown <= 0 || !NEAREST_GOLD.containsKey(id)) {
                BlockPos nearest = findNearestGold((ServerLevel) player.level(), player.blockPosition());
                if (nearest == null) NEAREST_GOLD.remove(id);
                else NEAREST_GOLD.put(id, nearest);
                SCAN_COOLDOWNS.put(id, 20);
            } else {
                SCAN_COOLDOWNS.put(id, cooldown);
            }
            BlockPos target = NEAREST_GOLD.get(id);
            if (target != null && player.level() instanceof ServerLevel level
                    && level.hasChunkAt(target) && isGoldOre(level.getBlockState(target))) {
                drawGoldOutline(level, player, target);
            } else if (target != null) {
                NEAREST_GOLD.remove(id);
            }
        }
    }

    private static BlockPos findNearestGold(ServerLevel level, BlockPos origin) {
        BlockPos nearest = null;
        double nearestDistance = (double) GOLD_SCAN_RADIUS * GOLD_SCAN_RADIUS;
        for (int x = -GOLD_SCAN_RADIUS; x <= GOLD_SCAN_RADIUS; x++) {
            for (int y = -GOLD_SCAN_RADIUS; y <= GOLD_SCAN_RADIUS; y++) {
                for (int z = -GOLD_SCAN_RADIUS; z <= GOLD_SCAN_RADIUS; z++) {
                    double distance = (double) x * x + (double) y * y + (double) z * z;
                    if (distance > nearestDistance) continue;
                    BlockPos candidate = origin.offset(x, y, z);
                    if (!level.hasChunkAt(candidate) || !isGoldOre(level.getBlockState(candidate))) continue;
                    nearest = candidate.immutable();
                    nearestDistance = distance;
                }
            }
        }
        return nearest;
    }

    private static void drawGoldOutline(ServerLevel level, ServerPlayer player, BlockPos pos) {
        double[][] corners = {
                {0.08, 0.08, 0.08}, {0.92, 0.08, 0.08},
                {0.08, 0.92, 0.08}, {0.92, 0.92, 0.08},
                {0.08, 0.08, 0.92}, {0.92, 0.08, 0.92},
                {0.08, 0.92, 0.92}, {0.92, 0.92, 0.92}
        };
        int[][] edges = {
                {0,1},{0,2},{1,3},{2,3},{4,5},{4,6},{5,7},{6,7},
                {0,4},{1,5},{2,6},{3,7}
        };
        for (int[] edge : edges) {
            double[] a = corners[edge[0]], b = corners[edge[1]];
            for (int step = 0; step <= 4; step++) {
                double t = step / 4.0D;
                level.sendParticles(player, GOLD_GLOW, true, true,
                        pos.getX() + a[0] + (b[0] - a[0]) * t,
                        pos.getY() + a[1] + (b[1] - a[1]) * t,
                        pos.getZ() + a[2] + (b[2] - a[2]) * t,
                        1, 0.0D, 0.0D, 0.0D, 0.0D);
            }
        }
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
