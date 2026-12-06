package dev.hypixelcustomrecipe;

import net.fabricmc.fabric.api.event.player.PlayerBlockBreakEvents;
import net.fabricmc.fabric.api.event.player.UseBlockCallback;
import net.minecraft.world.InteractionResult;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;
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
    private static final ConcurrentHashMap<BreakKey, Set<UUID>> DROP_SNAPSHOTS = new ConcurrentHashMap<>();

    private record BreakKey(UUID playerId, BlockPos pos) {}

    private FarmingHandler() {}

    public static void initialize() {
        PlayerBlockBreakEvents.BEFORE.register((world, player, pos, state, blockEntity) -> {
            if (!(player instanceof ServerPlayer sp)) return true;

            boolean customHoe = sp.getMainHandItem().is(DatapackItems.FARMERS_HOE)
                    || sp.getMainHandItem().is(DatapackItems.RANCHERS_HOE)
                    || sp.getMainHandItem().is(DatapackItems.GARDENERS_HOE);
            if (customHoe && state.getBlock() instanceof CropBlock crop && !crop.isMaxAge(state)) {
                return false;
            }

            if (EnchantmentSupport.level(sp, sp.getMainHandItem(), "delicate") > 0
                    && delicateProtects(state, world, pos)) {
                return false;
            }

            if (isCrop(state) && world instanceof ServerLevel level) {
                DROP_SNAPSHOTS.put(new BreakKey(sp.getUUID(), pos.immutable()),
                        snapshotDrops(level, dropArea(pos, state)));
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
            if (!(world instanceof ServerLevel level) || !(player instanceof ServerPlayer sp)) return;
            BreakKey key = new BreakKey(sp.getUUID(), pos.immutable());
            Set<UUID> before = DROP_SNAPSHOTS.remove(key);
            if (player.getAbilities().instabuild) return;

            if (isCrop(state)) {
                applyFarmingFortune(level, sp, pos, state, before == null ? Set.of() : before);
                int droppedItems = countFreshFarmingDrops(level, pos, state, before == null ? Set.of() : before);
                if (droppedItems > 0 && shouldAwardFarmingExperience(level, pos, state)) {
                    SkyblockPlayerState.get(sp).addFarmingExperience(sp, droppedItems);
                }
                autoPlant(level, sp, pos, state);
                if (!EXTRA_BREAKS.contains(sp.getUUID())) harvestNearby(level, sp, pos);
            }
            if (state.is(BlockTags.LOGS) && sp.getMainHandItem().is(DatapackItems.TREECAPITATOR)
                    && !EXTRA_BREAKS.contains(sp.getUUID())) chopTree(level, sp, pos);
        });
    }

    private static boolean delicateProtects(BlockState state, net.minecraft.world.level.LevelAccessor world, BlockPos pos) {
        if (state.getBlock() instanceof CropBlock crop && !crop.isMaxAge(state)) return true;
        if (state.is(Blocks.NETHER_WART)
                && state.getValue(net.minecraft.world.level.block.state.properties.BlockStateProperties.AGE_3) < 3) return true;
        if (state.is(Blocks.SWEET_BERRY_BUSH)
                && state.getValue(net.minecraft.world.level.block.state.properties.BlockStateProperties.AGE_3) < 3) return true;
        if (state.is(Blocks.COCOA)
                && state.getValue(net.minecraft.world.level.block.state.properties.BlockStateProperties.AGE_2) < 2) return true;
        if (state.is(Blocks.PUMPKIN_STEM) || state.is(Blocks.ATTACHED_PUMPKIN_STEM)
                || state.is(Blocks.MELON_STEM) || state.is(Blocks.ATTACHED_MELON_STEM)) return true;
        if (state.is(Blocks.SUGAR_CANE)) {
            return !world.getBlockState(pos.below()).is(Blocks.SUGAR_CANE);
        }
        return false;
    }

    private static Set<UUID> snapshotDrops(ServerLevel level, AABB area) {
        Set<UUID> result = new HashSet<>();
        for (ItemEntity item : level.getEntitiesOfClass(ItemEntity.class, area)) {
            if (item.isAlive()) result.add(item.getUUID());
        }
        return result;
    }

    private static AABB dropArea(BlockPos pos, BlockState state) {
        AABB area = new AABB(pos).inflate(1.5D);
        return state.is(Blocks.SUGAR_CANE) || state.is(Blocks.CACTUS)
                ? area.expandTowards(0.0D, 64.0D, 0.0D)
                : area;
    }

    private static int countFreshFarmingDrops(ServerLevel level, BlockPos pos, BlockState state, Set<UUID> existing) {
        int count = 0;
        for (ItemEntity item : level.getEntitiesOfClass(ItemEntity.class, dropArea(pos, state),
                entity -> entity.isAlive() && !existing.contains(entity.getUUID()) && !entity.getItem().isEmpty())) {
            if (SackHandler.isFarmingXpItem(item.getItem())) count = Math.addExact(count, item.getItem().getCount());
        }
        return count;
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

    /** Sugar cane only grants Farming XP when harvesting an upper segment. */
    private static boolean shouldAwardFarmingExperience(ServerLevel level, BlockPos pos, BlockState state) {
        return !state.is(Blocks.SUGAR_CANE) || level.getBlockState(pos.below()).is(Blocks.SUGAR_CANE);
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
                    if (isCrop(candidate) && fullyGrown(candidate)
                            && !(EnchantmentSupport.level(player, held, "delicate") > 0
                                && delicateProtects(candidate, level, p))) {
                        Set<UUID> before = snapshotDrops(level, dropArea(p, candidate));
                        if (level.destroyBlock(p, true, player)) {
                            AutoPickupHandler.collectFreshDrops(level, player, dropArea(p, candidate), before);
                            applyFarmingFortune(level, player, p, candidate, before);
                            int droppedItems = countFreshFarmingDrops(level, p, candidate, before);
                            if (droppedItems > 0 && shouldAwardFarmingExperience(level, p, candidate)) {
                                SkyblockPlayerState.get(player).addFarmingExperience(player, droppedItems);
                            }
                            autoPlant(level, player, p, candidate);
                            harvested++;
                        }
                    }
                }
            }
        } finally {
            EXTRA_BREAKS.remove(player.getUUID());
        }
    }

    private static void autoPlant(ServerLevel level, ServerPlayer player, BlockPos pos, BlockState harvested) {
        if (EnchantmentSupport.level(player, player.getMainHandItem(), "auto_plant") <= 0) return;
        Block crop = harvested.getBlock();
        Item seed = null;
        BlockState planted = null;
        if (crop == Blocks.WHEAT) { seed = Items.WHEAT_SEEDS; planted = Blocks.WHEAT.defaultBlockState(); }
        else if (crop == Blocks.CARROTS) { seed = Items.CARROT; planted = Blocks.CARROTS.defaultBlockState(); }
        else if (crop == Blocks.POTATOES) { seed = Items.POTATO; planted = Blocks.POTATOES.defaultBlockState(); }
        else if (crop == Blocks.BEETROOTS) { seed = Items.BEETROOT_SEEDS; planted = Blocks.BEETROOTS.defaultBlockState(); }
        else if (crop == Blocks.NETHER_WART) { seed = Items.NETHER_WART; planted = Blocks.NETHER_WART.defaultBlockState(); }
        else if (crop == Blocks.SUGAR_CANE) { seed = Items.SUGAR_CANE; planted = Blocks.SUGAR_CANE.defaultBlockState(); }
        else if (crop == Blocks.SWEET_BERRY_BUSH) { seed = Items.SWEET_BERRIES; planted = Blocks.SWEET_BERRY_BUSH.defaultBlockState(); }
        else if (crop == Blocks.CACTUS) { seed = Items.CACTUS; planted = Blocks.CACTUS.defaultBlockState(); }
        if (seed == null || planted == null || !level.getBlockState(pos).isAir()) return;
        BlockState ground = level.getBlockState(pos.below());
        boolean validGround = crop == Blocks.NETHER_WART
                ? ground.is(Blocks.SOUL_SAND)
                : crop == Blocks.SUGAR_CANE
                    ? isSugarCaneGround(level, pos)
                    : crop == Blocks.SWEET_BERRY_BUSH
                        ? (ground.is(BlockTags.DIRT) || ground.is(Blocks.FARMLAND))
                        : crop == Blocks.CACTUS
                    ? isCactusGround(level, pos)
                    : ground.is(Blocks.FARMLAND);
        if (!validGround) return;
        if (SackHandler.takeOneFarmingItem(player, seed)) level.setBlock(pos, planted, 3);
    }

    private static boolean isCactusGround(ServerLevel level, BlockPos pos) {
        BlockState ground = level.getBlockState(pos.below());
        if (!(ground.is(Blocks.SAND) || ground.is(Blocks.RED_SAND))) return false;
        for (Direction direction : Direction.Plane.HORIZONTAL) {
            if (!level.getBlockState(pos.relative(direction)).isAir()) return false;
        }
        return true;
    }

    private static boolean isSugarCaneGround(ServerLevel level, BlockPos pos) {
        BlockState ground = level.getBlockState(pos.below());
        if (!(ground.is(Blocks.SAND) || ground.is(Blocks.RED_SAND) || ground.is(Blocks.DIRT)
                || ground.is(Blocks.GRASS_BLOCK) || ground.is(Blocks.PODZOL) || ground.is(Blocks.COARSE_DIRT))) {
            return false;
        }
        for (Direction direction : Direction.Plane.HORIZONTAL) {
            if (level.getFluidState(pos.relative(direction)).is(net.minecraft.tags.FluidTags.WATER)
                    || level.getFluidState(pos.below().relative(direction)).is(net.minecraft.tags.FluidTags.WATER)) {
                return true;
            }
        }
        return false;
    }

    private static void applyFarmingFortune(ServerLevel level, ServerPlayer player, BlockPos pos, BlockState cropState, Set<UUID> existing) {
        int fortune = SkyblockPlayerState.get(player).farmingFortune(player);
        int bonus = fortune / 50;
        for (int i = 0; i < fortune % 50; i++) if (player.getRandom().nextFloat() < 0.02F) bonus++;
        if (bonus <= 0) return;
        var drops = level.getEntitiesOfClass(ItemEntity.class, dropArea(pos, cropState),
                e -> e.isAlive() && e.tickCount <= 2 && !existing.contains(e.getUUID())
                        && e.getOwner() == null && !e.getItem().isEmpty());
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
