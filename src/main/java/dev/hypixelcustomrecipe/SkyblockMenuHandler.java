package dev.hypixelcustomrecipe;

import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.network.chat.Component;
import net.minecraft.world.SimpleMenuProvider;
import net.minecraft.world.inventory.ChestMenu;
import net.minecraft.world.inventory.ContainerInput;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.ItemLore;
import net.minecraft.world.item.component.ResolvableProfile;
import net.minecraft.ChatFormatting;
import com.google.common.collect.ImmutableMultimap;
import com.mojang.authlib.GameProfile;
import com.mojang.authlib.properties.Property;
import com.mojang.authlib.properties.PropertyMap;
import java.nio.charset.StandardCharsets;
import net.minecraft.server.level.ServerPlayer;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/** Chest-GUI based SkyBlock menu and stat/level screens. */
public final class SkyblockMenuHandler {
    private static final Map<UUID, OpenMenu> OPEN_MENUS = new ConcurrentHashMap<>();
    private record OpenMenu(int containerId, String title, int size) {}
    private SkyblockMenuHandler() {}

    public static void openMain(ServerPlayer player) {
        SkyblockPlayerState state = SkyblockPlayerState.get(player);
        SimpleContainer c = container(9);
        c.setItem(1, icon(Items.PLAYER_HEAD, "Stats", "View your current SkyBlock stats."));
        c.setItem(2, icon(Items.BUNDLE, "Accessory Bag", "Open your accessory storage."));
        c.setItem(3, icon(Items.EXPERIENCE_BOTTLE, "Levels", "View your Player, Combat, Mining, and Farming levels."));
        c.setItem(4, toggle(Items.REPEATER, "Level Up Messages", state.levelMessagesEnabled()));
        c.setItem(5, toggle(Items.COMMAND_BLOCK, "Keep Inventory", state.keepInventoryEnabled(), "Keeps your inventory when you die.", "All stats are reduced by 5% while enabled."));
        c.setItem(6, toggle(Items.HOPPER, "Auto Pickup", state.autoPickupEnabled(), "Automatically collects eligible drops."));
        c.setItem(7, toggle(Items.BOOK, "Join Tutorial", state.tutorialEnabled(), "Shows the SkyBlock guide when you join."));
        c.setItem(8, moneyBagIcon());
        open(player, c, MenuType.GENERIC_9x1, 1, "Menu");
    }

    public static void openSell(ServerPlayer player) {
        SimpleContainer c = new SimpleContainer(54) {
            @Override public boolean canPlaceItem(int slot, ItemStack stack) { return slot == 22; }
        };
        ItemStack pane = glintIcon(BuiltInRegistries.ITEM.getValue(Identifier.fromNamespaceAndPath("minecraft", "black_stained_glass_pane")), " ", true);
        for (int slot = 0; slot < 54; slot++) c.setItem(slot, pane.copy());
        c.setItem(22, ItemStack.EMPTY);
        c.setItem(31, styledIcon(Items.EMERALD, "Sell", ChatFormatting.GREEN,
                "Sell every eligible item in the input slot."));
        c.setItem(49, styledIcon(Items.BARRIER, "Back", ChatFormatting.RED, "Return to the Menu."));
        open(player, c, MenuType.GENERIC_9x6, 6, "SELL");
    }

