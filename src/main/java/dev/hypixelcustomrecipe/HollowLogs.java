package dev.hypixelcustomrecipe;

import net.fabricmc.fabric.api.event.player.UseBlockCallback;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.AxeItem;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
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
    // Cherry is intentionally excluded. Crimson and warped use their vanilla stem IDs.
    private static final String[] WOOD_BLOCKS = {
            "oak_log", "spruce_log", "birch_log", "jungle_log", "acacia_log",
            "dark_oak_log", "mangrove_log", "pale_oak_log", "bamboo_block", "poplar_log", "crimson_stem", "warped_stem"
    };
    private static final Map<String, Block> HOLLOW = new LinkedHashMap<>();

    private HollowLogs() {}

    public static void initialize() {
        for (String sourcePath : WOOD_BLOCKS) {
            register(sourcePath);
            register("stripped_" + sourcePath);
        }
        UseBlockCallback.EVENT.register(HollowLogs::onUseBlock);
        ServerTickEvents.END_SERVER_TICK.register(server -> {
            for (ServerPlayer player : server.getPlayerList().getPlayers()) {
                updateCrawlPose(player);
            }
        });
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
        BlockState hollowState = hollow.defaultBlockState().setValue(BlockStateProperties.AXIS, axis);
        if (!level.setBlock(pos, hollowState, Block.UPDATE_ALL)) return InteractionResult.FAIL;

        ItemStack reward = new ItemStack(planksFor(oldId.getPath()), 3);
        if (!player.getInventory().add(reward)) player.drop(reward, false);
        return InteractionResult.SUCCESS;
    }

    private static Item planksFor(String sourcePath) {
        String wood = sourcePath.replace("stripped_", "");
        if (wood.endsWith("_log")) wood = wood.substring(0, wood.length() - 4);
        else if (wood.endsWith("_stem")) wood = wood.substring(0, wood.length() - 5);
        else if (wood.endsWith("_block")) wood = wood.substring(0, wood.length() - 6);
        return switch (wood) {
            case "oak" -> Items.OAK_PLANKS;
            case "spruce" -> Items.SPRUCE_PLANKS;
            case "birch" -> Items.BIRCH_PLANKS;
            case "jungle" -> Items.JUNGLE_PLANKS;
            case "acacia" -> Items.ACACIA_PLANKS;
            case "dark_oak" -> Items.DARK_OAK_PLANKS;
            case "mangrove" -> Items.MANGROVE_PLANKS;
            case "pale_oak" -> Items.PALE_OAK_PLANKS;
            case "bamboo" -> Items.BAMBOO_PLANKS;
            case "poplar" -> BuiltInRegistries.ITEM.get(Identifier.fromNamespaceAndPath("minecraft", "poplar_planks")).map(reference -> reference.value()).orElse(Items.AIR);
            case "crimson" -> Items.CRIMSON_PLANKS;
            case "warped" -> Items.WARPED_PLANKS;
            default -> Items.AIR;
        };
    }

    private static void updateCrawlPose(ServerPlayer player) {
        // Regular hollow logs never initiate crawling. Their collision opening is
        // low enough that only a player already in the swimming/crawl pose can enter.
        // This tick handler only restores the player's standing pose after leaving.
        boolean insideHorizontalHollowLog = false;
        BlockPos origin = player.blockPosition();
        for (BlockPos pos : BlockPos.betweenClosed(origin.offset(-1, -1, -1), origin.offset(1, 1, 1))) {
            BlockState state = player.level().getBlockState(pos);
            if (!(state.getBlock() instanceof HollowLogBlock)) continue;
            Direction.Axis axis = state.getValue(BlockStateProperties.AXIS);
            if (axis == Direction.Axis.Y) continue;

            double verticalOffset = Math.abs(player.getY() - pos.getY());
            double acrossOffset = axis == Direction.Axis.X
                    ? Math.abs(player.getZ() - (pos.getZ() + 0.5))
                    : Math.abs(player.getX() - (pos.getX() + 0.5));
            double alongOffset = axis == Direction.Axis.X
                    ? Math.abs(player.getX() - (pos.getX() + 0.5))
                    : Math.abs(player.getZ() - (pos.getZ() + 0.5));
            if (verticalOffset < 0.8 && acrossOffset < 0.3 && alongOffset < 1.25) {
                insideHorizontalHollowLog = true;
                break;
            }
        }

        if (!insideHorizontalHollowLog && !player.isInWater() && !player.isFallFlying()
                && player.getPose() == Pose.SWIMMING) {
            player.setSwimming(false);
            player.setPose(Pose.STANDING);
        }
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
