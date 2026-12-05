package dev.hypixelcustomrecipe;

import net.fabricmc.fabric.api.event.player.PlayerBlockBreakEvents;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.tags.BlockTags;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;\nimport net.minecraft.world.phys.AABB;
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

    /**
     * Mines the exact cumulative Spread pattern relative to the player's horizontal facing:
     * I right, II left, III down, IV up, V forward, then the same plus-shape
     * one block forward (VI-IX), followed by two blocks forward (X).
     */
    private static void applySpread(ServerLevel level, ServerPlayer player, BlockPos origin, BlockState original) {
        int spread = Math.min(10, EnchantmentSupport.level(player, player.getMainHandItem(), "spread"));
        if (spread <= 0 || original.isAir()) return;

        Direction forward = player.getDirection();
        if (!forward.getAxis().isHorizontal()) return;
        Direction right = forward.getClockWise();

        BlockPos[] pattern = new BlockPos[] {
                origin.relative(right),
                origin.relative(right.getOpposite()),
                origin.below(),
                origin.above(),
                origin.relative(forward),
                origin.relative(forward).relative(right),
                origin.relative(forward).relative(right.getOpposite()),
                origin.relative(forward).below(),
                origin.relative(forward).above(),
                origin.relative(forward, 2)
        };

        for (int i = 0; i < spread; i++) {
            BlockPos target = pattern[i];
            BlockState candidate = level.getBlockState(target);
            if (candidate.isAir() || !candidate.is(original.getBlock())) continue;

            ItemStack tool = player.getMainHandItem();
            boolean gemstoneOre = GemstoneOreMiningHandler.isGemstoneOre(candidate);
            int customToolTier = GemstoneOreMiningHandler.getToolTier(tool);
            boolean customPickaxe = customToolTier >= 0;
            boolean adminDrill = tool.is(DatapackItems.ADMIN_DRILL);
            if (gemstoneOre) {
                if (customToolTier < 0) continue;
            } else if (customPickaxe) {
                if (!adminDrill && !candidate.is(BlockTags.MINEABLE_WITH_PICKAXE)) continue;
            } else if (!tool.isCorrectToolForDrops(candidate)) {
                continue;
            }

            boolean playerPlaced = PlayerPlacedBlockData.get(level).contains(level, target);
            AABB area = new AABB(target).inflate(2.0D);
            Set<java.util.UUID> existing = AutoPickupHandler.snapshotDrops(level, area);
            boolean mined = gemstoneOre
                    ? GemstoneOreMiningHandler.breakForSpread(level, player, target, candidate)
                    : level.destroyBlock(target, true, player);
            if (!mined) continue;

            AutoPickupHandler.collectFreshDrops(level, player, area, existing);
            if (playerPlaced) {
                PlayerPlacedBlockData.get(level).remove(level, target);
            } else {
                int xp = experienceFor(candidate);
                if (xp > 0) SkyblockPlayerState.get(player).addMiningExperience(player, xp);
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