    public static void openStats(ServerPlayer player) {
        SkyblockPlayerState state = SkyblockPlayerState.get(player);
        SkyblockStats stats = state.applyPetStatBonuses(AccessoryBag.applyAdminRing(player, state.applyCategoryBonuses(
                SkyblockLevelBonuses.apply(VanillaWeaponStats.applyHeldWeapon(
                        ModArmorItems.getSkyblockStats(player), player.getMainHandItem()), state.level()))));
        stats = state.applyKeepInventoryPenalty(stats);
        SkyblockManaState mana = state.mana();
        SimpleContainer c = filled(54);
        c.setItem(10, icon(Items.EXPERIENCE_BOTTLE, "Player Levels",
                "Player Level: " + state.level(), "Player XP: " + state.levelExperience() + "/" + state.levelExperienceRequired(),
                "Combat Level: " + state.combatLevel(), "Mining Level: " + state.miningLevel(),
                "Farming Level: " + state.farmingLevel(), "Click to view level details."));
        c.setItem(11, icon(Items.DIAMOND_AXE, "Strength", "Strength: " + stats.strength()));
        c.setItem(12, icon(Items.CHAINMAIL_CHESTPLATE, "Strength from Armor", "Strength from Armor: " + stats.armorStrength()));
        c.setItem(14, icon(Items.IRON_SPEAR, "Crit Chance", "Crit Chance: " + stats.critChance() + "%"));
        c.setItem(15, icon(Items.NETHERITE_SPEAR, "Crit Damage", "Crit Damage: " + stats.critDamage() + "%"));
        c.setItem(16, icon(Items.LAPIS_LAZULI, "Maximum Mana", "Maximum Mana: " + mana.maximumMana()));
        c.setItem(29, glintIcon(Items.LAPIS_BLOCK, "Mana Regen", true, "Mana Regeneration: " + mana.regenerationPerSecond() + " per second"));
        c.setItem(30, icon(Items.DIAMOND_CHESTPLATE, "Defense", "Defense: " + stats.defense()));
        c.setItem(32, icon(Items.NETHERITE_CHESTPLATE, "True Defense", "True Defense: " + state.activePet().trueDefenseBonus()));
        c.setItem(33, icon(Items.PLAYER_HEAD, "Intelligence", "Intelligence: " + stats.intelligence()));
        c.setItem(49, icon(Items.BARRIER, "Go Back", "Return to the Menu."));
        open(player, c, MenuType.GENERIC_9x6, 6, "Stats");
    }

    public static void openLevels(ServerPlayer player) {
        SkyblockPlayerState state = SkyblockPlayerState.get(player);
        SimpleContainer c = filled(27);
        c.setItem(10, icon(Items.PLAYER_HEAD, "Player Level",
                "Level: " + state.level(), "XP: " + state.levelExperience() + "/" + state.levelExperienceRequired()));
        c.setItem(12, icon(Items.STONE, "Mining Level",
                "Level: " + state.miningLevel(), "XP: " + state.miningExperience() + "/" + state.miningExperienceRequired()));
        c.setItem(14, icon(Items.IRON_SWORD, "Combat Level",
                "Level: " + state.combatLevel(), "XP: " + state.combatExperience() + "/" + state.combatExperienceRequired()));
        c.setItem(16, icon(Items.WHEAT, "Farming Level",
                "Level: " + state.farmingLevel(), "XP: " + state.farmingExperience() + "/" + state.farmingExperienceRequired()));
        c.setItem(22, icon(Items.BARRIER, "Go Back", "Return to the Menu."));
        open(player, c, MenuType.GENERIC_9x3, 3, "Levels");
    }

    /** Prevents GUI icons from being picked up and routes button clicks. */
    public static boolean handleMenuClick(ServerPlayer player, int slot, int button, ContainerInput clickType) {
        OpenMenu open = OPEN_MENUS.get(player.getUUID());
        if (open == null || player.containerMenu.containerId != open.containerId()) return false;
        String title = open.title();
        int size = open.size();
        if (slot < 0 || slot >= size) return false;
        if (title.equals("SELL") && slot == 22 && clickType == ContainerInput.PICKUP) return false;
        if (clickType != ContainerInput.PICKUP) return true;
        if (button != 0 && button != 1) return true;
        if (title.equals("SELL")) {
            if (slot == 31) {
                ItemStack input = player.containerMenu.getSlot(22).getItem();
                long unitPrice = CoinEconomy.sellPrice(input);
                if (!input.isEmpty() && unitPrice > 0L) {
                    long total = unitPrice > Long.MAX_VALUE / input.getCount()
                            ? Long.MAX_VALUE : unitPrice * input.getCount();
                    int count = input.getCount();
                    player.containerMenu.getSlot(22).set(ItemStack.EMPTY);
                    SkyblockPlayerState.get(player).addCoins(player, total);
                    player.sendSystemMessage(Component.literal("Sold " + count + " item(s) for "
                            + String.format(java.util.Locale.ROOT, "%,d", total) + " coins.")
                            .withStyle(ChatFormatting.GOLD));
                } else if (!input.isEmpty()) {
                    player.sendSystemMessage(Component.literal("That item cannot be sold here.")
                            .withStyle(ChatFormatting.RED));
                }
            } else if (slot == 49) {
                openMain(player);
            }
            return true;
        }
        if (title.equals("Menu")) {
            switch (slot) {
                case 1 -> openStats(player);
                case 2 -> AccessoryBag.open(player);
                case 3 -> openLevels(player);
                case 4 -> { SkyblockPlayerState.get(player).toggleLevelMessages(); openMain(player); }
                case 5 -> { SkyblockPlayerState.get(player).toggleKeepInventory(); openMain(player); }
                case 6 -> { SkyblockPlayerState.get(player).toggleAutoPickup(); openMain(player); }
                case 7 -> { SkyblockPlayerState.get(player).toggleTutorial(); openMain(player); }
                case 8 -> openSell(player);
            }
        } else if ((title.equals("Stats") && slot == 49) || (title.equals("Levels") && slot == 22)) {
            openMain(player);
        } else if (title.equals("Stats") && slot == 10) {
            openLevels(player);
        }
        return true;
    }

