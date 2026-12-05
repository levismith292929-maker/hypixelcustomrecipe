package dev.hypixelcustomrecipe;

import net.fabricmc.fabric.api.event.player.PlayerBlockBreakEvents;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.tags.BlockTags;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.level.block.state.BlockState;

import java.util.ArrayDeque;
import java.util.HashSet;
import java.util.Set;

 /** Awards Mining XP only for blocks that were not placed by a player. */
public final class MiningExperienceHandler {
    private MiningExperienceHandler() {}

    public static void initialize() {
        PlayerBlockBreakEvents.AFTER.register((world, player, pos, state, blockEntity) -> {
            if (!(player instanceof ServerPlayer serverPlayer) || player.getAbilities().instabuild) return;
            if (!(world instanceof ServerLevel serverLevel)) return;
            PlayerPlacedBlockData placedBlocks = PlayerPlacedBlockData.get(serverLevel);
            if (placedBlocks.contains(serverLevel, pos)) {
                placedBlocks.remove(serverLevel, pos);
                return;
            }
            int xp = experienceFor(state);
            if (xp > 0) SkyblockPlayerState.get(serverPlayer).addMiningExperience(serverPlayer, xp);
            applySpread(serverLevel, serverPlayer, pos, state);
        });
    }

    /** Breaks up to one additional adjacent block of the same type per Spread level. */
    private static void applySpread(ServerLevel level, ServerPlayer player, BlockPos origin, BlockState original) {
        int spread = EnchantmentSupport.level(player, player.getMainHandItem(), "spread");
        if (spread <= 0 || original.isAir()) return;

        ArrayDeque<BlockPos> queue = new ArrayDeque<>();
        Set<BlockPos> visited = new HashSet<>();
        queue.add(origin.immutable());
        visited.add(origin.immutable());
        int broken = 0;
        while (!queue.isEmpty() && broken < spread) {
            BlockPos current = queue.removeFirst();
            for (Direction direction : Direction.values()) {
                if (broken >= spread) break;
                BlockPos next = current.relative(direction);
                if (!visited.add(next.immutable()) || next.distManhattan(origin) > spread + 1) continue;
                BlockState candidate = level.getBlockState(next);
                if (candidate.isAir() || !candidate.is(original.getBlock())) continue;
                boolean gemstoneOre = GemstoneOreMiningHandler.isGemstoneOre(candidate);
                int customToolTier = GemstoneOreMiningHandler.getToolTier(player.getMainHandItem());
                boolean customPickaxe = customToolTier >= 0;
                boolean adminDrill = player.getMainHandItem().is(DatapackItems.ADMIN_DRILL);
                if (gemstoneOre) {
                    if (customToolTier < 0) continue;
                } else if (customPickaxe) {
                    if (!adminDrill && !candidate.is(BlockTags.MINEABLE_WITH_PICKAXE)) continue;
                } else if (!player.getMainHandItem().isCorrectToolForDrops(candidate)) {
                    continue;
                }

                boolean playerPlaced = PlayerPlacedBlockData.get(level).contains(level, next);
                AABB area = new AABB(next).inflate(2.0D);
                Set<java.util.UUID> existing = AutoPickupHandler.snapshotDrops(level, area);
                boolean mined = gemstoneOre
                        ? GemstoneOreMiningHandler.breakForSpread(level, player, next, candidate)
                        : level.destroyBlock(next, true, player);
                if (!mined) continue;

                AutoPickupHandler.collectFreshDrops(level, player, area, existing);
                if (playerPlaced) {
                    PlayerPlacedBlockData.get(level).remove(level, next);
                } else {
                    int xp = experienceFor(candidate);
                    if (xp > 0) SkyblockPlayerState.get(player).addMiningExperience(player, xp);
                }
                broken++;
                queue.addLast(next.immutable());
            }
        }
    }

    private static int experienceFor(BlockState state) {
        if (state.is(GemstoneOreBlocks.RAINBOW_ORE)) return 250_000;
        if (state.is(GemstoneOreBlocks.RUBY_ORE)) return 100;
        if (state.is(GemstoneOreBlocks.AMETHYST_ORE)) return 175;
        if (state.is(GemstoneOreBlocks.AMBER_ORE)) return 307;
        if (state.is(GemstoneOreBlocks.TOPAZ_ORE)) return 538;
        if (state.is(GemstoneOreBlocks.SAPPHIRE_ORE)) return 942;
        if (state.is(GemstoneOreBlocks.JADE_ORE)) return 1649;
        if (state.is(GemstoneOreBlocks.OPAL_ORE)) return 2886;
        if (state.is(GemstoneOreBlocks.JASPER_ORE)) return 5051;
        String id = BuiltInRegistries.BLOCK.getKey(state.getBlock()).getPath();
        boolean deepslate = id.startsWith("deepslate_");
        String ore = deepslate ? id.substring("deepslate_".length()) : id;
        return switch (ore) {
            case "coal_ore" -> deepslate ? 4 : 2;
            case "copper_ore" -> deepslate ? 9 : 3;
            case "redstone_ore", "lapis_ore" -> deepslate ? 7 : 4;
            case "iron_ore" -> deepslate ? 15 : 8;
            case "gold_ore" -> deepslate ? 28 : 10;
            case "diamond_ore" -> deepslate ? 45 : 80;
            case "emerald_ore" -> deepslate ? 200 : 60;
            case "nether_quartz_ore" -> 10;
            case "nether_gold_ore" -> 6;
            case "ancient_debris" -> 500;
            case "stone", "andesite", "diorite", "granite", "deepslate", "tuff",
                    "calcite", "dripstone_block", "blackstone" -> 1;
            default -> 0;
        };
    }
}
