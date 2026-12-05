package dev.hypixelcustomrecipe;

import eu.pb4.polymer.core.api.item.SimplePolymerItem;
import net.minecraft.core.Registry;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockBehaviour;

/** Initial Mithril content: ore, raw Mithril, and Mithril ingot. */
public final class MithrilItems {
    private static final String NS = "hypixel";
    public static final Item RAW_MITHRIL = registerItem("raw_mithril", Items.RAW_IRON);
    public static final Item MITHRIL_INGOT = registerItem("mithril_ingot", Items.IRON_INGOT);
    public static final Block MITHRIL_ORE = registerOre();

    private MithrilItems() {}

    private static Item registerItem(String path, Item fallback) {
        Identifier id = Identifier.fromNamespaceAndPath(NS, path);
        ResourceKey<Item> key = ResourceKey.create(Registries.ITEM, id);
        Item.Properties properties = new Item.Properties().setId(key).stacksTo(64)
                .component(DataComponents.ITEM_MODEL, id);
        return Registry.register(BuiltInRegistries.ITEM, key, new SimplePolymerItem(properties, fallback));
    }

    private static Block registerOre() {
        Identifier id = Identifier.fromNamespaceAndPath(NS, "mithril_ore");
        ResourceKey<Block> blockKey = ResourceKey.create(Registries.BLOCK, id);
        ResourceKey<Item> itemKey = ResourceKey.create(Registries.ITEM, id);
        Block block = new Block(BlockBehaviour.Properties.of().setId(blockKey).strength(3.0F, 6.0F));
        Registry.register(BuiltInRegistries.BLOCK, blockKey, block);
        Item.Properties properties = new Item.Properties().setId(itemKey).component(DataComponents.ITEM_MODEL, id);
        Registry.register(BuiltInRegistries.ITEM, itemKey, new BlockItem(block, properties));
        return block;
    }

    public static void initialize() {}
}
