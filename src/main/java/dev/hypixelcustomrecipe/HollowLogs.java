package dev.hypixelcustomrecipe;

import net.fabricmc.fabric.api.event.player.UseBlockCallback;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.RotatedPillarBlock;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

public final class HollowLogs {
    private static final String NAMESPACE = "hypixel";
    // Bamboo, poplar, and cherry are deliberately not part of the hollow-log set.
    private static final String[] WOOD_BLOCKS = {
            "oak_log", "spruce_log", "birch_log", "jungle_log", "acacia_log",
            "dark_oak_log", "mangrove_log", "pale_oak_log", "crimson_stem", "warped_stem"
    };
    private static final Map<String, Block> HOLLOW = new LinkedHashMap<>();
    private static final Map<String, Block> LARGE = new LinkedHashMap<>();
    public static Item WOOD_CHISEL;

    private HollowLogs() {}

    public static void initialize() {
        for (String sourcePath : WOOD_BLOCKS) {
            register(sourcePath);
            register("stripped_" + sourcePath);
        }
        registerWoodChisel();
        UseBlockCallback.EVENT.register(HollowLogs::onUseBlock);
    }

    private static void registerWoodChisel() {
        Identifier id = Identifier.fromNamespaceAndPath(NAMESPACE, "wood_chisel");
        ResourceKey<Item> key = ResourceKey.create(Registries.ITEM, id);
        WOOD_CHISEL = Registry.register(BuiltInRegistries.ITEM, key,
                new Item(new Item.Properties().setId(key).stacksTo(1)
                        .component(net.minecraft.core.component.DataComponents.ITEM_MODEL, id)));
    }

    private static void register(String sourcePath) {
        String hollowPath = "hollow_" + sourcePath;
        Identifier id = Identifier.fromNamespaceAndPath(NAMESPACE, hollowPath);
        ResourceKey<Block> blockKey = ResourceKey.create(Registries.BLOCK, id);
        ResourceKey<Item> itemKey = ResourceKey.create(Registries.ITEM, id);
        Block block = new HollowLogBlock(BlockBehaviour.Properties.of()
                .setId(blockKey).strength(2.0F, 3.0F)
                .sound(net.minecraft.world.level.block.SoundType.WOOD).noOcclusion());
        Registry.register(BuiltInRegistries.BLOCK, blockKey, block);
        BlockItem item = new BlockItem(block, new Item.Properties().setId(itemKey)
                .component(net.minecraft.core.component.DataComponents.ITEM_MODEL, id));
        Registry.register(BuiltInRegistries.ITEM, itemKey, item);
        HOLLOW.put(sourcePath, block);

        // This block intentionally has no BlockItem: it cannot be obtained from
        // creative inventory or /give. It is created only by combining four logs.
        String largePath = hollowPath + "_large";
        Identifier largeId = Identifier.fromNamespaceAndPath(NAMESPACE, largePath);
        ResourceKey<Block> largeKey = ResourceKey.create(Registries.BLOCK, largeId);
        Block large = new LargeHollowLogBlock(BlockBehaviour.Properties.of()
                .setId(largeKey).strength(2.0F, 3.0F)
                .sound(net.minecraft.world.level.block.SoundType.WOOD).noOcclusion());
        Registry.register(BuiltInRegistries.BLOCK, largeKey, large);
        LARGE.put(sourcePath, large);
    }

    private static InteractionResult onUseBlock(Player player, Level level,
                                                  net.minecraft.world.InteractionHand hand,
                                                  BlockHitResult hit) {
        ItemStack tool = player.getItemInHand(hand);
        if (tool.getItem() != WOOD_CHISEL) return InteractionResult.PASS;
        BlockPos pos = hit.getBlockPos();
        BlockState oldState = level.getBlockState(pos);
        Identifier oldId = BuiltInRegistries.BLOCK.getKey(oldState.getBlock());
        if (!"minecraft".equals(oldId.getNamespace())) return InteractionResult.PASS;
        Block hollow = HOLLOW.get(oldId.getPath());
        if (hollow == null) return InteractionResult.PASS;
        if (level.isClientSide()) return InteractionResult.SUCCESS;

        Direction.Axis axis = oldState.hasProperty(BlockStateProperties.AXIS)
                ? oldState.getValue(BlockStateProperties.AXIS) : Direction.Axis.Y;
        BlockState hollowState = hollow.defaultBlockState().setValue(RotatedPillarBlock.AXIS, axis);
        if (!level.setBlock(pos, hollowState, Block.UPDATE_ALL)) return InteractionResult.FAIL;

        tryAssembleLarge(level, pos, hollow, LARGE.get(oldId.getPath()), axis);

        ItemStack reward = new ItemStack(planksFor(oldId.getPath()), 3);
        if (!player.getInventory().add(reward)) player.drop(reward, false);
        return InteractionResult.SUCCESS;
    }

