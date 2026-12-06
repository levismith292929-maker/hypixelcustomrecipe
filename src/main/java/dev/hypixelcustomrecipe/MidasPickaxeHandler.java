package dev.hypixelcustomrecipe;

import net.fabricmc.fabric.api.event.player.PlayerBlockBreakEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.Mob;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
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
    private static final Map<UUID, Entity> GOLD_MARKERS = new ConcurrentHashMap<>();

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
            ItemStack heldStack = player.getMainHandItem();
            if (heldStack.is(DatapackItems.MIDAS_PICKAXE)
                    && heldStack.get(DataComponents.TOOL) == null) {
                // Resolve the vanilla component only after the server has finished
                // registry initialization, then attach it to this held stack.
                var netheriteTool = Items.NETHERITE_PICKAXE.components().get(DataComponents.TOOL);
                if (netheriteTool != null) {
                    heldStack.set(DataComponents.TOOL, netheriteTool);
                }
            }
            if (!heldStack.is(DatapackItems.MIDAS_PICKAXE)) {
                NEAREST_GOLD.remove(id);
                SCAN_COOLDOWNS.remove(id);
                removeGoldMarker(id);
                continue;
            }
            int cooldown = SCAN_COOLDOWNS.getOrDefault(id, 0) - 1;
            if (cooldown <= 0 || !NEAREST_GOLD.containsKey(id)) {
                BlockPos nearest = findNearestGold((ServerLevel) player.level(), player.blockPosition());
                BlockPos previous = NEAREST_GOLD.get(id);
                if (nearest == null) {
                    NEAREST_GOLD.remove(id);
                    removeGoldMarker(id);
                } else {
                    NEAREST_GOLD.put(id, nearest);
                    if (!nearest.equals(previous)) createGoldMarker((ServerLevel) player.level(), id, nearest);
                }
                SCAN_COOLDOWNS.put(id, 20);
            } else {
                SCAN_COOLDOWNS.put(id, cooldown);
            }
            BlockPos target = NEAREST_GOLD.get(id);
            if (target != null && player.level() instanceof ServerLevel level
                    && level.hasChunkAt(target) && isGoldOre(level.getBlockState(target))) {
                Entity marker = GOLD_MARKERS.get(id);
                if (marker == null || !marker.isAlive()) createGoldMarker(level, id, target);
            } else if (target != null) {
                NEAREST_GOLD.remove(id);
                removeGoldMarker(id);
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

    /** Uses an invisible, glowing Sulfur Cube (resolved by its 26.2 registry ID) as a block-sized outline marker. */
    private static void createGoldMarker(ServerLevel level, UUID playerId, BlockPos pos) {
        removeGoldMarker(playerId);
        EntityType<?> sulfurCubeType = BuiltInRegistries.ENTITY_TYPE
                .get(Identifier.fromNamespaceAndPath("minecraft", "sulfur_cube"))
                .map(reference -> reference.value()).orElse(null);
        if (sulfurCubeType == null) return;
        Entity marker = sulfurCubeType.create(level, EntitySpawnReason.COMMAND);
        if (marker == null) return;
        marker.setPos(pos.getX() + 0.5D, pos.getY(), pos.getZ() + 0.5D);
        marker.setNoGravity(true);
        marker.setInvulnerable(true);
        marker.setSilent(true);
        marker.setInvisible(true);
        marker.setGlowingTag(true);
        if (marker instanceof Mob mob) mob.setNoAi(true);
        marker.setDeltaMovement(0.0D, 0.0D, 0.0D);
        if (level.addFreshEntity(marker)) GOLD_MARKERS.put(playerId, marker);
    }

    private static void removeGoldMarker(UUID playerId) {
        Entity marker = GOLD_MARKERS.remove(playerId);
        if (marker != null && marker.isAlive()) marker.discard();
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
