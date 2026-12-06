package dev.hypixelcustomrecipe;

import net.minecraft.core.Registry;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.component.ItemLore;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockBehaviour;

/** Placeable altar used to summon Easy Boss. */
public final class EasyBossAltarBlock {
    private static final Identifier ID = Identifier.fromNamespaceAndPath("hypixel", "easy_boss_altar");
    public static final Block BLOCK;
    public static final Item ITEM;

    static {
        ResourceKey<Block> blockKey = ResourceKey.create(Registries.BLOCK, ID);
        ResourceKey<Item> itemKey = ResourceKey.create(Registries.ITEM, ID);
        BLOCK = Registry.register(BuiltInRegistries.BLOCK, blockKey,
                new Block(BlockBehaviour.Properties.of().setId(blockKey).strength(1.5F, 6.0F)));
        Item.Properties properties = new Item.Properties().setId(itemKey)
                .component(DataComponents.CUSTOM_NAME, ItemFormatting.name("Easy Boss Altar", ItemFormatting.rarityColor("easy_boss_altar")))
                .component(DataComponents.LORE, new ItemLore(java.util.List.of(
                        ItemFormatting.lore("Place to begin summoning Easy Boss."),
                        ItemFormatting.lore("Summoning takes 60 seconds."),
                        ItemFormatting.lore("Break the altar before time runs out to cancel."))))
                .component(DataComponents.ITEM_MODEL, ID);
        ITEM = Registry.register(BuiltInRegistries.ITEM, itemKey, new BlockItem(BLOCK, properties));
    }

    private EasyBossAltarBlock() {}
    public static void initialize() {}
}
