package dev.hypixelcustomrecipe;

import net.fabricmc.fabric.api.event.player.PlayerBlockBreakEvents;
import net.fabricmc.fabric.api.event.player.UseBlockCallback;
import net.minecraft.world.InteractionResult;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.CropBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.phys.AABB;

import java.util.ArrayDeque;
import java.util.HashSet;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

public final class FarmingHandler {
    private static final Set<UUID> EXTRA_BREAKS = ConcurrentHashMap.newKeySet();
    private static final Set<BlockPos> NATURALLY_GROWN_SUGARCANE = ConcurrentHashMap.newKeySet();
    private static final ConcurrentHashMap<BreakKey, Integer> PENDING_SUGARCANE_XP = new ConcurrentHashMap<>();

    private record BreakKey(UUID playerId, BlockPos pos) {}

    private FarmingHandler() {}

    public static void markNaturalSugarCaneGrowth(BlockPos pos) {
        NATURALLY_GROWN_SUGARCANE.add(pos.immutable());
    }

    public static void initialize() {
        PlayerBlockBreakEvents.BEFORE.register((world, player, pos, state, blockEntity) -> {
            if (player instanceof ServerPlayer sp) {
                if ((sp.getMainHandItem().is(DatapackItems.FARMERS_HOE)
                        || sp.getMainHandItem().is(DatapackItems.RANCHERS_HOE)
                        || sp.getMainHandItem().is(DatapackItems.GARDENERS_HOE))
                        && state.getBlock() instanceof CropBlock crop && !crop.isMaxAge(state)) {
                    return false;
                }
                if (state.is(Blocks.SUGAR_CANE)) {
                    PENDING_SUGARCANE_XP.put(new BreakKey(sp.getUUID(), pos.immutable()),
                            sugarCaneXpForBreak(world, pos));
                }
            }
            return true;
        });

        UseBlockCallback.EVENT.register((player, world, hand, hit) -> {
            if (world.isClientSide() || !(world instanceof ServerLevel level)
                    || !(player instanceof ServerPlayer sp)) return InteractionResult.PASS;
            ItemStack tool = sp.getItemInHand(hand);
            boolean farmer = tool.is(DatapackItems.FARMERS_HOE);
            boolean rancher = tool.is(DatapackItems.RANCHERS_HOE);
            if (!farmer && !rancher) return InteractionResult.PASS;
            if (hit.getDirection() != Direction.UP) return InteractionResult.PASS;

            BlockPos center = hit.getBlockPos();
            if (!isTillable(level.getBlockState(center))) return InteractionResult.PASS;

            boolean changed = false;
            if (rancher) {
                for (int dx = -2; dx <= 2; dx++) for (int dz = -2; dz <= 2; dz++) {
                    BlockPos p = center.offset(dx, 0, dz);
                    if (dx == 0 && dz == 0) {
                        if (!level.getBlockState(p).is(Blocks.WATER)) {
                            level.setBlock(p, Blocks.WATER.defaultBlockState(), 3);
                            changed = true;
                        }
                    } else if (isTillable(level.getBlockState(p))) {
                        level.setBlock(p, Blocks.FARMLAND.defaultBlockState(), 3);
                        changed = true;
                    }
                }
            } else {
                for (int dx = 0; dx < 2; dx++) for (int dz = 0; dz < 2; dz++) {
                    BlockPos p = center.offset(dx, 0, dz);
                    if (isTillable(level.getBlockState(p))) {
                        level.setBlock(p, Blocks.FARMLAND.defaultBlockState(), 3);
                        changed = true;
                    }
                }
            }
            return changed ? InteractionResult.SUCCESS : InteractionResult.PASS;
        });

        PlayerBlockBreakEvents.AFTER.register((world, player, pos, state, blockEntity) -> {
            if (!(world instanceof ServerLevel level) || !(player instanceof ServerPlayer sp)
                    || player.getAbilities().instabuild) return;

            if (isCrop(state)) {
                int xp = state.is(Blocks.SUGAR_CANE)
                        ? PENDING_SUGARCANE_XP.getOrDefault(new BreakKey(sp.getUUID(), pos.immutable()), 0)
                        : 1;
                PENDING_SUGARCANE_XP.remove(new BreakKey(sp.getUUID(), pos.immutable()));
                if (xp > 0) SkyblockPlayerState.get(sp).addFarmingExperience(sp, xp);
                applyFarmingFortune(level, sp, pos);
                clearSugarCaneMarkersAbove(pos);
                if (!EXTRA_BREAKS.contains(sp.getUUID())) harvestNearby(level, sp, pos);
            }
            if (state.is(BlockTags.LOGS) && sp.getMainHandItem().is(DatapackItems.TREECAPITATOR)
                    && !EXTRA_BREAKS.contains(sp.getUUID())) chopTree(level, sp, pos);
        });
    }

    private static boolean isTillable(BlockState state) {
        return state.is(Blocks.DIRT) || state.is(Blocks.GRASS_BLOCK)
                || state.is(Blocks.COARSE_DIRT) || state.is(Blocks.ROOTED_DIRT)
                || state.is(Blocks.DIRT_PATH);
    }

    private static boolean isCrop(BlockState state) {
        return state.getBlock() instanceof CropBlock || state.is(Blocks.NETHER_WART)
                || state.is(Blocks.COCOA) || state.is(Blocks.SWEET_BERRY_BUSH)
                || state.is(Blocks.MELON) || state.is(Blocks.PUMPKIN)
                || state.is(Blocks.SUGAR_CANE) || state.is(Blocks.CACTUS);
    }

