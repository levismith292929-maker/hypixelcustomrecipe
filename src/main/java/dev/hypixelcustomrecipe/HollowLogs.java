package dev.hypixelcustomrecipe;

import net.fabricmc.fabric.api.event.player.UseBlockCallback;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.IntegerProperty;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.InteractionResult;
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
    public static Item WOOD_CHISEL;
    private static final IntegerProperty CORNER = IntegerProperty.create("corner", 0, 4);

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

        // The large form uses four corner states of this same block. There is
        // deliberately no separate large-log block or item.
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

        // Give immediate client-side feedback that the chisel interaction was recognized.
        if (level.isClientSide()) {
            // Emit particles over all six faces, not only around the horizontal sides.
            // Each face gets a small 3x3 spread, with velocity directed outward.
            for (Direction face : Direction.values()) {
                for (int u = 0; u < 3; u++) {
                    for (int v = 0; v < 3; v++) {
                        double a = 0.18 + u * 0.32;
                        double b = 0.18 + v * 0.32;
                        double x = pos.getX() + 0.5;
                        double y = pos.getY() + 0.5;
                        double z = pos.getZ() + 0.5;
                        switch (face.getAxis()) {
                            case X -> { x = pos.getX() + (face.getAxisDirection() == Direction.AxisDirection.POSITIVE ? 1.01 : -0.01); y = pos.getY() + a; z = pos.getZ() + b; }
                            case Y -> { y = pos.getY() + (face.getAxisDirection() == Direction.AxisDirection.POSITIVE ? 1.01 : -0.01); x = pos.getX() + a; z = pos.getZ() + b; }
                            case Z -> { z = pos.getZ() + (face.getAxisDirection() == Direction.AxisDirection.POSITIVE ? 1.01 : -0.01); x = pos.getX() + a; y = pos.getY() + b; }
                        }
                        level.addParticle(ParticleTypes.COMPOSTER, x, y, z,
                                face.getStepX() * 0.025, face.getStepY() * 0.025, face.getStepZ() * 0.025);
                    }
                }
            }
            return InteractionResult.SUCCESS;
        }

        Direction.Axis axis = oldState.hasProperty(BlockStateProperties.AXIS)
                ? oldState.getValue(BlockStateProperties.AXIS) : Direction.Axis.Y;
        BlockState hollowState = hollow.defaultBlockState().setValue(RotatedPillarBlock.AXIS, axis);
        if (!level.setBlock(pos, hollowState, Block.UPDATE_ALL)) return InteractionResult.FAIL;

        tryAssembleLarge(level, pos, hollow, axis);

        ItemStack reward = new ItemStack(planksFor(oldId.getPath()), 3);
        if (!player.getInventory().add(reward)) player.drop(reward, false);
        return InteractionResult.SUCCESS;
    }

    /**
     * Four individually chiselled logs of the exact same block type and axis
     * become four corner states. Each corner is still the ordinary hollow-log
     * block, so mining it drops a normal hollow log.
     */
    private static void tryAssembleLarge(Level level, BlockPos carvedPos, Block hollow,
                                         Direction.Axis axis) {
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
                            || state.getValue(RotatedPillarBlock.AXIS) != axis
                            || state.getValue(CORNER) != 0) {
                        matches = false;
                        break;
                    }
                }
                if (!matches) continue;
                for (int aPart = 0; aPart <= 1; aPart++) {
                    for (int bPart = 0; bPart <= 1; bPart++) {
                        BlockPos piece = crossSectionOffset(origin, axis, aPart, bPart);
                        BlockState state = level.getBlockState(piece);
                        level.setBlock(piece, state.setValue(CORNER,
                                cornerForPosition(axis, aPart, bPart)), Block.UPDATE_ALL);
                    }
                }
                return;
            }
        }
    }

    // corner values 1..4 encode quarter-turns 0, 90, 180 and 270 degrees
    // around the log axis. The mapping makes the two solid sides face outward.
    private static int cornerForPosition(Direction.Axis axis, int a, int b) {
        if (axis == Direction.Axis.X) {
            if (a == 0 && b == 0) return 1;
            if (a == 1 && b == 0) return 2;
            if (a == 1 && b == 1) return 3;
            return 4;
        }
        if (a == 1 && b == 0) return 1;
        if (a == 1 && b == 1) return 2;
        if (a == 0 && b == 1) return 3;
        return 4;
    }

    private static void dismantleLarge(Level level, BlockPos removedPos, BlockState removedState) {
        Direction.Axis axis = removedState.getValue(RotatedPillarBlock.AXIS);
        for (int a = -1; a <= 0; a++) {
            for (int b = -1; b <= 0; b++) {
                BlockPos origin = crossSectionOffset(removedPos, axis, a, b);
                List<BlockPos> pieces = List.of(
                        origin,
                        crossSectionOffset(origin, axis, 1, 0),
                        crossSectionOffset(origin, axis, 0, 1),
                        crossSectionOffset(origin, axis, 1, 1));
                boolean matches = true;
                for (int pa = 0; pa <= 1 && matches; pa++) {
                    for (int pb = 0; pb <= 1; pb++) {
                        BlockPos piece = crossSectionOffset(origin, axis, pa, pb);
                        BlockState state = piece.equals(removedPos) ? removedState : level.getBlockState(piece);
                        if (state.getBlock() != removedState.getBlock()
                                || state.getValue(RotatedPillarBlock.AXIS) != axis
                                || state.getValue(CORNER) != cornerForPosition(axis, pa, pb)) {
                            matches = false;
                            break;
                        }
                    }
                }
                if (!matches) continue;
                for (BlockPos piece : pieces) {
                    if (piece.equals(removedPos)) continue;
                    BlockState state = level.getBlockState(piece);
                    if (state.getBlock() == removedState.getBlock()) {
                        level.setBlock(piece, state.setValue(CORNER, 0), Block.UPDATE_ALL);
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
            registerDefaultState(defaultBlockState().setValue(CORNER, 0));
        }

        @Override
        protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
            super.createBlockStateDefinition(builder);
            builder.add(CORNER);
        }

        @Override
        protected void affectNeighborsAfterRemoval(BlockState state, ServerLevel level,
                                                   BlockPos pos, boolean movedByPiston) {
            if (state.getValue(CORNER) > 0) {
                dismantleLarge(level, pos, state);
            }
            super.affectNeighborsAfterRemoval(state, level, pos, movedByPiston);
        }

        @Override
        protected VoxelShape getShape(BlockState state, net.minecraft.world.level.BlockGetter world,
                                      BlockPos pos, CollisionContext context) {
            return state.getValue(CORNER) == 0 ? regularShape(state) : cornerShape(state);
        }

        // Keep the interaction/targeting outline aligned with the actual hollow-log shape.
        // A full-block interaction shape makes the empty center and the unused half of
        // an assembled corner behave as though solid, even though collision is only on
        // the two narrow corner edges.
        @Override
        protected VoxelShape getInteractionShape(BlockState state, net.minecraft.world.level.BlockGetter world,
                                                  BlockPos pos) {
            return state.getValue(CORNER) == 0 ? regularShape(state) : cornerShape(state);
        }

        @Override
        protected VoxelShape getCollisionShape(BlockState state, net.minecraft.world.level.BlockGetter world,
                                               BlockPos pos, CollisionContext context) {
            return state.getValue(CORNER) == 0 ? regularShape(state) : cornerShape(state);
        }

        private static VoxelShape regularShape(BlockState state) {
            return switch (state.getValue(RotatedPillarBlock.AXIS)) {
                case X -> X_SHAPE;
                case Y -> Y_SHAPE;
                case Z -> Z_SHAPE;
            };
        }

        private static VoxelShape cornerShape(BlockState state) {
            Direction.Axis axis = state.getValue(RotatedPillarBlock.AXIS);
            int rotation = state.getValue(CORNER) - 1;
            Direction first;
            Direction second;
            switch (rotation) {
                case 0 -> { first = Direction.EAST; second = Direction.DOWN; }
                case 1 -> { first = Direction.UP; second = Direction.EAST; }
                case 2 -> { first = Direction.WEST; second = Direction.UP; }
                default -> { first = Direction.DOWN; second = Direction.WEST; }
            }
            first = mapCornerDirection(axis, first);
            second = mapCornerDirection(axis, second);
            return Shapes.or(edgeShape(first), edgeShape(second));
        }

        private static Direction mapCornerDirection(Direction.Axis axis, Direction local) {
            if (axis == Direction.Axis.Z) return local;
            if (axis == Direction.Axis.Y) {
                return switch (local) {
                    case UP -> Direction.SOUTH;
                    case DOWN -> Direction.NORTH;
                    default -> local;
                };
            }
            return switch (local) {
                case EAST -> Direction.NORTH;
                case WEST -> Direction.SOUTH;
                default -> local;
            };
        }

        private static VoxelShape edgeShape(Direction edge) {
            return switch (edge) {
                case WEST -> Shapes.box(0, 0, 0, 0.125, 1, 1);
                case EAST -> Shapes.box(0.875, 0, 0, 1, 1, 1);
                case DOWN -> Shapes.box(0, 0, 0, 1, 0.125, 1);
                case UP -> Shapes.box(0, 0.875, 0, 1, 1, 1);
                case NORTH -> Shapes.box(0, 0, 0, 1, 1, 0.125);
                case SOUTH -> Shapes.box(0, 0, 0.875, 1, 1, 1);
            };
        }

        private static VoxelShape tubeX() {
            return Shapes.or(Shapes.box(0,0,0,1,0.125,1), Shapes.box(0,0.875,0,1,1,1),
                    Shapes.box(0,0.125,0,1,0.875,0.125), Shapes.box(0,0.125,0.875,1,0.875,1));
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
}
