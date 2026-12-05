package dev.hypixelcustomrecipe;

import net.fabricmc.fabric.api.event.player.PlayerBlockBreakEvents;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.level.block.state.BlockState;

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
     * Mines Spread's cumulative layered 3x3 pattern. Each layer is perpendicular
     * to the player's nearest cardinal look direction, so looking down/up rotates
     * the pattern onto a vertical-facing plane.
     */
    private static void applySpread(ServerLevel level, ServerPlayer player, BlockPos origin, BlockState original) {
        int spread = Math.min(15, EnchantmentSupport.level(player, player.getMainHandItem(), "spread"));
        if (spread <= 0 || original.isAir()) return;

        Vec3 look = player.getLookAngle().normalize();
        double ax = Math.abs(look.x);
        double ay = Math.abs(look.y);
        double az = Math.abs(look.z);

        // Snap the forward axis to the dominant look direction. This keeps every
        // offset on a unique block position instead of rounding diagonal vectors
        // into overlapping cells.
        Direction forwardDirection;
        if (ay >= ax && ay >= az) {
            forwardDirection = look.y >= 0.0D ? Direction.UP : Direction.DOWN;
        } else if (ax >= az) {
            forwardDirection = look.x >= 0.0D ? Direction.EAST : Direction.WEST;
        } else {
            forwardDirection = look.z >= 0.0D ? Direction.SOUTH : Direction.NORTH;
        }

        Direction rightDirection;
        Direction upDirection;
        if (forwardDirection.getAxis() == Direction.Axis.Y) {
            rightDirection = Direction.EAST;
            upDirection = forwardDirection == Direction.UP ? Direction.SOUTH : Direction.NORTH;
        } else {
            rightDirection = forwardDirection.getClockWise();
            upDirection = Direction.UP;
        }

        BlockPos right = origin.relative(rightDirection);
        BlockPos left = origin.relative(rightDirection.getOpposite());
        BlockPos up = origin.relative(upDirection);
        BlockPos down = origin.relative(upDirection.getOpposite());

        // Spread I-IV: the four sides of the first 3x3 layer.
        BlockPos[] sides = {right, left, down, up};
        // Spread V-VIII: the four corners completing that 3x3 layer.
        BlockPos[] corners = {
                origin.relative(rightDirection).relative(upDirection),
                origin.relative(rightDirection.getOpposite()).relative(upDirection),
                origin.relative(rightDirection).relative(upDirection.getOpposite()),
                origin.relative(rightDirection.getOpposite()).relative(upDirection.getOpposite())
        };

        for (int i = 0; i < Math.min(spread, 4); i++) {
            mineSpreadBlock(level, player, sides[i]);
        }
        for (int i = 4; i < Math.min(spread, 8); i++) {
            mineSpreadBlock(level, player, corners[i - 4]);
        }

        // Spread IX adds the four sides one block ahead; X adds its corners.
        BlockPos nextCenter = origin.relative(forwardDirection);
        if (spread >= 9) {
            mineSpreadBlock(level, player, nextCenter.relative(rightDirection));
            mineSpreadBlock(level, player, nextCenter.relative(rightDirection.getOpposite()));
            mineSpreadBlock(level, player, nextCenter.relative(upDirection));
            mineSpreadBlock(level, player, nextCenter.relative(upDirection.getOpposite()));
        }
        if (spread >= 10) {
            mineSpreadBlock(level, player, nextCenter.relative(rightDirection).relative(upDirection));
            mineSpreadBlock(level, player, nextCenter.relative(rightDirection.getOpposite()).relative(upDirection));
            mineSpreadBlock(level, player, nextCenter.relative(rightDirection).relative(upDirection.getOpposite()));
            mineSpreadBlock(level, player, nextCenter.relative(rightDirection.getOpposite()).relative(upDirection.getOpposite()));
        }

        // XI-XIV add one complete 3x3 layer per level, starting two blocks ahead.
        // XV adds two final complete layers (six and seven blocks ahead).
        int fullLayers = spread >= 15 ? 6 : Math.max(0, spread - 10);
        for (int layer = 2; layer <= fullLayers + 1; layer++) {
            BlockPos center = origin.relative(forwardDirection, layer);
            mineSpreadBlock(level, player, center.relative(rightDirection));
            mineSpreadBlock(level, player, center.relative(rightDirection.getOpposite()));
            mineSpreadBlock(level, player, center.relative(upDirection));
            mineSpreadBlock(level, player, center.relative(upDirection.getOpposite()));
            mineSpreadBlock(level, player, center.relative(rightDirection).relative(upDirection));
            mineSpreadBlock(level, player, center.relative(rightDirection.getOpposite()).relative(upDirection));
            mineSpreadBlock(level, player, center.relative(rightDirection).relative(upDirection.getOpposite()));
            mineSpreadBlock(level, player, center.relative(rightDirection.getOpposite()).relative(upDirection.getOpposite()));
            mineSpreadBlock(level, player, center);
        }
    }

    /**
     * Mines one additional Spread block. These extra breaks deliberately do not
     * damage the held tool; only the player's normally mined origin block uses
     * durability.
     */
    private static void mineSpreadBlock(ServerLevel level, ServerPlayer player, BlockPos target) {
        BlockState candidate = level.getBlockState(target);
        if (candidate.isAir()) return;

        ItemStack tool = player.getMainHandItem();
        boolean gemstoneOre = GemstoneOreMiningHandler.isGemstoneOre(candidate);
        int customToolTier = GemstoneOreMiningHandler.getToolTier(tool);
        // Gemstone ores retain their progression gate. Ordinary blocks can
        // be mined by Spread regardless of their vanilla preferred tool.
        if (gemstoneOre && customToolTier < 0) return;

        boolean playerPlaced = PlayerPlacedBlockData.get(level).contains(level, target);
        AABB area = new AABB(target).inflate(2.0D);
        Set<java.util.UUID> existing = AutoPickupHandler.snapshotDrops(level, area);
        boolean mined = gemstoneOre
                ? GemstoneOreMiningHandler.breakForSpread(level, player, target, candidate)
                : level.destroyBlock(target, true, player);
        if (!mined) return;

        AutoPickupHandler.collectFreshDrops(level, player, area, existing);
        MidasPickaxeHandler.multiplySpreadDrops(level, player, candidate, area, existing);
        if (playerPlaced) {
            PlayerPlacedBlockData.get(level).remove(level, target);
        } else {
            int xp = experienceFor(candidate);
            if (xp > 0) SkyblockPlayerState.get(player).addMiningExperience(player, xp);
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