    private static boolean fullyGrown(BlockState state) {
        if (state.getBlock() instanceof CropBlock crop) return crop.isMaxAge(state);
        if (state.hasProperty(net.minecraft.world.level.block.state.properties.BlockStateProperties.AGE_3)) {
            return state.getValue(net.minecraft.world.level.block.state.properties.BlockStateProperties.AGE_3) == 3;
        }
        if (state.hasProperty(net.minecraft.world.level.block.state.properties.BlockStateProperties.AGE_2)) {
            return state.getValue(net.minecraft.world.level.block.state.properties.BlockStateProperties.AGE_2) == 2;
        }
        return true;
    }

    private static int sugarCaneXpForBreak(net.minecraft.world.level.LevelAccessor world, BlockPos brokenPos) {
        int bottomY = brokenPos.getY();
        while (world.getBlockState(new BlockPos(brokenPos.getX(), bottomY - 1, brokenPos.getZ()))
                .is(Blocks.SUGAR_CANE)) bottomY--;

        int topY = brokenPos.getY();
        while (world.getBlockState(new BlockPos(brokenPos.getX(), topY + 1, brokenPos.getZ()))
                .is(Blocks.SUGAR_CANE)) topY++;

        if (topY - bottomY + 1 < 2) return 0;

        int xp = 0;
        for (int y = brokenPos.getY(); y <= topY; y++) {
            BlockPos part = new BlockPos(brokenPos.getX(), y, brokenPos.getZ());
            if (world.getBlockState(part).is(Blocks.SUGAR_CANE)
                    && NATURALLY_GROWN_SUGARCANE.contains(part)) xp++;
        }
        return xp;
    }

    private static void clearSugarCaneMarkersAbove(BlockPos pos) {
        NATURALLY_GROWN_SUGARCANE.remove(pos);
        for (int y = pos.getY() + 1; y <= pos.getY() + 16; y++) {
            NATURALLY_GROWN_SUGARCANE.remove(new BlockPos(pos.getX(), y, pos.getZ()));
        }
    }

    private static void harvestNearby(ServerLevel level, ServerPlayer player, BlockPos origin) {
        ItemStack held = player.getMainHandItem();
        int count = held.is(DatapackItems.GARDENERS_HOE) ? 2
                : held.is(DatapackItems.FARMERS_HOE) ? 5
                : held.is(DatapackItems.RANCHERS_HOE) ? 9 : 0;
        if (count == 0) return;
        int radius = held.is(DatapackItems.GARDENERS_HOE) ? 1 : 2;
        int harvested = 0;
        EXTRA_BREAKS.add(player.getUUID());
        try {
            for (int dx = -radius; dx <= radius && harvested < count; dx++) {
                for (int dz = -radius; dz <= radius && harvested < count; dz++) {
                    if (dx == 0 && dz == 0) continue;
                    BlockPos p = origin.offset(dx, 0, dz);
                    BlockState candidate = level.getBlockState(p);
                    if (isCrop(candidate) && fullyGrown(candidate)) {
                        int xp = candidate.is(Blocks.SUGAR_CANE) ? sugarCaneXpForBreak(level, p) : 1;
                        if (level.destroyBlock(p, true, player)) {
                            if (xp > 0) SkyblockPlayerState.get(player).addFarmingExperience(player, xp);
                            applyFarmingFortune(level, player, p);
                            clearSugarCaneMarkersAbove(p);
                            harvested++;
                        }
                    }
                }
            }
        } finally {
            EXTRA_BREAKS.remove(player.getUUID());
        }
    }

    private static void applyFarmingFortune(ServerLevel level, ServerPlayer player, BlockPos pos) {
        int fortune = SkyblockPlayerState.get(player).farmingFortune(player);
        int bonus = fortune / 50;
        for (int i = 0; i < fortune % 50; i++) if (player.getRandom().nextFloat() < 0.02F) bonus++;
        if (bonus <= 0) return;
        var drops = level.getEntitiesOfClass(ItemEntity.class, new AABB(pos).inflate(1.5),
                e -> e.isAlive() && e.tickCount <= 2 && e.getOwner() == null && !e.getItem().isEmpty());
        if (drops.isEmpty()) return;
        ItemEntity target = drops.get(0);
        ItemStack stack = target.getItem().copy();
        stack.grow(bonus);
        target.setItem(stack);
    }

    private static void chopTree(ServerLevel level, ServerPlayer player, BlockPos origin) {
        ArrayDeque<BlockPos> queue = new ArrayDeque<>();
        Set<BlockPos> visited = new HashSet<>();
        queue.add(origin);
        visited.add(origin);
        EXTRA_BREAKS.add(player.getUUID());
        try {
            while (!queue.isEmpty() && visited.size() <= 256) {
                BlockPos p = queue.removeFirst();
                for (Direction d : Direction.values()) {
                    BlockPos next = p.relative(d);
                    if (visited.contains(next) || next.distManhattan(origin) > 16) continue;
                    if (level.getBlockState(next).is(BlockTags.LOGS)) {
                        visited.add(next);
                        queue.addLast(next);
                    }
                }
                if (!p.equals(origin) && level.getBlockState(p).is(BlockTags.LOGS)) {
                    level.destroyBlock(p, true, player);
                }
            }
        } finally {
            EXTRA_BREAKS.remove(player.getUUID());
        }
    }
}
