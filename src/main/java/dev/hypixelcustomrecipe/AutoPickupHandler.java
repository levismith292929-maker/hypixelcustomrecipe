package dev.hypixelcustomrecipe;

import net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.event.player.PlayerBlockBreakEvents;
import net.minecraft.core.BlockPos;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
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
                                Set<UUID> existingEntities, int ticksRemaining, boolean awardFarmingXp) {}

    private static final ConcurrentHashMap<UUID, Set<UUID>> BREAK_SNAPSHOTS =
            new ConcurrentHashMap<>();
    private static final ConcurrentHashMap<UUID, Set<UUID>> DEATH_SNAPSHOTS =
            new ConcurrentHashMap<>();
    private static final List<PendingDrops> PENDING = new ArrayList<>();

    public static void initialize() {
        PlayerBlockBreakEvents.BEFORE.register((world, player, pos, state, blockEntity) -> {
            if (world instanceof ServerLevel level && player instanceof ServerPlayer serverPlayer) {
                BREAK_SNAPSHOTS.put(serverPlayer.getUUID(),
                        snapshot(level, blockDropArea(pos, state)));
            }
            return true;
        });

        PlayerBlockBreakEvents.AFTER.register((world, player, pos, state, blockEntity) -> {
            if (!(world instanceof ServerLevel level) || !(player instanceof ServerPlayer serverPlayer)) return;
            Set<UUID> existing = BREAK_SNAPSHOTS.remove(serverPlayer.getUUID());
            if (existing == null) existing = Set.of();
            boolean awardFarmingXp = FarmingHandler.isCrop(state)
                    && FarmingHandler.shouldAwardFarmingExperience(level, pos, state);
            schedule(level, serverPlayer, blockDropArea(pos, state), existing, awardFarmingXp);
        });

        ServerLivingEntityEvents.ALLOW_DEATH.register((entity, damageSource, damageAmount) -> {
            if (entity.level() instanceof ServerLevel level
                    && damageSource.getEntity() instanceof ServerPlayer player) {
                DEATH_SNAPSHOTS.put(entity.getUUID(),
                        snapshot(level, entity.getBoundingBox().inflate(3.0D)));
            }
            return true;
        });

        ServerLivingEntityEvents.AFTER_DEATH.register((entity, damageSource) -> {
            if (!(entity.level() instanceof ServerLevel level)
                    || !(damageSource.getEntity() instanceof ServerPlayer player)) return;
            Set<UUID> existing = DEATH_SNAPSHOTS.remove(entity.getUUID());
            if (existing == null) existing = Set.of();
            schedule(level, player, entity.getBoundingBox().inflate(3.0D), existing, false);
        });

        ServerTickEvents.END_SERVER_TICK.register(server -> {
            for (ServerPlayer player : server.getPlayerList().getPlayers()) {
                // Personal Deletor behaves like /clear.
                PersonalDeletorHandler.clearMatchingInventory(player);
            }
            processPending(server);
        });
    }

    private static AABB blockDropArea(BlockPos pos, BlockState state) {
        AABB area = new AABB(pos).inflate(2.0D);
        return state.is(Blocks.SUGAR_CANE) || state.is(Blocks.CACTUS)
                ? area.expandTowards(0.0D, 64.0D, 0.0D)
                : area;
    }

    /** Snapshot existing ground items before a secondary block break. */
    public static Set<UUID> snapshotDrops(ServerLevel level, AABB area) {
        return snapshot(level, area);
    }

    /** Schedule only item entities created by a secondary block break for normal sack pickup. */
    public static void collectFreshDrops(ServerLevel level, ServerPlayer player, AABB area,
                                         Set<UUID> existingEntities) {
        schedule(level, player, area, existingEntities == null ? Set.of() : existingEntities, false);
    }

    private static Set<UUID> snapshot(ServerLevel level, AABB area) {
        Set<UUID> result = new HashSet<>();
        for (ItemEntity item : level.getEntitiesOfClass(ItemEntity.class, area)) {
            if (item.isAlive()) result.add(item.getUUID());
        }
        return result;
    }

    private static void schedule(ServerLevel level, ServerPlayer player, AABB area,
                                 Set<UUID> existingEntities, boolean awardFarmingXp) {
        synchronized (PENDING) {
            PENDING.add(new PendingDrops(level, player, area, existingEntities, 2, awardFarmingXp));
        }
    }

    private static void processPending(MinecraftServer server) {
        synchronized (PENDING) {
            List<PendingDrops> next = new ArrayList<>();
            for (PendingDrops pending : PENDING) {
                if (pending.player().isRemoved() || !pending.player().isAlive()
                        || pending.player().level() != pending.level()) continue;

                boolean foundFresh = false;
                int farmingExperience = 0;
                for (ItemEntity drop : pending.level().getEntitiesOfClass(
                        ItemEntity.class, pending.area(),
                        item -> item.isAlive() && !pending.existingEntities().contains(item.getUUID())
                                && !item.getItem().isEmpty())) {
                    foundFresh = true;
                    // Count original crop products before Auto-Smelt or sack pickup can alter them.
                    if (pending.awardFarmingXp() && SackHandler.isFarmingXpItem(drop.getItem())) {
                        farmingExperience += drop.getItem().getCount();
                    }
                    ItemStackCollector.collect(pending.player(), drop);
                }
                if (farmingExperience > 0) {
                    SkyblockPlayerState.get(pending.player())
                            .addFarmingExperience(pending.player(), farmingExperience);
                }
                if (!foundFresh && pending.ticksRemaining() > 1) {
                    next.add(new PendingDrops(pending.level(), pending.player(), pending.area(),
                            pending.existingEntities(), pending.ticksRemaining() - 1, pending.awardFarmingXp()));
                }
            }
            PENDING.clear();
            PENDING.addAll(next);
        }
    }

    private static final class ItemStackCollector {
        private static void collect(ServerPlayer player, ItemEntity drop) {
            if (!drop.isAlive() || drop.getItem().isEmpty()) return;
            applyAutoSmelt(player, drop);
            if (!SkyblockPlayerState.get(player).autoPickupEnabled()) return;
            ItemStack stack = drop.getItem();
            // A sack only collects items that belong to one of the player's
            // carried sacks. Unsupported items, full sacks, and items without a
            // matching sack must remain on the ground as normal Minecraft drops.
            if (SackHandler.storeIfSupported(player, stack)) {
                drop.discard();
            }
        }

        private static void applyAutoSmelt(ServerPlayer player, ItemEntity drop) {
            if (EnchantmentSupport.level(player, player.getMainHandItem(), "auto_smelt") <= 0) return;
            ItemStack stack = drop.getItem();
            Item smelted = switch (net.minecraft.core.registries.BuiltInRegistries.ITEM
                    .getKey(stack.getItem()).getPath()) {
                case "raw_iron" -> Items.IRON_INGOT;
                case "raw_gold" -> Items.GOLD_INGOT;
                case "raw_copper" -> Items.COPPER_INGOT;
                case "ancient_debris" -> Items.NETHERITE_SCRAP;
                case "raw_mithril" -> MithrilItems.MITHRIL_INGOT;
                case "beef" -> Items.COOKED_BEEF;
                case "porkchop" -> Items.COOKED_PORKCHOP;
                case "chicken" -> Items.COOKED_CHICKEN;
                case "mutton" -> Items.COOKED_MUTTON;
                case "rabbit" -> Items.COOKED_RABBIT;
                case "cod" -> Items.COOKED_COD;
                case "salmon" -> Items.COOKED_SALMON;
                case "potato" -> Items.BAKED_POTATO;
                default -> null;
            };
            if (smelted != null) drop.setItem(new ItemStack(smelted, stack.getCount()));
        }
    }
}
