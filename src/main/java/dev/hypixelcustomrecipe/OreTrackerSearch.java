package dev.hypixelcustomrecipe;

import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/** Incremental nearest-ore scan, ordered from the player outward. */
public final class OreTrackerSearch {
    private static final int MAX_RADIUS = 60;
    private static final int POSITIONS_PER_TICK = 4000;
    private static final List<Offset> OFFSETS = createOffsets();
    private static final Map<UUID, Search> ACTIVE = new ConcurrentHashMap<>();

    private OreTrackerSearch() {}

    public static void start(ServerPlayer player, int tier) {
        int radius = tier * 10 + 10;
        ACTIVE.put(player.getUUID(), new Search((ServerLevel) player.level(),
                player.blockPosition().immutable(), tier, radius));
        player.sendSystemMessage(net.minecraft.network.chat.Component.literal(
                "Ore Tracker " + roman(tier) + ": searching for " + oreNames(tier)
                        + " within " + radius + " blocks..."));
    }

    public static void tick(ServerPlayer player) {
        Search search = ACTIVE.get(player.getUUID());
        if (search == null) return;
        if ((ServerLevel) player.level() != search.level) {
            ACTIVE.remove(player.getUUID());
            return;
        }

        int processed = 0;
        while (search.cursor < OFFSETS.size()) {
            Offset offset = OFFSETS.get(search.cursor++);
            if (offset.distanceSquared > search.radius * search.radius) break;
            BlockPos pos = search.origin.offset(offset.x, offset.y, offset.z);
            if (search.level.hasChunkAt(pos)) {
                Block block = search.level.getBlockState(pos).getBlock();
                if (isTrackedOre(block, search.tier)) {
                    ACTIVE.remove(player.getUUID());
                    player.sendSystemMessage(net.minecraft.network.chat.Component.literal(
                            "Nearest " + oreName(block) + " vein found at: X: " + pos.getX()
                                    + "  Y: " + pos.getY() + "  Z: " + pos.getZ()));
                    search.level.sendParticles(ParticleTypes.HAPPY_VILLAGER,
                            pos.getX() + 0.5, pos.getY() + 0.8, pos.getZ() + 0.5,
                            8, 0.25, 0.25, 0.25, 0.02);
                    return;
                }
            }
            if (++processed >= POSITIONS_PER_TICK) return;
        }

        ACTIVE.remove(player.getUUID());
        player.sendSystemMessage(net.minecraft.network.chat.Component.literal(
                "No tracked ore vein found within " + search.radius + " blocks in this dimension."));
    }

    public static void clear() { ACTIVE.clear(); }

    private static boolean isTrackedOre(Block block, int tier) {
        if (block == Blocks.COAL_ORE || block == Blocks.DEEPSLATE_COAL_ORE
                || block == Blocks.COPPER_ORE || block == Blocks.DEEPSLATE_COPPER_ORE
                || block == Blocks.IRON_ORE || block == Blocks.DEEPSLATE_IRON_ORE) return true;
        if (tier >= 2 && (block == Blocks.GOLD_ORE || block == Blocks.DEEPSLATE_GOLD_ORE
                || block == Blocks.NETHER_GOLD_ORE)) return true;
        if (tier >= 3 && (block == Blocks.DIAMOND_ORE || block == Blocks.DEEPSLATE_DIAMOND_ORE)) return true;
        if (tier >= 4 && (block == Blocks.EMERALD_ORE || block == Blocks.DEEPSLATE_EMERALD_ORE)) return true;
        return tier >= 5 && block == Blocks.ANCIENT_DEBRIS;
    }

    private static String oreName(Block block) {
        if (block == Blocks.ANCIENT_DEBRIS) return "Netherite";
        if (block == Blocks.COAL_ORE || block == Blocks.DEEPSLATE_COAL_ORE) return "Coal";
        if (block == Blocks.COPPER_ORE || block == Blocks.DEEPSLATE_COPPER_ORE) return "Copper";
        if (block == Blocks.IRON_ORE || block == Blocks.DEEPSLATE_IRON_ORE) return "Iron";
        if (block == Blocks.GOLD_ORE || block == Blocks.DEEPSLATE_GOLD_ORE || block == Blocks.NETHER_GOLD_ORE) return "Gold";
        if (block == Blocks.DIAMOND_ORE || block == Blocks.DEEPSLATE_DIAMOND_ORE) return "Diamond";
        return "Emerald";
    }

    private static String oreNames(int tier) {
        return switch (tier) {
            case 1 -> "coal, copper, and iron";
            case 2 -> "coal, copper, iron, and gold";
            case 3 -> "coal, copper, iron, gold, and diamond";
            case 4 -> "coal, copper, iron, gold, diamond, and emerald";
            default -> "coal, copper, iron, gold, diamond, emerald, and netherite";
        };
    }

    private static String roman(int tier) {
        return switch (tier) { case 1 -> "I"; case 2 -> "II"; case 3 -> "III"; case 4 -> "IV"; default -> "V"; };
    }

    private static List<Offset> createOffsets() {
        List<Offset> offsets = new ArrayList<>();
        int radiusSquared = MAX_RADIUS * MAX_RADIUS;
        for (int x = -MAX_RADIUS; x <= MAX_RADIUS; x++) {
            for (int y = -MAX_RADIUS; y <= MAX_RADIUS; y++) {
                for (int z = -MAX_RADIUS; z <= MAX_RADIUS; z++) {
                    int distanceSquared = x * x + y * y + z * z;
                    if (distanceSquared <= radiusSquared) offsets.add(new Offset(x, y, z, distanceSquared));
                }
            }
        }
        offsets.sort(Comparator.comparingInt(Offset::distanceSquared));
        return List.copyOf(offsets);
    }

    private record Offset(int x, int y, int z, int distanceSquared) {}
    private static final class Search {
        private final ServerLevel level;
        private final BlockPos origin;
        private final int tier;
        private final int radius;
        private int cursor;
        private Search(ServerLevel level, BlockPos origin, int tier, int radius) {
            this.level = level; this.origin = origin; this.tier = tier; this.radius = radius;
        }
    }
}
