package dev.hypixelcustomrecipe;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/** Incremental ore scan that reports only the nearest location for each tracked ore type. */
public final class OreTrackerSearch {
    private static final int MAX_RADIUS = 60;
    private static final int POSITIONS_PER_TICK = 4000;
    private static final int MESSAGE_CHUNK_LENGTH = 1400;
    private static final List<Offset> OFFSETS = createOffsets();
    private static final Map<UUID, Search> ACTIVE = new ConcurrentHashMap<>();
    private static final Map<UUID, BeamState> ACTIVE_BEAMS = new ConcurrentHashMap<>();
    private static final BlockPos[] NEIGHBORS = {
            new BlockPos(1, 0, 0), new BlockPos(-1, 0, 0),
            new BlockPos(0, 1, 0), new BlockPos(0, -1, 0),
            new BlockPos(0, 0, 1), new BlockPos(0, 0, -1)
    };

    private OreTrackerSearch() {}

    public static void start(ServerPlayer player, int tier) {
        int safeTier = Math.max(1, Math.min(5, tier));
        int radius = safeTier * 10 + 10;
        ACTIVE_BEAMS.remove(player.getUUID());
        ACTIVE.put(player.getUUID(), new Search((ServerLevel) player.level(),
                player.blockPosition().immutable(), safeTier, radius,
                player.getX(), player.getY() + player.getBbHeight() * 0.55D, player.getZ(),
                Math.min(4, EnchantmentSupport.level(player, player.getMainHandItem(), "tunneler"))));
        player.sendSystemMessage(net.minecraft.network.chat.Component.literal(
                "Ore Tracker " + roman(safeTier) + ": scanning for ore veins (one location per vein) within "
                        + radius + " blocks..."));
    }

