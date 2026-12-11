package dev.hypixelcustomrecipe;

import net.fabricmc.fabric.api.event.player.UseBlockCallback;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.AxeItem;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.EnumProperty;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

import java.util.LinkedHashMap;
import java.util.Map;

public final class HollowLogs {
    private static final String NAMESPACE = "hypixel";
    private static final String[] WOODS = {
            "oak", "spruce", "birch", "jungle", "acacia", "dark_oak",
            "mangrove", "cherry", "pale_oak", "crimson", "warped"
    };
    private static final Map<String, Block> HOLLOW = new LinkedHashMap<>();

    private HollowLogs() {}

    public static void initialize() {
        for (String wood : WOODS) {
            register(wood, false);
            register(wood, true);
        }
        UseBlockCallback.EVENT.register(HollowLogs::onUseBlock);
    }

    private static void register(String wood, boolean stripped) {
        String sourcePath = (stripped ? "stripped_" : "") + wood + "_log";
        String hollowPath = "hollow_" + sourcePath;
        Block block = registerBlock(hollowPath);
        HOLLOW.put(sourcePath, block);
    }

    private static Block registerBlock(String path) {
        Identifier id = Identifier.fromNamespaceAndPath(NAMESPACE, path);
        ResourceKey<Block> blockKey = ResourceKey.create(Registries.BLOCK, id);
        ResourceKey<Item> itemKey = ResourceKey.create(Registries.ITEM, id);
        Block block = new HollowLogBlock(BlockBehaviour.Properties.of()
                .setId(blockKey).strength(2.0F, 3.0F).sound(net.minecraft.world.level.block.SoundType.WOOD).noOcclusion());
        Registry.register(BuiltInRegistries.BLOCK, blockKey, block);
        BlockItem item = new BlockItem(block, new Item.Properties().setId(itemKey)
                .component(net.minecraft.core.component.DataComponents.ITEM_MODEL, id));
        Registry.register(BuiltInRegistries.ITEM, itemKey, item);
        return block;
    }

    private static InteractionResult onUseBlock(Player player, Level level,
                                                  net.minecraft.world.InteractionHand hand,
                                                  BlockHitResult hit) {
        if (!player.isShiftKeyDown()) return InteractionResult.PASS;
        ItemStack tool = player.getItemInHand(hand);
        if (!(tool.getItem() instanceof AxeItem)) return InteractionResult.PASS;
        BlockPos pos = hit.getBlockPos();
        BlockState oldState = level.getBlockState(pos);
        Identifier oldId = BuiltInRegistries.BLOCK.getKey(oldState.getBlock());
        if (!"minecraft".equals(oldId.getNamespace())) return InteractionResult.PASS;
        Block hollow = HOLLOW.get(oldId.getPath());
        if (hollow == null) return InteractionResult.PASS;
        if (level.isClientSide()) return InteractionResult.SUCCESS;

        Direction.Axis axis = oldState.hasProperty(BlockStateProperties.AXIS)
                ? oldState.getValue(BlockStateProperties.AXIS) : Direction.Axis.Y;
        BlockState hollowState = hollow.defaultBlockState()
                .setValue(BlockStateProperties.AXIS, axis);
        if (!level.setBlock(pos, hollowState, Block.UPDATE_ALL)) return InteractionResult.FAIL;

        String wood = oldId.getPath().replace("stripped_", "").replace("_log", "");
        Item planks = switch (wood) {
            case "oak" -> Items.OAK_PLANKS;
            case "spruce" -> Items.SPRUCE_PLANKS;
            case "birch" -> Items.BIRCH_PLANKS;
            case "jungle" -> Items.JUNGLE_PLANKS;
            case "acacia" -> Items.ACACIA_PLANKS;
            case "dark_oak" -> Items.DARK_OAK_PLANKS;
            case "mangrove" -> Items.MANGROVE_PLANKS;
            case "cherry" -> Items.CHERRY_PLANKS;
            case "pale_oak" -> Items.PALE_OAK_PLANKS;
            case "crimson" -> Items.CRIMSON_PLANKS;
            case "warped" -> Items.WARPED_PLANKS;
            default -> Items.AIR;
        };
        ItemStack reward = new ItemStack(planks, 3);
        if (!player.getInventory().add(reward)) {
            player.drop(reward, false);
        }
        return InteractionResult.SUCCESS;
    }

    private static final class HollowLogBlock extends Block {
        private static final EnumProperty<Direction.Axis> AXIS = BlockStateProperties.AXIS;
        private static final VoxelShape X_SHAPE = tubeX();
        private static final VoxelShape Y_SHAPE = tubeY();
        private static final VoxelShape Z_SHAPE = tubeZ();

        private HollowLogBlock(Properties properties) {
            super(properties);
            registerDefaultState(defaultBlockState().setValue(AXIS, Direction.Axis.Y));
        }

        @Override
        protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
            builder.add(AXIS);
        }

        @Override
        protected VoxelShape getShape(BlockState state, net.minecraft.world.level.BlockGetter world,
                                      BlockPos pos, CollisionContext context) {
            return shape(state);
        }

        @Override
        protected VoxelShape getCollisionShape(BlockState state, net.minecraft.world.level.BlockGetter world,
                                               BlockPos pos, CollisionContext context) {
            return shape(state);
        }

        private static VoxelShape shape(BlockState state) {
            return switch (state.getValue(AXIS)) {
                case X -> X_SHAPE;
                case Y -> Y_SHAPE;
                case Z -> Z_SHAPE;
            };
        }

        private static VoxelShape tubeX() {
            return Shapes.or(Shapes.box(0,0,0,1,0.125,1), Shapes.box(0,0.875,0,1,1,1), Shapes.box(0,0.125,0,1,0.875,0.125), Shapes.box(0,0.125,0.875,1,0.875,1));
        }
        private static VoxelShape tubeY() {
            return Shapes.or(Shapes.box(0,0,0.0,1,1,0.125), Shapes.box(0,0,0.875,1,1,1), Shapes.box(0,0,0.125,0.125,1,0.875), Shapes.box(0.875,0,0.125,1,1,0.875));
        }
        private static VoxelShape tubeZ() {
            return Shapes.or(Shapes.box(0,0,0,1,0.125,1), Shapes.box(0,0.875,0,1,1,1), Shapes.box(0,0.125,0,0.125,0.875,1), Shapes.box(0.875,0.125,0,1,0.875,1));
        }
    }
}
