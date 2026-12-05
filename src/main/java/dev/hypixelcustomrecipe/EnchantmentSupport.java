package dev.hypixelcustomrecipe;

import net.minecraft.core.Holder;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.enchantment.Enchantment;
import net.minecraft.world.item.enchantment.EnchantmentHelper;

/** Shared lookup for the mod's data-driven custom enchantments. */
public final class EnchantmentSupport {
    private static final String NAMESPACE = "hypixelcustomrecipe";

    private EnchantmentSupport() {}

    public static int level(ServerPlayer player, ItemStack stack, String enchantment) {
        if (stack.isEmpty()) return 0;
        var registry = player.registryAccess().lookupOrThrow(Registries.ENCHANTMENT);
        Holder<Enchantment> holder = registry.get(Identifier.fromNamespaceAndPath(NAMESPACE, enchantment))
                .orElse(null);
        return holder == null ? 0 : EnchantmentHelper.getItemEnchantmentLevel(holder, stack);
    }

    public static int level(ServerPlayer player, String enchantment) {
        return level(player, player.getMainHandItem(), enchantment);
    }
}
