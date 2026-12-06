package dev.hypixelcustomrecipe;

import net.minecraft.world.Container;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;

/**
 * Retained as a compatibility shim for the crafting-menu mixin.
 * Enchanted Diamond bulk crafting has been replaced by the normal Compact
 * Diamond and Compact Diamond Block datapack recipes.
 */
public final class BulkDiamondCrafting {
    private BulkDiamondCrafting() {}

    public static ItemStack getResult(Container input) {
        return ItemStack.EMPTY;
    }

    public static boolean shouldHandle(Container input) {
        return false;
    }

    public static boolean isBulkOutput(Item output) {
        return false;
    }

    public static void consumeExtra(Container input, Item output) {
        // No bulk enchanted-diamond recipe remains.
    }
}