    private static SimpleContainer container(int size) {
        return new SimpleContainer(size) {
            @Override public boolean canPlaceItem(int slot, ItemStack stack) { return false; }
        };
    }
    private static SimpleContainer filled(int size) {
        SimpleContainer c = container(size);
        ItemStack filler = icon(BuiltInRegistries.ITEM.getValue(Identifier.fromNamespaceAndPath("minecraft", "black_stained_glass_pane")), " ", "");
        for (int i = 0; i < size; i++) c.setItem(i, filler.copy());
        return c;
    }
    private static ItemStack moneyBagIcon() {
        String texture = "eyJ0ZXh0dXJlcyI6eyJTS0lOIjp7InVybCI6Imh0dHA6Ly90ZXh0dXJlcy5taW5lY3JhZnQubmV0L3RleHR1cmUvNjdmOGQ4YzM5Zjk5MjFhNjRkN2I3NTVkZTMyMmU0NDFmZGVkNGI3NzVhNzY1N2UwYjMxOTZiNmZkYTg2MzY0NiJ9fX0=";
        Property property = new Property("textures", texture);
        PropertyMap properties = new PropertyMap(ImmutableMultimap.of("textures", property));
        GameProfile gameProfile = new GameProfile(
                UUID.nameUUIDFromBytes("hypixel:money_bag".getBytes(StandardCharsets.UTF_8)),
                "MoneyBag", properties);
        ItemStack stack = new ItemStack(Items.PLAYER_HEAD);
        stack.set(DataComponents.PROFILE, ResolvableProfile.createResolved(gameProfile));
        stack.set(DataComponents.CUSTOM_NAME, Component.literal("Money Bag")
                .withStyle(style -> style.withColor(ChatFormatting.GOLD)
                        .withUnderlined(true).withBold(true).withItalic(false)));
        stack.set(DataComponents.LORE, new ItemLore(List.of(
                Component.literal("Custom Head ID: 107387").withStyle(ChatFormatting.GRAY),
                Component.literal("www.minecraft-heads.com").withStyle(ChatFormatting.BLUE))));
        return stack;
    }

    private static ItemStack styledIcon(Item item, String name, ChatFormatting color, String... lore) {
        ItemStack stack = icon(item, name, lore);
        stack.set(DataComponents.CUSTOM_NAME, Component.literal(name)
                .withStyle(style -> style.withColor(color).withItalic(false)));
        return stack;
    }

    private static ItemStack toggle(Item item, String name, boolean enabled, String... extraLore) {
        String[] lore = new String[extraLore.length + 2];
        lore[0] = enabled ? "Enabled" : "Disabled";
        lore[1] = "Click to toggle.";
        System.arraycopy(extraLore, 0, lore, 2, extraLore.length);
        return glintIcon(item, name, enabled, lore);
    }
    private static ItemStack glintIcon(Item item, String name, boolean glint, String... lore) {
        ItemStack stack = icon(item, name, lore);
        stack.set(DataComponents.ENCHANTMENT_GLINT_OVERRIDE, glint);
        return stack;
    }
    private static ItemStack icon(Item item, String name, String... lore) {
        ItemStack stack = new ItemStack(item);
        stack.set(DataComponents.CUSTOM_NAME, Component.literal(name));
        List<Component> lines = new ArrayList<>();
        for (String line : lore) lines.add(Component.literal(line));
        if (!lines.isEmpty()) stack.set(DataComponents.LORE, new ItemLore(lines));
        return stack;
    }
    private static void open(ServerPlayer player, SimpleContainer c, MenuType<? extends ChestMenu> type, int rows, String title) {
        int menuId = player.openMenu(new SimpleMenuProvider(
                (id, inventory, owner) -> new ChestMenu(type, id, inventory, c, rows),
                Component.literal(title))).orElse(-1);
        OPEN_MENUS.put(player.getUUID(), new OpenMenu(menuId, title, c.getContainerSize()));
    }
}
