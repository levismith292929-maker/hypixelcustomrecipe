package dev.hypixelcustomrecipe;

import net.fabricmc.fabric.api.event.player.PlayerBlockBreakEvents;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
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
import java.util.concurrent.ConcurrentHashMap;

/** Adds Greed drops to ore blocks mined by the player. */
public final class GreedHandler {
    private GreedHandler() {}

    private record BreakKey(UUID playerId, BlockPos pos) {}
    private record BreakSnapshot(ServerLevel level, BlockPos pos, BlockState state, Set<UUID> existing) {}
    private static final ConcurrentHashMap<BreakKey, BreakSnapshot> SNAPSHOTS = new ConcurrentHashMap<>();

    public static void initialize() {
        PlayerBlockBreakEvents.BEFORE.register((world, player, pos, state, blockEntity) -> {
            if (world instanceof ServerLevel level && player instanceof ServerPlayer serverPlayer) {
                AABB area = new AABB(pos).inflate(2.0D);
                Set<UUID> existing = new HashSet<>();
                for (ItemEntity item : level.getEntitiesOfClass(ItemEntity.class, area)) {
                    if (item.isAlive()) existing.add(item.getUUID());
                }
                BlockPos immutablePos = pos.immutable();
                SNAPSHOTS.put(new BreakKey(serverPlayer.getUUID(), immutablePos),
                        new BreakSnapshot(level, immutablePos, state, existing));
            }
            return true;
        });

        PlayerBlockBreakEvents.AFTER.register((world, player, pos, state, blockEntity) -> {
            if (!(world instanceof ServerLevel level) || !(player instanceof ServerPlayer serverPlayer)) return;
            BreakSnapshot snapshot = SNAPSHOTS.remove(new BreakKey(serverPlayer.getUUID(), pos.immutable()));
            if (snapshot == null || snapshot.level() != level || !snapshot.pos().equals(pos)) return;

            int greed = Math.min(4, EnchantmentSupport.level(serverPlayer,
                    serverPlayer.getMainHandItem(), "greed"));
            if (greed <= 0) return;

            String blockPath = BuiltInRegistries.BLOCK.getKey(snapshot.state().getBlock()).getPath();
            boolean ancientDebris = snapshot.state().is(Blocks.ANCIENT_DEBRIS);
            // Ancient Debris only receives Greed when Auto-Smelt is present, because
            // Greed's bonus is applied to the debris drop before it becomes scrap.
            if (ancientDebris
                    && EnchantmentSupport.level(serverPlayer, serverPlayer.getMainHandItem(), "auto_smelt") <= 0) {
                return;
            }
            if (!ancientDebris && !isOre(blockPath)) return;

            boolean goldOre = snapshot.state().is(Blocks.GOLD_ORE)
                    || snapshot.state().is(Blocks.DEEPSLATE_GOLD_ORE)
                    || snapshot.state().is(Blocks.NETHER_GOLD_ORE);
            if (goldOre && greed >= 4
                    && SkyblockPlayerState.get(serverPlayer).recordGoldOreMinedForGoldenGem(serverPlayer)) {
                ItemStack goldenGem = new ItemStack(DatapackItems.GOLDEN_GEM);
                if (!serverPlayer.getInventory().add(goldenGem)) serverPlayer.drop(goldenGem, false);
            }
            // Greed replaces Fortune for ore drops. Its fixed bonus is applied
            // to the base ore drop; Ancient Debris gets the same normal-ore bonus.
            // At Greed IV, one Ancient Debris therefore becomes 16 drops before
            // Auto-Smelt converts the entire stack into Netherite Scrap.
            int additiveBonus = goldOre
                    ? new int[]{0, 5, 7, 11, 25}[greed]
                    : new int[]{0, 3, 5, 8, 15}[greed];

            AABB area = new AABB(pos).inflate(2.0D);
            for (ItemEntity drop : level.getEntitiesOfClass(ItemEntity.class, area,
                    item -> item.isAlive() && !snapshot.existing().contains(item.getUUID())
                            && !item.getItem().isEmpty())) {
                setDropCount(level, drop, drop.getItem().getCount() + additiveBonus);
            }
        });
    }

    private static boolean isOre(String blockPath) {
        return blockPath.endsWith("_ore") || blockPath.equals("nether_quartz_ore")
                || blockPath.equals("ancient_debris");
    }

    private static void setDropCount(ServerLevel level, ItemEntity drop, int count) {
        ItemStack original = drop.getItem().copy();
        int remaining = count;
        int max = original.getMaxStackSize();
        int first = Math.min(remaining, max);
        drop.setItem(original.copyWithCount(first));
        remaining -= first;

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