    /**
     * A large hollow log is a 2x2 bundle of four matching hollow logs. The
     * square is perpendicular to the log axis, so the same recipe works for
     * X, Y, and Z oriented logs. Every constituent must already be hollow.
     */
    private static void tryAssembleLarge(Level level, BlockPos carvedPos, Block hollow,
                                         Block large, Direction.Axis axis) {
        if (large == null) return;
        for (int a = -1; a <= 0; a++) {
            for (int b = -1; b <= 0; b++) {
                BlockPos origin = crossSectionOffset(carvedPos, axis, a, b);
                List<BlockPos> pieces = List.of(
                        origin,
                        crossSectionOffset(origin, axis, 1, 0),
                        crossSectionOffset(origin, axis, 0, 1),
                        crossSectionOffset(origin, axis, 1, 1));
                boolean matches = true;
                for (BlockPos piece : pieces) {
                    BlockState state = level.getBlockState(piece);
                    if (state.getBlock() != hollow
                            || state.getValue(RotatedPillarBlock.AXIS) != axis) {
                        matches = false;
                        break;
                    }
                }
                if (!matches) continue;

                BlockState largeState = large.defaultBlockState()
                        .setValue(RotatedPillarBlock.AXIS, axis);
                if (!level.setBlock(origin, largeState, Block.UPDATE_ALL)) return;
                for (BlockPos piece : pieces) {
                    if (!piece.equals(origin)) {
                        level.setBlock(piece, net.minecraft.world.level.block.Blocks.AIR.defaultBlockState(),
                                Block.UPDATE_ALL);
                    }
                }
                return;
            }
        }
    }

    private static BlockPos crossSectionOffset(BlockPos pos, Direction.Axis axis, int a, int b) {
        return switch (axis) {
            case X -> pos.offset(0, a, b);
            case Y -> pos.offset(a, 0, b);
            case Z -> pos.offset(a, b, 0);
        };
    }

    private static Item planksFor(String sourcePath) {
        String wood = sourcePath.replace("stripped_", "");
        if (wood.endsWith("_log")) wood = wood.substring(0, wood.length() - 4);
        else if (wood.endsWith("_stem")) wood = wood.substring(0, wood.length() - 5);
        return switch (wood) {
            case "oak" -> Items.OAK_PLANKS;
            case "spruce" -> Items.SPRUCE_PLANKS;
            case "birch" -> Items.BIRCH_PLANKS;
            case "jungle" -> Items.JUNGLE_PLANKS;
            case "acacia" -> Items.ACACIA_PLANKS;
            case "dark_oak" -> Items.DARK_OAK_PLANKS;
            case "mangrove" -> Items.MANGROVE_PLANKS;
            case "pale_oak" -> Items.PALE_OAK_PLANKS;
            case "crimson" -> Items.CRIMSON_PLANKS;
            case "warped" -> Items.WARPED_PLANKS;
            default -> Items.AIR;
        };
    }

    private static class HollowLogBlock extends RotatedPillarBlock {
        private static final VoxelShape X_SHAPE = tubeX();
        private static final VoxelShape Y_SHAPE = tubeY();
        private static final VoxelShape Z_SHAPE = tubeZ();

        private HollowLogBlock(Properties properties) {
            super(properties);
        }

        @Override
        protected VoxelShape getShape(BlockState state, net.minecraft.world.level.BlockGetter world,
                                      BlockPos pos, CollisionContext context) {
            return shape(state);
        }

        @Override
        protected VoxelShape getCollisionShape(BlockState state, net.minecraft.world.level.BlockGetter world,
                                               BlockPos pos, CollisionContext context) {
            Direction.Axis axis = state.getValue(RotatedPillarBlock.AXIS);
            Entity entity = context.getEntity();
            // A normal horizontal hollow log is a crawlspace, not an automatic
            // crawling trigger. Standing players collide with it; only players
            // who are already in the swimming/crawling pose can enter it.
            if (entity instanceof Player player && axis != Direction.Axis.Y
                    && player.getPose() != Pose.SWIMMING) {
                return Shapes.block();
            }
            // Other entities cannot use the single-log crawlspace.
            if (entity != null && !(entity instanceof Player)) return Shapes.block();
            return shape(state);
        }