    public static void tick(ServerPlayer player) {
        Search search = ACTIVE.get(player.getUUID());
        if (search == null) {
            BeamState beams = ACTIVE_BEAMS.get(player.getUUID());
            if (beams == null) return;
            if (player.level() != beams.level) {
                ACTIVE_BEAMS.remove(player.getUUID());
                return;
            }
            // Keep each beam anchored to the exact position where the tracker was used.
            for (Map.Entry<String, BlockPos> entry : beams.locations.entrySet()) {
                spawnOreBeam(beams.level, player, beams.startX, beams.startY, beams.startZ,
                        entry.getValue(), entry.getKey());
            }
            return;
        }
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
                    String name = oreName(block);
                    search.locations.computeIfAbsent(name, ignored -> new HashSet<>()).add(pos.immutable());
                }
            }
            if (++processed >= POSITIONS_PER_TICK) return;
        }

        ACTIVE.remove(player.getUUID());
        reportResults(player, search);
    }

    private static void reportResults(ServerPlayer player, Search search) {
        Map<String, BlockPos> nearestByOre = new LinkedHashMap<>();
        for (Map.Entry<String, Set<BlockPos>> entry : search.locations.entrySet()) {
            entry.getValue().stream()
                    .min(Comparator.comparingDouble(pos -> pos.distSqr(search.origin)))
                    .ifPresent(pos -> nearestByOre.put(entry.getKey(), pos));
        }

        if (nearestByOre.isEmpty()) {
            player.sendSystemMessage(net.minecraft.network.chat.Component.literal(
                    "No tracked ore veins found within " + search.radius + " blocks in this dimension."));
            ACTIVE_BEAMS.put(player.getUUID(), new BeamState(search.level, Map.of(),
                    search.startX, search.startY, search.startZ));
            return;
        }

        player.sendSystemMessage(net.minecraft.network.chat.Component.literal(
                "Ore Tracker " + roman(search.tier) + " found " + nearestByOre.size()
                        + " nearest ore vein(s) within " + search.radius + " blocks (one per ore type):"));

        if (search.tunneler > 0) {
            for (BlockPos target : nearestByOre.values()) {
                clearTunnel(search.level, search.startX, search.startY, search.startZ, target, search.tunneler);
            }
        }
        ACTIVE_BEAMS.put(player.getUUID(), new BeamState(search.level, Map.copyOf(nearestByOre),
                search.startX, search.startY, search.startZ));
        for (Map.Entry<String, BlockPos> entry : nearestByOre.entrySet()) {
            BlockPos pos = entry.getValue();
            player.sendSystemMessage(net.minecraft.network.chat.Component.literal(
                    entry.getKey() + ": " + pos.getX() + " " + pos.getY() + " " + pos.getZ()));
            spawnOreBeam(search.level, player, search.startX, search.startY, search.startZ, pos, entry.getKey());
        }
    }


    /**
     * Clears a straight tunnel from the activation point toward a target vein.
     * The destination ore and any other ore encountered along the way are protected.
     */
    private static void clearTunnel(ServerLevel level, double startX, double startY, double startZ,
                                    BlockPos target, int tunneler) {
        Vec3 start = new Vec3(startX, startY, startZ);
        Vec3 end = new Vec3(target.getX() + 0.5D, target.getY() + 0.5D, target.getZ() + 0.5D);
        Vec3 delta = end.subtract(start);
        double distance = delta.length();
        if (distance < 1.0D) return;
        Vec3 forward = delta.scale(1.0D / distance);
        Vec3 referenceUp = Math.abs(forward.y) > 0.95D
                ? new Vec3(1.0D, 0.0D, 0.0D) : new Vec3(0.0D, 1.0D, 0.0D);
        Vec3 right = forward.cross(referenceUp).normalize();
        Vec3 up = right.cross(forward).normalize();
        int width = switch (tunneler) { case 1, 2 -> 1; case 3 -> 2; default -> 3; };
        int height = switch (tunneler) { case 1 -> 1; case 2 -> 2; default -> width; };
        double halfWidth = (width - 1) / 2.0D;
        double halfHeight = (height - 1) / 2.0D;
        int steps = Math.max(1, (int) Math.ceil(distance * 2.0D));
        for (int step = 0; step < steps; step++) {
            Vec3 center = start.add(delta.scale(step / (double) steps));
            for (int x = 0; x < width; x++) {
                for (int y = 0; y < height; y++) {
                    Vec3 point = center.add(right.scale(x - halfWidth)).add(up.scale(y - halfHeight));
                    BlockPos pos = BlockPos.containing(point);
                    if (pos.equals(target) || !level.hasChunkAt(pos)) continue;
                    var state = level.getBlockState(pos);
                    if (state.isAir() || isOreBlock(level, pos, state.getBlock())) continue;
                    level.setBlock(pos, Blocks.AIR.defaultBlockState(), 3);
                }
            }
        }
    }

    private static boolean isOreBlock(ServerLevel level, BlockPos pos, Block block) {
        var state = block.defaultBlockState();
        if (block == Blocks.ANCIENT_DEBRIS
                || state.is(net.minecraft.tags.BlockTags.COAL_ORES)
                || state.is(net.minecraft.tags.BlockTags.COPPER_ORES)
                || state.is(net.minecraft.tags.BlockTags.IRON_ORES)
                || state.is(net.minecraft.tags.BlockTags.GOLD_ORES)
                || state.is(net.minecraft.tags.BlockTags.REDSTONE_ORES)
                || state.is(net.minecraft.tags.BlockTags.LAPIS_ORES)
                || state.is(net.minecraft.tags.BlockTags.DIAMOND_ORES)
                || state.is(net.minecraft.tags.BlockTags.EMERALD_ORES)) return true;
        return GemstoneOreMiningHandler.isGemstoneOre(level.getBlockState(pos));
    }

    /** Draws a continuous, ore-colored particle beam from the tracker activation point toward a tracked vein. */
    private static void spawnOreBeam(ServerLevel level, ServerPlayer player,
                                     double startX, double startY, double startZ,
                                     BlockPos target, String oreName) {
        int color = switch (oreName) {
            case "Coal" -> 0x474747;
            case "Copper" -> 0xD96B29;
            case "Iron" -> 0xD1D1D1;
            case "Gold" -> 0xFFD11A;
            case "Diamond" -> 0x33E6FF;
            case "Emerald" -> 0x1FD94D;
            case "Netherite" -> 0x6B4030;
            default -> 0xFFFFFF;
        };
        DustParticleOptions particle = new DustParticleOptions(color, 1.15F);
        double endX = target.getX() + 0.5D, endY = target.getY() + 0.5D, endZ = target.getZ() + 0.5D;
        double dx = endX - startX, dy = endY - startY, dz = endZ - startZ;
        int steps = Math.max(1, (int) (Math.sqrt(dx * dx + dy * dy + dz * dz) * 1.5D));
        for (int i = 1; i <= steps; i++) {
            double progress = i / (double) steps;
            level.sendParticles(player, particle, true, true,
                    startX + dx * progress, startY + dy * progress, startZ + dz * progress,
                    1, 0.0D, 0.0D, 0.0D, 0.0D);
        }
    }

    /** Returns true and stops an active scan/beam session. */
    public static boolean stopIfActive(ServerPlayer player) {
        UUID id = player.getUUID();
        boolean wasActive = ACTIVE.remove(id) != null;
        return ACTIVE_BEAMS.remove(id) != null || wasActive;
    }

    public static void clear() {
        ACTIVE.clear();
        ACTIVE_BEAMS.clear();
    }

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
    private static final class BeamState {
        private final ServerLevel level;
        private final Map<String, BlockPos> locations;
        private final double startX, startY, startZ;
        private BeamState(ServerLevel level, Map<String, BlockPos> locations,
                          double startX, double startY, double startZ) {
            this.level = level;
            this.locations = locations;
            this.startX = startX;
            this.startY = startY;
            this.startZ = startZ;
        }
    }
    private static final class Search {
        private final ServerLevel level;
        private final BlockPos origin;
        private final int tier;
        private final int radius;
        private final Map<String, Set<BlockPos>> locations = new LinkedHashMap<>();
        private int cursor;
        private final double startX, startY, startZ;
        private final int tunneler;
        private Search(ServerLevel level, BlockPos origin, int tier, int radius,
                       double startX, double startY, double startZ, int tunneler) {
            this.level = level; this.origin = origin; this.tier = tier; this.radius = radius;
            this.startX = startX; this.startY = startY; this.startZ = startZ;
            this.tunneler = tunneler;
        }
    }
}