        private static VoxelShape shape(BlockState state) {
            return switch (state.getValue(RotatedPillarBlock.AXIS)) {
                case X -> X_SHAPE;
                case Y -> Y_SHAPE;
                case Z -> Z_SHAPE;
            };
        }

        private static VoxelShape tubeX() {
            return Shapes.or(Shapes.box(0,0,0,1,0.125,1), Shapes.box(0,0.875,0,1,1,1),
                    Shapes.box(0,0.125,0,1,0.875,0.125), Shapes.box(0,0.125,0,1,0.875,0.875));
        }
        private static VoxelShape tubeY() {
            return Shapes.or(Shapes.box(0,0,0,0.125,1,1), Shapes.box(0.875,0,0,1,1,1),
                    Shapes.box(0.125,0,0,0.875,1,0.125), Shapes.box(0.125,0,0.875,0.875,1,1));
        }
        private static VoxelShape tubeZ() {
            return Shapes.or(Shapes.box(0,0,0,0.125,1,1), Shapes.box(0.875,0,0,1,1,1),
                    Shapes.box(0.125,0,0,0.875,0.125,1), Shapes.box(0.125,0.875,0,0.875,1,1));
        }
    }

    private static final class LargeHollowLogBlock extends RotatedPillarBlock {
        private static final VoxelShape X_SHAPE = ringX();
        private static final VoxelShape Y_SHAPE = ringY();
        private static final VoxelShape Z_SHAPE = ringZ();

        private LargeHollowLogBlock(Properties properties) {
            super(properties);
        }

        @Override
        protected VoxelShape getShape(BlockState state, net.minecraft.world.level.BlockGetter world,
                                      BlockPos pos, CollisionContext context) {
            return shape(state);
        }

        @Override
        protected VoxelShape getCollisionShape(BlockState state, net.minecraft.world.level.BlockGetter world,
                                               BlockPos pos, CollisionContext context) {
            Entity entity = context.getEntity();
            if (entity != null && fitsLargeOpening(entity, pos, state.getValue(RotatedPillarBlock.AXIS))) {
                return Shapes.empty();
            }
            return shape(state);
        }

        private static boolean fitsLargeOpening(Entity entity, BlockPos pos, Direction.Axis axis) {
            AABB box = entity.getBoundingBox();
            if (box.getXsize() > 2.0 || box.getYsize() > 2.0 || box.getZsize() > 2.0) return false;
            // The opening is two blocks high and two blocks wide. Test the
            // complete hitbox, not just the entity's center point.
            return switch (axis) {
                case X -> box.minY >= pos.getY() && box.maxY <= pos.getY() + 2.0
                        && box.minZ >= pos.getZ() && box.maxZ <= pos.getZ() + 2.0;
                case Y -> box.minX >= pos.getX() && box.maxX <= pos.getX() + 2.0
                        && box.minZ >= pos.getZ() && box.maxZ <= pos.getZ() + 2.0;
                case Z -> box.minX >= pos.getX() && box.maxX <= pos.getX() + 2.0
                        && box.minY >= pos.getY() && box.maxY <= pos.getY() + 2.0;
            };
        }

        private static VoxelShape shape(BlockState state) {
            return switch (state.getValue(RotatedPillarBlock.AXIS)) {
                case X -> X_SHAPE;
                case Y -> Y_SHAPE;
                case Z -> Z_SHAPE;
            };
        }

        private static VoxelShape ringX() {
            return Shapes.or(Shapes.box(0,0,0,1,0.125,2), Shapes.box(0,1.875,0,1,2,2),
                    Shapes.box(0,0.125,0,1,1.875,0.125), Shapes.box(0,0.125,1.875,1,1.875,2));
        }
        private static VoxelShape ringY() {
            return Shapes.or(Shapes.box(0,0,0,0.125,1,2), Shapes.box(1.875,0,0,2,1,2),
                    Shapes.box(0.125,0,0,1.875,1,0.125), Shapes.box(0.125,0,1.875,1.875,1,2));
        }
        private static VoxelShape ringZ() {
            return Shapes.or(Shapes.box(0,0,0,0.125,2,1), Shapes.box(1.875,0,0,2,2,1),
                    Shapes.box(0.125,0,0,1.875,0.125,1), Shapes.box(0.125,1.875,0,1.875,2,1));
        }
    }
}
