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
import net.minecraft.server.level.ServerLevel;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/** Chest-GUI based SkyBlock menu and stat/level screens. */
public final class SkyblockMenuHandler {
    private static final Map<UUID, OpenMenu> OPEN_MENUS = new ConcurrentHashMap<>();
    private record AnomalousPane(int containerId, int slot) {}
    private static final Map<UUID, AnomalousPane> ANOMALOUS_PANES = new ConcurrentHashMap<>();
    private static final Map<UUID, Integer> ADVANCEMENT_PAGE = new ConcurrentHashMap<>();
    private record OpenMenu(int containerId, String title, int size) {}
    private static final Map<UUID, Item> BAZAAR_SELECTED = new ConcurrentHashMap<>();
    private static final Map<UUID, String> BAZAAR_CATEGORY = new ConcurrentHashMap<>();
    private static final Map<UUID, Long> BAZAAR_PRICE = new ConcurrentHashMap<>();
    private static final Map<UUID, Integer> BAZAAR_AMOUNT = new ConcurrentHashMap<>();
    private static final Map<UUID, Integer> BAZAAR_PAGE = new ConcurrentHashMap<>();
    private static final Map<UUID, String> BAZAAR_SEARCH = new ConcurrentHashMap<>();
    private static final Map<UUID, String> BAZAAR_SORT = new ConcurrentHashMap<>();
    private static final Map<UUID, String> BAZAAR_GEM_TYPE = new ConcurrentHashMap<>();
    private static final Map<UUID, String> BAZAAR_FILTER = new ConcurrentHashMap<>();
    private static final Map<UUID, List<UUID>> BAZAAR_ORDER_SLOTS = new ConcurrentHashMap<>();
    private SkyblockMenuHandler() {}

    public static void openMain(ServerPlayer player) {
        SkyblockPlayerState state = SkyblockPlayerState.get(player);
        state.rollForSuperHiddenTab(player);
        SimpleContainer c = container(18);
        c.setItem(0, icon(Items.EMERALD, "Bazaar", "Trade with other players on this server."));
        c.setItem(1, icon(Items.PLAYER_HEAD, "Stats", "View your current SkyBlock stats."));
        c.setItem(2, icon(Items.BUNDLE, "Accessory Bag", "Open your accessory storage."));
        c.setItem(3, icon(Items.EXPERIENCE_BOTTLE, "Levels", "View your Player, Combat, Mining, and Farming levels."));
        c.setItem(4, icon(Items.ARMOR_STAND, "Wardrobe", "Save up to 18 armor sets.", "Left-click a saved set to equip it.", "Right-click a slot to save your current armor."));
        c.setItem(5, toggle(Items.REPEATER, "Level Up Messages", state.levelMessagesEnabled()));
        c.setItem(6, toggle(Items.COMMAND_BLOCK, "Keep Inventory", state.keepInventoryEnabled(), "Keeps your inventory when you die.", "All stats are reduced by 5% while enabled."));
        c.setItem(7, toggle(Items.HOPPER, "Auto Pickup", state.autoPickupEnabled(), "Automatically collects eligible drops."));
        c.setItem(8, moneyBagIcon());
        c.setItem(9, icon(Items.ENCHANTED_BOOK, "Advancements", "Browse achievements and hidden challenges."));
        if (state.superHiddenTabUnlocked()) c.setItem(10, icon(Items.BARRIER, "Super Hidden", "A tab that probably should not exist."));
        open(player, c, MenuType.GENERIC_9x2, 2, "Menu");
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


    private static boolean isBazaarTitle(String title) {
        return title != null && (title.equals("Bazaar") || title.startsWith("Bazaar: ")
                || title.equals("Bazaar Item") || title.equals("Bazaar Order Book")
                || title.equals("Bazaar Orders") || title.startsWith("Bazaar "));
    }

    private static boolean isCurrentBazaarSession(ServerPlayer player) {
        OpenMenu open = OPEN_MENUS.get(player.getUUID());
        return open != null && open.containerId() == player.containerMenu.containerId
                && isBazaarTitle(open.title());
    }

    private static void clearBazaarSearch(ServerPlayer player) {
        BAZAAR_SEARCH.remove(player.getUUID());
        BAZAAR_PAGE.put(player.getUUID(), 0);
    }

    public static void openBazaar(ServerPlayer player) {
        if (!isCurrentBazaarSession(player)) clearBazaarSearch(player);
        openBazaarMiningGroups(player);
    }

    private static SimpleContainer filledBazaarCategory(int size, Item paneItem) {
        SimpleContainer c = container(size);
        ItemStack pane = icon(paneItem, " ", "");
        for (int i = 0; i < size; i++) c.setItem(i, pane.copy());
        return c;
    }

    private static boolean isGemstone(Item item) {
        String id = BuiltInRegistries.ITEM.getKey(item).toString();
        return id.contains("_gemstone") || id.endsWith(":rainbow_gem");
    }
    private static boolean isFarmingItem(Item item) {
        String p = BuiltInRegistries.ITEM.getKey(item).getPath();
        return p.contains("seed") || switch (p) {
            case "wheat", "carrot", "potato", "beetroot", "sugar_cane", "cactus", "cocoa_beans",
                    "sweet_berries", "glow_berries", "melon_slice", "melon", "pumpkin", "hay_block",
                    "kelp", "dried_kelp", "bamboo", "chorus_fruit", "apple", "brown_mushroom",
                    "red_mushroom", "nether_wart" -> true;
            default -> false;
        };
    }
    private static boolean isForgingItem(Item item) {
        String p = BuiltInRegistries.ITEM.getKey(item).getPath();
        return p.endsWith("_log") || p.endsWith("_wood") || p.startsWith("stripped_")
                || p.endsWith("_leaves") || p.endsWith("_flower") || p.endsWith("_tulip")
                || p.endsWith("_orchid") || p.endsWith("_daisy") || p.endsWith("_allium")
                || p.endsWith("_cornflower") || p.endsWith("_lily_of_the_valley")
                || p.endsWith("_rose_bush") || p.endsWith("_peony") || p.endsWith("_lilac")
                || p.endsWith("_sunflower") || p.endsWith("_torchflower")
                || p.endsWith("_pitcher_plant") || p.endsWith("_fish")
                || p.equals("cod") || p.equals("salmon") || p.equals("tropical_fish")
                || p.equals("pufferfish") || p.equals("nautilus_shell");
    }
    private static boolean isMiningItem(Item item) {
        if (BazaarMarket.requiresPlayerSellOffer(item)) return true;
        String p = BuiltInRegistries.ITEM.getKey(item).getPath();
        return p.endsWith("_ore") || p.startsWith("compact_") || switch (p) {
            case "stone", "cobblestone", "deepslate", "cobbled_deepslate", "netherrack",
                    "blackstone", "gravel", "sand", "red_sand", "flint", "obsidian",
                    "clay_ball", "clay", "coal", "raw_copper", "copper_ingot", "raw_iron",
                    "iron_ingot", "raw_gold", "gold_ingot", "redstone", "lapis_lazuli",
                    "quartz", "diamond", "emerald", "ancient_debris", "netherite_scrap",
                    "netherite_ingot" -> true;
            default -> false;
        };
    }
    private static List<Item> bazaarItems(String category) {
        return CoinEconomy.sellableItems().stream().filter(item -> switch (category) {
            case "All" -> true;
            case "Mining" -> isMiningItem(item);
            case "Farming" -> isFarmingItem(item);
            case "Forging" -> isForgingItem(item);
            case "Other" -> !isMiningItem(item) && !isFarmingItem(item) && !isForgingItem(item);
            default -> !isMiningItem(item) && !isFarmingItem(item) && !isForgingItem(item);
        }).toList();
    }
    private static void openBazaarItems(ServerPlayer player, String category) {
        openBazaarItems(player, category, "All");
    }
    private static void openBazaarItems(ServerPlayer player, String category, String filter) {
        BAZAAR_FILTER.put(player.getUUID(), filter);
        String previous = BAZAAR_CATEGORY.put(player.getUUID(), category);
        if (!category.equals(previous)) BAZAAR_PAGE.put(player.getUUID(), 0);
        int page = BAZAAR_PAGE.getOrDefault(player.getUUID(), 0);
        String search = BAZAAR_SEARCH.getOrDefault(player.getUUID(), "");
        String sort = BAZAAR_SORT.getOrDefault(player.getUUID(), "Name");
        List<Item> items = new ArrayList<>(bazaarItems(category).stream().filter(item -> {
            if (!matchesBazaarFilter(item, category, filter)) return false;
            if (search.isBlank()) return true;
            String name = new ItemStack(item).getHoverName().getString().toLowerCase(java.util.Locale.ROOT);
            String id = BuiltInRegistries.ITEM.getKey(item).toString().toLowerCase(java.util.Locale.ROOT);
            String query = search.toLowerCase(java.util.Locale.ROOT);
            return name.contains(query) || id.contains(query);
        }).toList());
        if (sort.equals("Value")) items.sort(java.util.Comparator.comparingLong(
                (Item item) -> CoinEconomy.sellPrice(new ItemStack(item))).reversed());
        else items.sort(java.util.Comparator.comparing(item ->
                new ItemStack(item).getHoverName().getString(), String.CASE_INSENSITIVE_ORDER));
        int pageSize = 40;
        int pages = Math.max(1, (items.size() + pageSize - 1) / pageSize);
        page = Math.max(0, Math.min(page, pages - 1));
        BAZAAR_PAGE.put(player.getUUID(), page);
        Item pane = category.equals("Farming") ? BuiltInRegistries.ITEM.getValue(Identifier.parse("minecraft:lime_stained_glass_pane"))
                : category.equals("Combat") ? BuiltInRegistries.ITEM.getValue(Identifier.parse("minecraft:red_stained_glass_pane"))
                : category.equals("Forging") ? BuiltInRegistries.ITEM.getValue(Identifier.parse("minecraft:brown_stained_glass_pane"))
                : BuiltInRegistries.ITEM.getValue(Identifier.parse("minecraft:gray_stained_glass_pane"));
        SimpleContainer c = filledBazaarCategory(54, pane);
        addBazaarSidebar(c, category);
        int start = page * pageSize;
        BazaarMarket market = BazaarMarket.get((ServerLevel) player.level());
        for (int i = 0; i < pageSize && start + i < items.size(); i++) {
            Item item = items.get(start + i);
            long reference = CoinEconomy.sellPrice(new ItemStack(item));
            long bestSell = market.lowestSellOfferPrice(item);
            long bestBuy = market.highestBuyPrice(item);
            c.setItem(bazaarProductSlot(i), icon(item, new ItemStack(item).getHoverName().getString(),
                    "----------------",
                    "Lowest Sell Offer: " + (bestSell > 0 ? String.format(java.util.Locale.ROOT, "%,d", bestSell) : "None"),
                    "Highest Buy Order: " + (bestBuy > 0 ? String.format(java.util.Locale.ROOT, "%,d", bestBuy) : "None"),
                    "Empty-market buy: " + String.format(java.util.Locale.ROOT, "%,d", BazaarMarket.emptyMarketBuyPrice(item)) + " coins",
                    "Empty-market sell: " + String.format(java.util.Locale.ROOT, "%,d", BazaarMarket.emptyMarketSellPrice(item)) + " coins",
                    "NPC Value: " + String.format(java.util.Locale.ROOT, "%,d", reference) + " coins",
                    " ",
                    "Click to view product details."));
        }
        c.setItem(46, icon(Items.COMPASS, "Search", "Use /bazaar search <item name>.",
                "Active search: " + (search.isBlank() ? "None" : search)));
        c.setItem(47, icon(Items.EMERALD, "Sell Inventory Now", "Sell eligible Bazaar items in your inventory."));
        c.setItem(48, icon(Items.BUNDLE, "Sell Sacks Now", "Sell eligible Bazaar items stored in sacks."));
        c.setItem(49, icon(Items.BARRIER, "Close", "Close the Bazaar."));
        c.setItem(50, icon(Items.CHEST, "Manage Orders", "View and cancel your active orders."));
        c.setItem(51, icon(Items.COMPARATOR, "Bazaar Settings", "Bazaar display settings."));
        c.setItem(52, icon(Items.ARROW, "Previous Page", "Browse the previous page."));
        c.setItem(53, icon(Items.ARROW, "Next Page", "Browse the next page."));
        open(player, c, MenuType.GENERIC_9x6, 6, "Bazaar: " + category);
    }
    private static int bazaarProductSlot(int index) {
        return (index / 8) * 9 + 1 + (index % 8);
    }

    private static int bazaarProductIndex(int slot) {
        return (slot / 9) * 8 + (slot % 9) - 1;
    }

    private static boolean handleBazaarSidebarClick(ServerPlayer player, int slot) {
        switch (slot) {
            case 0 -> openBazaarMiningGroups(player);
            case 9 -> openBazaarItems(player, "Farming");
            case 18 -> openBazaarItems(player, "Combat");
            case 27 -> openBazaarItems(player, "Forging");
            case 36 -> openBazaarItems(player, "Other");
            case 45 -> openBazaarItems(player, "All");
            default -> { return false; }
        }
        return true;
    }

    private static void addBazaarSidebar(SimpleContainer c, String selectedCategory) {
        c.setItem(0, styledIcon(Items.IRON_PICKAXE, "Mining", ChatFormatting.AQUA,
                selectedCategory.equals("Mining") ? "Selected category" : "Switch to Mining."));
        c.setItem(9, styledIcon(Items.WHEAT, "Farming", ChatFormatting.GREEN,
                selectedCategory.equals("Farming") ? "Selected category" : "Switch to Farming."));
        c.setItem(18, styledIcon(Items.IRON_SWORD, "Combat", ChatFormatting.RED,
                selectedCategory.equals("Combat") ? "Selected category" : "Switch to Combat."));
        c.setItem(27, styledIcon(Items.ANVIL, "Forging", ChatFormatting.GOLD,
                selectedCategory.equals("Forging") ? "Selected category" : "Switch to Forging: logs, flowers, and fish."));
        c.setItem(36, styledIcon(Items.BOOK, "Other", ChatFormatting.GRAY,
                selectedCategory.equals("Other") ? "Selected category" : "Switch to Other products."));
        c.setItem(45, styledIcon(Items.NETHER_STAR, "All Items", ChatFormatting.GOLD,
                selectedCategory.equals("All") ? "Selected category" : "Show every Bazaar product."));
    }

    private static boolean matchesBazaarFilter(Item item, String category, String filter) {
        if (filter == null || filter.equals("All")) return true;
        String path = BuiltInRegistries.ITEM.getKey(item).getPath();
        return switch (filter) {
            case "Compact" -> path.startsWith("compact_") || path.startsWith("super_compact_");
            case "Ores" -> path.endsWith("_ore");
            case "Raw Materials" -> path.startsWith("raw_");
            case "Ingots" -> path.endsWith("_ingot") && !path.startsWith("raw_");
            case "Blocks" -> path.endsWith("_block") || path.equals("clay");
            case "Stone & Misc" -> !path.startsWith("compact_") && !path.startsWith("super_compact_")
                    && !path.endsWith("_ore") && !path.startsWith("raw_")
                    && !path.endsWith("_ingot") && !path.endsWith("_block");
            default -> true;
        };
    }

    private static Item findBazaarItem(String namespace, String path) {
        return BuiltInRegistries.ITEM.getValue(Identifier.fromNamespaceAndPath(namespace, path));
    }

    private static void openBazaarMiningGroups(ServerPlayer player) {
        SimpleContainer c = filledBazaarCategory(54, BuiltInRegistries.ITEM.getValue(Identifier.parse("minecraft:gray_stained_glass_pane")));
        addBazaarSidebar(c, "Mining");
        c.setItem(4, styledIcon(Items.IRON_PICKAXE, "Mining", ChatFormatting.GOLD, "Choose a mining material group."));
        c.setItem(10, icon(Items.NETHER_STAR, "All Mining Items", "Browse every mining product."));
        c.setItem(12, icon(Items.IRON_ORE, "Ores", "Browse mining ores."));
        c.setItem(14, icon(Items.GOLD_BLOCK, "Compact", "Browse compacted mining materials."));
        c.setItem(16, icon(Items.RAW_IRON, "Raw Materials", "Browse raw ores and materials."));
        c.setItem(28, icon(Items.IRON_INGOT, "Ingots", "Browse refined ingots."));
        c.setItem(30, icon(Items.DIAMOND_BLOCK, "Blocks", "Browse material blocks."));
        c.setItem(32, icon(Items.COBBLESTONE, "Stone & Misc", "Browse stone and other mining materials."));
        c.setItem(34, icon(Items.AMETHYST_SHARD, "Gemstones", "Browse all gemstone types and qualities."));
        c.setItem(49, icon(Items.ARROW, "Back", "Return to Bazaar categories."));
        open(player, c, MenuType.GENERIC_9x6, 6, "Bazaar Mining Groups");
    }

    private static void openBazaarGemstoneTypes(ServerPlayer player) {
        SimpleContainer c = filledBazaarCategory(54, BuiltInRegistries.ITEM.getValue(Identifier.parse("minecraft:purple_stained_glass_pane")));
        addBazaarSidebar(c, "Mining");
        c.setItem(4, styledIcon(Items.AMETHYST_SHARD, "Gemstones", ChatFormatting.LIGHT_PURPLE, "Choose a gemstone type."));
        String[] types = {"Ruby", "Amethyst", "Jade", "Amber", "Topaz", "Sapphire", "Jasper", "Opal"};
        for (int i = 0; i < types.length; i++) {
            Item gemstoneIcon = findBazaarItem("hypixel",
                    "rough_" + types[i].toLowerCase(java.util.Locale.ROOT) + "_gemstone");
            if (gemstoneIcon == Items.AIR) gemstoneIcon = Items.AMETHYST_SHARD;
            c.setItem(10 + i, icon(gemstoneIcon, types[i],
                    "View " + types[i] + " gemstones."));
        }
        c.setItem(49, icon(Items.ARROW, "Back", "Return to Bazaar categories."));
        open(player, c, MenuType.GENERIC_9x6, 6, "Bazaar Gemstone Types");
    }

    private static void openBazaarGemstoneQualities(ServerPlayer player, String type) {
        BAZAAR_GEM_TYPE.put(player.getUUID(), type);
        SimpleContainer c = filledBazaarCategory(54, BuiltInRegistries.ITEM.getValue(Identifier.parse("minecraft:purple_stained_glass_pane")));
        addBazaarSidebar(c, "Mining");
        c.setItem(4, styledIcon(Items.AMETHYST_SHARD, type + " Gemstones", ChatFormatting.LIGHT_PURPLE, "Choose a gemstone quality."));
        String lower = type.toLowerCase(java.util.Locale.ROOT);
        String[] qualities = {"Rough", "Flawed", "Fine", "Flawless", "Perfect"};
        for (int i = 0; i < qualities.length; i++) {
            String path = qualities[i].toLowerCase(java.util.Locale.ROOT) + "_" + lower + "_gemstone";
            Item gem = findBazaarItem("hypixel", path);
            if (gem != Items.AIR) c.setItem(10 + i, icon(gem, qualities[i] + " " + type, "View " + qualities[i].toLowerCase(java.util.Locale.ROOT) + " " + type + " listings."));
        }
        Item core = findBazaarItem("hypixel", lower + "_gemstone_core");
        if (core != Items.AIR) c.setItem(15, icon(core, type + " Gemstone Core", "View " + type + " Gemstone Core listings."));
        c.setItem(49, icon(Items.ARROW, "Back", "Return to gemstone types."));
        open(player, c, MenuType.GENERIC_9x6, 6, "Bazaar Gemstone Qualities");
    }
    private static void openBazaarItem(ServerPlayer player, Item item) {
        Item previous = BAZAAR_SELECTED.put(player.getUUID(), item);
        BazaarMarket market = BazaarMarket.get((ServerLevel) player.level());
        long reference = Math.max(1L, CoinEconomy.sellPrice(new ItemStack(item)));
        long sell = market.lowestSellOfferPrice(item);
        long buy = market.highestBuyPrice(item);
        long initial = sell > 0L ? sell : (buy > 0L ? buy : reference);
        if (previous != item || !BAZAAR_PRICE.containsKey(player.getUUID())) {
            BAZAAR_PRICE.put(player.getUUID(), initial);
            BAZAAR_AMOUNT.put(player.getUUID(), 1);
        }
        SimpleContainer c = filledBazaarCategory(54, BuiltInRegistries.ITEM.getValue(Identifier.parse("minecraft:pink_stained_glass_pane")));
        c.setItem(4, styledIcon(item, new ItemStack(item).getHoverName().getString(), ChatFormatting.YELLOW,
                "BAZAAR PRODUCT",
                "----------------",
                "Buy price: " + (sell > 0 ? String.format(java.util.Locale.ROOT, "%,d", sell) + " coins" : (BazaarMarket.requiresPlayerSellOffer(item) ? "No player sell offers" : String.format(java.util.Locale.ROOT, "%,d", BazaarMarket.emptyMarketBuyPrice(item)) + " coins (empty market)")),
                "Sell price: " + (buy > 0 ? String.format(java.util.Locale.ROOT, "%,d", buy) + " coins" : String.format(java.util.Locale.ROOT, "%,d", BazaarMarket.emptyMarketSellPrice(item)) + " coins (empty market)"),
                "NPC sell value: " + String.format(java.util.Locale.ROOT, "%,d", reference) + " coins",
                "Selected quantity: " + BAZAAR_AMOUNT.getOrDefault(player.getUUID(), 1),
                "Use /bazaar amount <number> and /bazaar price <coins>."));
        BazaarMarket.TradeQuote buyQuote = market.estimateBuy(player, item, BAZAAR_AMOUNT.getOrDefault(player.getUUID(), 1));
        BazaarMarket.TradeQuote sellQuote = market.estimateSell(player, item, BAZAAR_AMOUNT.getOrDefault(player.getUUID(), 1));
        // Hypixel-style product layout: four trading actions flank the selected product.
        c.setItem(10, styledIcon(Items.GOLD_INGOT, "Buy Instantly", ChatFormatting.GREEN,
                "Available: " + buyQuote.filled() + "/" + buyQuote.requested(),
                "Estimated total: " + String.format(java.util.Locale.ROOT, "%,d", buyQuote.total()) + " coins",
                "Average: " + String.format(java.util.Locale.ROOT, "%,.2f", buyQuote.averagePrice()) + " coins/item",
                "Unfilled: " + buyQuote.unfilled() + " items",
                (BazaarMarket.requiresPlayerSellOffer(item) ? "Requires an active player sell offer (rare item)." : "Empty market uses a higher NPC-backed price."), "Left-click to buy."));
        c.setItem(12, styledIcon(Items.GOLD_INGOT, "Sell Instantly", ChatFormatting.RED,
                "Available: " + sellQuote.filled() + "/" + sellQuote.requested(),
                "Estimated total: " + String.format(java.util.Locale.ROOT, "%,d", sellQuote.total()) + " coins",
                "Average: " + String.format(java.util.Locale.ROOT, "%,.2f", sellQuote.averagePrice()) + " coins/item",
                "Unfilled: " + sellQuote.unfilled() + " items",
                "Empty market uses a lower NPC-backed price.", "Left-click to sell."));
        c.setItem(13, styledIcon(item, new ItemStack(item).getHoverName().getString(), ChatFormatting.YELLOW,
                "Bazaar Product",
                "Buy price (top sell offer): " + (sell > 0 ? String.format(java.util.Locale.ROOT, "%,d", sell) : (BazaarMarket.requiresPlayerSellOffer(item) ? "No player sell offers" : String.format(java.util.Locale.ROOT, "%,d", BazaarMarket.emptyMarketBuyPrice(item)) + " (empty market)")),
                "Sell price (top buy order): " + (buy > 0 ? String.format(java.util.Locale.ROOT, "%,d", buy) : String.format(java.util.Locale.ROOT, "%,d", BazaarMarket.emptyMarketSellPrice(item)) + " (empty market)"),
                "NPC value: " + String.format(java.util.Locale.ROOT, "%,d", reference) + " coins",
                "Selected amount: " + BAZAAR_AMOUNT.getOrDefault(player.getUUID(), 1)));
        c.setItem(14, styledIcon(Items.EMERALD, "Create Buy Order", ChatFormatting.GREEN,
                "Set a quantity and your price.",
                "Coins are reserved until filled or cancelled."));
        c.setItem(16, styledIcon(Items.PAPER, "Create Sell Offer", ChatFormatting.YELLOW,
                "Set a quantity and your asking price.",
                "Items are reserved until sold or cancelled."));
        c.setItem(28, icon(Items.REDSTONE, "Lower Price", "Current: " + String.format(java.util.Locale.ROOT, "%,d", BAZAAR_PRICE.getOrDefault(player.getUUID(), initial)) + " coins", "Decrease your order price."));
        c.setItem(30, icon(Items.GLOWSTONE_DUST, "Raise Price", "Current: " + String.format(java.util.Locale.ROOT, "%,d", BAZAAR_PRICE.getOrDefault(player.getUUID(), initial)) + " coins", "Increase your order price."));
        int selectedAmount = BAZAAR_AMOUNT.getOrDefault(player.getUUID(), 1);
        c.setItem(32, icon(Items.HOPPER, "Amount: " + String.format(java.util.Locale.ROOT, "%,d", selectedAmount),
                "Selected quantity for all four trade actions.", "Use /bazaar amount <number> to set 1 to 2,304."));
        c.setItem(33, icon(Items.PAPER, "Custom Amount", "Enter an exact quantity with /bazaar amount <number>.",
                "Maximum: 2,304 items (36 stacks)."));
        c.setItem(34, icon(Items.CHEST, "Use Inventory Amount", "Set the quantity to all matching items in your inventory."));
        c.setItem(40, icon(Items.BOOK, "View Order Book", "Compare current sell offers and buy orders."));
        c.setItem(45, icon(Items.ARROW, "Go Back", "Return to this category's product list."));
        c.setItem(48, icon(Items.CHEST, "Manage Orders", "View and cancel your active orders.",
                "Unfilled escrow is returned when you cancel."));
        c.setItem(49, icon(Items.BARRIER, "Close", "Close the Bazaar."));
        c.setItem(50, icon(Items.ARROW, "Back to Categories", "Return to Bazaar categories."));
        open(player, c, MenuType.GENERIC_9x6, 6, "Bazaar Item");
    }
    private static void openBazaarOrderBook(ServerPlayer player, Item item) {
        BazaarMarket market = BazaarMarket.get((ServerLevel) player.level());
        SimpleContainer c = filled(54);
        c.setItem(4, styledIcon(item, new ItemStack(item).getHoverName().getString(), ChatFormatting.GOLD,
                "Bazaar Order Book",
                "Live orders from online players only."));
        List<BazaarMarket.Order> sells = market.visibleOrders(player, item, BazaarMarket.Side.SELL, 8);
        List<BazaarMarket.Order> buys = market.visibleOrders(player, item, BazaarMarket.Side.BUY, 8);
        c.setItem(9, styledIcon(BuiltInRegistries.ITEM.getValue(Identifier.fromNamespaceAndPath("minecraft", "red_stained_glass_pane")), "Sell Offers", ChatFormatting.RED,
                "Lowest-priced offers appear first."));
        c.setItem(27, styledIcon(BuiltInRegistries.ITEM.getValue(Identifier.fromNamespaceAndPath("minecraft", "lime_stained_glass_pane")), "Buy Orders", ChatFormatting.GREEN,
                "Highest-priced orders appear first."));
        for (int i = 0; i < sells.size(); i++) {
            BazaarMarket.Order order = sells.get(i);
            c.setItem(10 + i, icon(BuiltInRegistries.ITEM.getValue(Identifier.fromNamespaceAndPath("minecraft", "red_stained_glass_pane")), "Sell Offer #" + (i + 1),
                    "Price: " + String.format(java.util.Locale.ROOT, "%,d", order.price()) + " coins/item",
                    "Available: " + order.amount() + " items"));
        }
        for (int i = 0; i < buys.size(); i++) {
            BazaarMarket.Order order = buys.get(i);
            c.setItem(28 + i, icon(BuiltInRegistries.ITEM.getValue(Identifier.fromNamespaceAndPath("minecraft", "lime_stained_glass_pane")), "Buy Order #" + (i + 1),
                    "Price: " + String.format(java.util.Locale.ROOT, "%,d", order.price()) + " coins/item",
                    "Wanted: " + order.amount() + " items"));
        }
        c.setItem(49, icon(Items.BARRIER, "Back", "Return to item trading."));
        open(player, c, MenuType.GENERIC_9x6, 6, "Bazaar Order Book");
    }

    private static void openBazaarOrders(ServerPlayer player) {
        List<BazaarMarket.Order> orders = BazaarMarket.get((ServerLevel) player.level()).ordersFor(player.getUUID());
        SimpleContainer c = filled(54);
        List<UUID> slots = new ArrayList<>();
        for (int i = 0; i < Math.min(45, orders.size()); i++) {
            BazaarMarket.Order order = orders.get(i);
            Item item = BuiltInRegistries.ITEM.getValue(Identifier.parse(order.itemId()));
            if (item == Items.AIR) continue;
            slots.add(order.id());
            c.setItem(i, icon(item, order.side() == BazaarMarket.Side.BUY ? "Buy Order" : "Sell Offer",
                    new ItemStack(item).getHoverName().getString(), "Price: " + String.format(java.util.Locale.ROOT, "%,d", order.price()),
                    "Remaining: " + order.amount(), "Click to cancel."));
        }
        BAZAAR_ORDER_SLOTS.put(player.getUUID(), slots);
        c.setItem(49, icon(Items.BARRIER, "Back", "Return to item."));
        open(player, c, MenuType.GENERIC_9x6, 6, "Bazaar Orders");
    }


    private static final String[][] ADVANCEMENT_LIST = {
      {"armors","first_set","Blacksmith","Obtain a piece of custom armor."},
      {"armors","full_set","Full Suit","Wear four pieces of custom armor."},
      {"armors","dragon_set","Dragon Follower","Obtain a Dragon Armor piece."},
      {"armors","necron_helmet","Necron's Helmet","Obtain Necron's Helmet."},
      {"armors","necron_chestplate","Necron's Chestplate","Obtain Necron's Chestplate."},
      {"armors","necron_leggings","Necron's Leggings","Obtain Necron's Leggings."},
      {"armors","necron_boots","Necron's Boots","Obtain Necron's Boots."},
      {"armors","necron_full_set","Necron Follower","Obtain all four pieces of Necron Armor."},
      {"armors","necron_scythe","Necron's Scythe","Obtain Necron's Scythe."},
      {"armors","necron_core","Necron Core","Obtain a Necron Core."},
      {"armors","dark_roaring","The Roaring","Obtain a piece of DARK Roaring Armor."},
      {"armors","roaring_set","The Knight","Obtain a piece of Roaring Armor."},
      {"auction_house","first_listing","Up for Sale","List an item in the Auction House."},
      {"auction_house","first_bid","First Bid","Place your first Auction House bid."},
      {"auction_house","quick_fingers","Quick Fingers","Bid on and win an item within 10 seconds of the Auction closing."},
      {"auction_house","dirt_cheap","Dirt Cheap","List one Dirt and have it sell for at least 5,000 coins."},
      {"auction_house","bad_deal","Bad Deal","List a rare item for 1 coin and have it sell for no more than 5 coins."},
      {"bazaar","first_trade","First Trade","Complete a Bazaar trade."},
      {"bazaar","good_deal","Good Deal","Create a sell order for at least 256 Diamonds at 1 coin each and have it bought."},
      {"bazaar","first_order","Order Placed","Create a Bazaar order."},
      {"items","first_unique","Collector","Have 20 different custom items in your inventory at once."},
      {"items","rare_find","Rare Find","Obtain a rare custom item."},
      {"items","zombie_slayer_250","Zombie Hunter","Kill 250 Zombies."},
      {"items","zombie_slayer_500","Zombie Murderer","Kill 500 Zombies."},
      {"items","spider_slayer_250","Spider Hunter","Kill 250 Spiders."},
      {"items","spider_slayer_500","Spider Murderer","Kill 500 Spiders."},
      {"items","reaper_orb_50","Revenge","Keep Vengence active for 50 kills in a row."},
      {"levels","level_10","Newbie","Reach SkyBlock Level 10."},
      {"levels","level_25","Getting Somewhere","Reach SkyBlock Level 25."},
      {"levels","level_50","Old Hand","Reach SkyBlock Level 50."},
      {"stars","first_star","A Little Brighter","Obtain a starred item."},
      {"stars","three_stars","Shining Armor","Get a piece of armor to 3 stars."},
      {"tools","first_tool","Tools of the Trade","Obtain a custom tool."},
      {"tools","master_miner","Deep Diver","Obtain a drill."},
      {"voidridden","first_kill","Emptiness","Kill a Voidridden mob."},
      {"voidridden","soul_shard","Void","Obtain a Soul Shard."},
      {"wither_trial","first_trial","Necron","Enter a Wither Trial."},
      {"wither_trial","trial_victory","Necron Champ","Complete a Wither Trial."},
      {"items","rarest_block","The Rarest Block In Minecraft","Craft a Compact Deepslate Emerald Ore."}
    };
    private static final String[][] HIDDEN_LIST = {
      {"items","dragon_warrior","Dragon Warrior","Get every 3 Star Dragon Armor piece."},
      {"items","deltarune_reference","Deltarune Reference","Get Roaring Armor."},
      {"items","camman18","WHATS THE RAREST BLOCK IN MINECRAFT?! -Camman18","Get Super Compact Deepslate Emerald Ore."},
      {"items","stuffed","Stuffed","Fill every item in each sack to at least 256 at once."},
      {"voidridden","beast","Beast","Kill a Voidridden Ravager without getting hit more than twice by falling Iron Blocks."},
      {"voidridden","beast_plus","Beast+","Kill a Voidridden Ravager without getting hit by falling Iron Blocks."},
      {"voidridden","beast_plus_plus","Beast++","Kill a Voidridden Ravager without dying once."},
      {"wither_trial","wither_king","Wither King","Beat the Wither Trials in under 10 minutes."},
      {"items","whyyyyy","WHYYYYY","Throw a Necron item into lava."},
      {"items","dumbass","Dumbass","Have all your items burn in lava while wearing full Necron Armor."},
      {"items","golden","Golden","Equip Golden Dragon pet."},
      {"items","shiny","SHINY","Get a Gold Gem."},
      {"items","midas","Midas","Get the Midas Pick."},
      {"auction_house","flash","Flash","Bid on and win an item within 0.5 seconds of the Auction closing."},
      {"items","dumbass_part_2","Dumbass (Part 2)","Have the Dumbass badge, then repeat the same mistake."},
      {"items","mew","Mew","Kill a black cat and receive its bad luck."},
      {"items","mew_part_2","Mew (Part 2)","Receive bad luck again after at least 50 more black cat kills."},
      {"items","mew_part_3","Mew (Part 3)","Receive bad luck for the third time and gain good luck instead."},
      {"items","weak","Weak","Die to a non-boss enemy with at least 50,000 maximum Health."},
      {"items","mentally_challenged","Mentally Challenged","Die in the Void carrying two sets of DARK Roaring Armor, five Soul Blades, and ten Necron Pets."},
      {"items","deja_vu","Déjà Vu","Buy the same item from the same player three times."},
      {"items","overqualified","Overqualified","Kill a normal Zombie with a single hit dealing at least 100,000 damage."},
      {"items","full_inventory","Full Inventory","Fill all 36 inventory slots with Soul Blades."},
      {"items","hidden","Hidden","Find the odd glass pane in a menu."}
    };
    private static final String[][] SUPER_HIDDEN_LIST = {
      {"super_hidden","mafia","Mafia","Set the Bazaar amount to 1 once, then enter a price above your coin balance 25 times in a row without other commands or chat."},
      {"super_hidden","not_gonna_work_bud","Not Gonna Work Bud",""}
    };
    private static final Map<UUID, long[]> HIDDEN_CLICKS = new ConcurrentHashMap<>();
    private static boolean isAdvancementDone(ServerPlayer player, String category, String id) {
        var holder = ((ServerLevel) player.level()).getServer().getAdvancements()
                .get(Identifier.fromNamespaceAndPath("hypixelcustomrecipe", category + "/" + id));
        return holder != null && player.getAdvancements().getOrStartProgress(holder).isDone();
    }
    private static ItemStack advancementDisplay(ServerPlayer player, String category, String id,
            String name, String description, Item item) {
        boolean hidden = isHiddenAdvancement(category, id);
        boolean unlocked = SkyblockAdvancements.isPending(player, category, id) || isAdvancementDone(player, category, id);
        boolean claimed = isAdvancementDone(player, category, id);
        List<String> lore = new ArrayList<>();
        if ((!hidden && !id.equals("rarest_block")) || unlocked) lore.add(description);
        lore.add("Reward: " + (hidden && !claimed ? "???" : SkyblockAdvancements.rewardText(category, id)));
        if (claimed) lore.add("Claimed");
        else if (SkyblockAdvancements.isPending(player, category, id)) lore.add("Click to claim!");
        return (claimed || SkyblockAdvancements.isPending(player, category, id))
                ? glintIcon(item, name, true, lore.toArray(new String[0]))
                : icon(item, name, lore.toArray(new String[0]));
    }
    private static boolean isHiddenAdvancement(String category, String id) {
        for (String[] entry : HIDDEN_LIST) if (entry[0].equals(category) && entry[1].equals(id)) return true;
        return false;
    }
    private static Item advancementIcon(String category, String id) {
        String itemId = switch (category + "/" + id) {
            case "armors/necron_helmet" -> "necron_helmet";
            case "armors/necron_chestplate", "armors/necron_full_set" -> "necron_chestplate";
            case "armors/necron_leggings" -> "necron_leggings";
            case "armors/necron_boots" -> "necron_boots";
            case "armors/necron_scythe" -> "necrons_scythe";
            case "armors/necron_core" -> "necron_core";
            case "armors/dark_roaring", "armors/roaring_set" -> "roaring_chestplate";
            case "items/golden_dragon" -> "pet_golden_dragon";
            case "items/golden_gem" -> "golden_gem";
            case "items/zombie_slayer_250", "items/zombie_slayer_500" -> "extra_rotten_flesh";
            case "items/spider_slayer_250", "items/spider_slayer_500" -> "weaver_silk";
            case "items/reaper_orb_50" -> "reaper_orb";
            case "tools/master_miner" -> "admin_drill";
            default -> "";
        };
        if (!itemId.isEmpty()) {
            Item custom = BuiltInRegistries.ITEM.getValue(Identifier.fromNamespaceAndPath("hypixel", itemId));
            if (custom != Items.AIR) return custom;
        }
        return switch (category + "/" + id) {
            case "armors/first_set" -> Items.IRON_CHESTPLATE;
            case "armors/full_set" -> Items.DIAMOND_CHESTPLATE;
            case "armors/dragon_set" -> Items.DRAGON_HEAD;
            case "auction_house/first_listing", "auction_house/first_bid" -> Items.GOLD_INGOT;
            case "bazaar/first_trade", "bazaar/first_order" -> Items.EMERALD;
            case "items/first_unique" -> Items.BUNDLE;
            case "items/rare_find" -> Items.DIAMOND;
            case "levels/level_10", "levels/level_25", "levels/level_50" -> Items.EXPERIENCE_BOTTLE;
            case "stars/first_star" -> Items.NETHERITE_SWORD;
            case "stars/three_stars" -> Items.NETHERITE_CHESTPLATE;
            case "tools/first_tool" -> Items.IRON_PICKAXE;
            case "tools/master_miner" -> Items.DIAMOND_PICKAXE;
            case "voidridden/first_kill" -> Items.WITHER_SKELETON_SKULL;
            case "voidridden/soul_shard" -> Items.AMETHYST_SHARD;
            case "wither_trial/first_trial", "wither_trial/trial_victory" -> Items.WITHER_SKELETON_SKULL;
            case "items/hidden" -> Items.GLASS_PANE;
            case "items/rarest_block" -> BuiltInRegistries.ITEM.getValue(Identifier.fromNamespaceAndPath("hypixel", "compact_deepslate_emerald_ore"));
            default -> Items.PAPER;
        };
    }
    private static Item hiddenAdvancementIcon(String id) {
        return switch (id) {
            case "dragon_warrior" -> Items.DRAGON_HEAD;
            case "deltarune_reference" -> Items.IRON_CHESTPLATE;
            case "camman18" -> Items.EMERALD_ORE;
            case "stuffed" -> Items.BUNDLE;
            case "beast", "beast_plus" -> Items.IRON_BLOCK;
            case "beast_plus_plus" -> Items.NETHERITE_SWORD;
            case "wither_king" -> Items.WITHER_SKELETON_SKULL;
            case "whyyyyy", "dumbass" -> Items.LAVA_BUCKET;
            case "golden", "shiny" -> Items.GOLD_INGOT;
            case "midas" -> Items.GOLDEN_PICKAXE;
            case "flash" -> Items.CLOCK;
            case "dumbass_part_2" -> Items.LAVA_BUCKET;
            case "mew", "mew_part_2", "mew_part_3" -> Items.CAT_SPAWN_EGG;
            case "weak" -> Items.WOODEN_SWORD;
            case "mentally_challenged" -> Items.NETHER_STAR;
            case "deja_vu" -> Items.EMERALD;
            case "overqualified" -> Items.ZOMBIE_HEAD;
            case "full_inventory" -> DatapackItems.SOUL_BLADE;
            case "hidden" -> Items.GLASS_PANE;
            default -> Items.BOOK;
        };
    }
    private static int clampAdvancementPage(int page) {
        int pages = Math.max(1, (ADVANCEMENT_LIST.length + 6) / 7);
        return Math.max(0, Math.min(page, pages - 1));
    }

    private static void populateAdvancementPage(ServerPlayer player, SimpleContainer container, int page) {
        int[] slots = {10,11,12,13,14,15,16};
        for (int i = 0; i < 7; i++) {
            int index = page * 7 + i;
            ItemStack stack = ItemStack.EMPTY;
            if (index < ADVANCEMENT_LIST.length) {
                String[] entry = ADVANCEMENT_LIST[index];
                Item item = advancementIcon(entry[0], entry[1]);
                stack = advancementDisplay(player, entry[0], entry[1], entry[2], entry[3], item);
            }
            container.setItem(slots[i], stack);
        }
        container.setItem(18, icon(Items.ARROW, "Previous Page", "Go to the previous page."));
        container.setItem(22, icon(Items.BARRIER, "Back", "Return to the Menu."));
        container.setItem(26, icon(Items.ARROW, "Next Page", "Go to the next page."));
    }

    private static void changeAdvancementPage(ServerPlayer player, int page) {
        int next = clampAdvancementPage(page);
        ADVANCEMENT_PAGE.put(player.getUUID(), next);
        for (int slot = 0; slot < 27; slot++) player.containerMenu.getSlot(slot).set(ItemStack.EMPTY);
        int[] slots = {10,11,12,13,14,15,16};
        for (int i = 0; i < 7; i++) {
            int index = next * 7 + i;
            if (index >= ADVANCEMENT_LIST.length) continue;
            String[] entry = ADVANCEMENT_LIST[index];
            Item item = advancementIcon(entry[0], entry[1]);
            ItemStack stack = advancementDisplay(player, entry[0], entry[1], entry[2], entry[3], item);
            player.containerMenu.getSlot(slots[i]).set(stack);
        }
        player.containerMenu.getSlot(18).set(icon(Items.ARROW, "Previous Page", "Go to the previous page."));
        player.containerMenu.getSlot(22).set(icon(Items.BARRIER, "Back", "Return to the Menu."));
        player.containerMenu.getSlot(26).set(icon(Items.ARROW, "Next Page", "Go to the next page."));
        player.containerMenu.broadcastChanges();
    }

    private static void openSuperHidden(ServerPlayer player) {
        SimpleContainer c = filled(27);
        for (int i = 0; i < SUPER_HIDDEN_LIST.length; i++) {
            String[] e = SUPER_HIDDEN_LIST[i];
            Item icon = e[1].equals("mafia") ? Items.GOLD_INGOT : Items.BARRIER;
            List<String> lore = new ArrayList<>();
            boolean unlocked = isAdvancementDone(player, e[0], e[1])
                    || SkyblockAdvancements.isPending(player, e[0], e[1]);
            // Keep each Super Hidden description concealed until that achievement is unlocked.
            if (unlocked && !e[3].isEmpty()) lore.add(e[3]);
            lore.add("Reward: No reward");
            if (isAdvancementDone(player, e[0], e[1])) lore.add("Unlocked");
            else if (SkyblockAdvancements.isPending(player, e[0], e[1])) lore.add("Click to claim!");
            ItemStack stack = (isAdvancementDone(player, e[0], e[1]) || SkyblockAdvancements.isPending(player, e[0], e[1]))
                    ? glintIcon(icon, e[2], true, lore.toArray(new String[0]))
                    : icon(icon, e[2], lore.toArray(new String[0]));
            c.setItem(i == 0 ? 11 : 15, stack);
        }
        c.setItem(22, icon(Items.ARROW, "Back", "Return to the Menu."));
        open(player, c, MenuType.GENERIC_9x3, 3, "Super Hidden Advancements");
    }

    public static void openAdvancements(ServerPlayer player, int page, boolean hidden) {
        SkyblockAdvancements.checkOnMenuOpen(player);
        SimpleContainer c = filled(54);
        if (hidden) {
            for (int i=0;i<HIDDEN_LIST.length;i++) {
                String[] e=HIDDEN_LIST[i];
                c.setItem(i, advancementDisplay(player,e[0],e[1],e[2],e[3],hiddenAdvancementIcon(e[1])));
            }
            c.setItem(49,icon(Items.ARROW,"Back","Return to visible advancements."));
            open(player,c,MenuType.GENERIC_9x6,6,"Hidden Advancements");
            return;
        }
        c = filled(27);
        page=clampAdvancementPage(page);
        ADVANCEMENT_PAGE.put(player.getUUID(), page);
        populateAdvancementPage(player, c, page);
        open(player,c,MenuType.GENERIC_9x3,3,"Advancements");
    }

    public static void openStats(ServerPlayer player) {
        SkyblockPlayerState state = SkyblockPlayerState.get(player);
        SkyblockStats stats = state.applyPetStatBonuses(AccessoryBag.applyAdminRing(player, state.applyCategoryBonuses(
                SkyblockLevelBonuses.apply(VanillaWeaponStats.applyHeldWeapon(
                        ModArmorItems.getSkyblockStats(player), player.getMainHandItem()), state.level()))));
        stats = state.applyKeepInventoryPenalty(stats);
        stats = SkyblockAdvancements.applyStatBonuses(player, stats);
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
        c.setItem(20, icon(Items.WRITTEN_BOOK, "SkyBlock Guide", "Click to receive the guide book.", "Covers levels, mining, farming, combat,", "sacks, wardrobe, Bazaar, coins, and settings."));
        c.setItem(22, icon(Items.BARRIER, "Go Back", "Return to the Menu."));
        open(player, c, MenuType.GENERIC_9x3, 3, "Levels");
    }

    public static void setBazaarSearch(ServerPlayer player, String query) {
        if (!isCurrentBazaarSession(player)) clearBazaarSearch(player);
        String normalized = query == null ? "" : query.trim();
        if (normalized.equalsIgnoreCase("clear")) BAZAAR_SEARCH.remove(player.getUUID());
        else if (!normalized.isBlank()) BAZAAR_SEARCH.put(player.getUUID(), normalized);
        BAZAAR_PAGE.put(player.getUUID(), 0);
        String category = BAZAAR_CATEGORY.getOrDefault(player.getUUID(), "Mining");
        openBazaarItems(player, category);
    }

    public static void setBazaarAmount(ServerPlayer player, int amount) {
        BAZAAR_AMOUNT.put(player.getUUID(), Math.max(1, Math.min(2304, amount)));
        Item selected = BAZAAR_SELECTED.get(player.getUUID());
        if (selected != null) openBazaarItem(player, selected);
    }

    public static void setBazaarPrice(ServerPlayer player, long price) {
        BAZAAR_PRICE.put(player.getUUID(), Math.max(1L, price));
        Item selected = BAZAAR_SELECTED.get(player.getUUID());
        if (selected != null) openBazaarItem(player, selected);
    }

    /** Prevents GUI icons from being picked up and routes button clicks. */
    public static boolean handleMenuClick(ServerPlayer player, int slot, int button, ContainerInput clickType) {
        if (WardrobeHandler.handleMenuClick(player, slot, button, clickType)) return true;
        OpenMenu open = OPEN_MENUS.get(player.getUUID());
        if (open == null || player.containerMenu.containerId != open.containerId()) return false;
        String title = open.title();
        int size = open.size();
        if (slot < 0 || slot >= size) return false;
        if (title.equals("SELL") && slot == 22 && clickType == ContainerInput.PICKUP) return false;
        if (clickType != ContainerInput.PICKUP) return true;
        if (button != 0 && button != 1) return true;

        AnomalousPane anomaly = ANOMALOUS_PANES.get(player.getUUID());
        if (anomaly != null && anomaly.containerId() == open.containerId() && anomaly.slot() == slot) {
            ANOMALOUS_PANES.remove(player.getUUID());
            SkyblockAdvancements.award(player, "items", "hidden");
            SkyblockAdvancements.claim(player, "items", "hidden");
            return true;
        }

        if (title.equals("Bazaar Mining Groups")) {
            if (handleBazaarSidebarClick(player, slot)) return true;
            if (slot == 10) openBazaarItems(player, "Mining", "All");
            else if (slot == 12) openBazaarItems(player, "Mining", "Ores");
            else if (slot == 14) openBazaarItems(player, "Mining", "Compact");
            else if (slot == 16) openBazaarItems(player, "Mining", "Raw Materials");
            else if (slot == 28) openBazaarItems(player, "Mining", "Ingots");
            else if (slot == 30) openBazaarItems(player, "Mining", "Blocks");
            else if (slot == 32) openBazaarItems(player, "Mining", "Stone & Misc");
            else if (slot == 34) openBazaarGemstoneTypes(player);
            else if (slot == 49) openBazaar(player);
            return true;
        }
        if (title.equals("Bazaar Gemstone Types")) {
            if (handleBazaarSidebarClick(player, slot)) return true;
            String[] types = {"Ruby", "Amethyst", "Jade", "Amber", "Topaz", "Sapphire", "Jasper", "Opal"};
            if (slot >= 10 && slot <= 17) openBazaarGemstoneQualities(player, types[slot - 10]);
            else if (slot == 49) openBazaar(player);
            return true;
        }
        if (title.equals("Bazaar Gemstone Qualities")) {
            if (handleBazaarSidebarClick(player, slot)) return true;
            String type = BAZAAR_GEM_TYPE.getOrDefault(player.getUUID(), "Ruby");
            String[] qualities = {"Rough", "Flawed", "Fine", "Flawless", "Perfect"};
            if (slot >= 10 && slot <= 14) {
                Item gem = findBazaarItem("hypixel", qualities[slot - 10].toLowerCase(java.util.Locale.ROOT) + "_" + type.toLowerCase(java.util.Locale.ROOT) + "_gemstone");
                if (gem != Items.AIR) openBazaarItem(player, gem);
            } else if (slot == 15) {
                Item core = findBazaarItem("hypixel", type.toLowerCase(java.util.Locale.ROOT) + "_gemstone_core");
                if (core != Items.AIR) openBazaarItem(player, core);
            } else if (slot == 49) openBazaarGemstoneTypes(player);
            return true;
        }
        if (title.equals("Bazaar")) {
            openBazaarItems(player, "All");
            return true;
        }
        if (title.startsWith("Bazaar: ")) {
            String category = title.substring("Bazaar: ".length());
            if (handleBazaarSidebarClick(player, slot)) return true;
            if (slot == 46) {
                player.sendSystemMessage(Component.literal("Use /bazaar search <item name>. Use /bazaar search clear to remove the filter.")
                        .withStyle(ChatFormatting.YELLOW));
                return true;
            }
            if (slot == 49) { clearBazaarSearch(player); OPEN_MENUS.remove(player.getUUID()); player.closeContainer(); return true; }
            if (slot == 47 || slot == 48) {
                player.sendSystemMessage(Component.literal("Bulk selling from this menu is not available yet.")
                        .withStyle(ChatFormatting.YELLOW));
                return true;
            }
            if (slot == 50) { openBazaarOrders(player); return true; }
            if (slot == 51) {
                player.sendSystemMessage(Component.literal("Bazaar settings are not available yet.")
                        .withStyle(ChatFormatting.YELLOW));
                return true;
            }
            if (slot == 52 || slot == 53) {
                int page = BAZAAR_PAGE.getOrDefault(player.getUUID(), 0);
                BAZAAR_PAGE.put(player.getUUID(), Math.max(0, page + (slot == 52 ? -1 : 1)));
                openBazaarItems(player, category);
                return true;
            }
            String filter = BAZAAR_FILTER.getOrDefault(player.getUUID(), "All");
            List<Item> items = new ArrayList<>(bazaarItems(category).stream().filter(item -> {
                if (!matchesBazaarFilter(item, category, filter)) return false;
                String query = BAZAAR_SEARCH.getOrDefault(player.getUUID(), "").toLowerCase(java.util.Locale.ROOT);
                if (query.isBlank()) return true;
                return new ItemStack(item).getHoverName().getString().toLowerCase(java.util.Locale.ROOT).contains(query)
                        || BuiltInRegistries.ITEM.getKey(item).toString().toLowerCase(java.util.Locale.ROOT).contains(query);
            }).toList());
            if (BAZAAR_SORT.getOrDefault(player.getUUID(), "Name").equals("Value"))
                items.sort(java.util.Comparator.comparingLong((Item item) -> CoinEconomy.sellPrice(new ItemStack(item))).reversed());
            else items.sort(java.util.Comparator.comparing(item -> new ItemStack(item).getHoverName().getString(), String.CASE_INSENSITIVE_ORDER));
            int index = BAZAAR_PAGE.getOrDefault(player.getUUID(), 0) * 40 + bazaarProductIndex(slot);
            if (slot >= 0 && slot <= 44 && slot % 9 != 0
                    && index >= 0 && index < items.size()) openBazaarItem(player, items.get(index));
            return true;
        }
        if (title.equals("Bazaar Item")) {
            if (slot == 40) {
                Item selected = BAZAAR_SELECTED.get(player.getUUID());
                if (selected != null) openBazaarOrderBook(player, selected);
                return true;
            }
            Item item = BAZAAR_SELECTED.get(player.getUUID());
            if (item == null) { openBazaar(player); return true; }
            BazaarMarket market = BazaarMarket.get((ServerLevel) player.level());
            int amount = BAZAAR_AMOUNT.getOrDefault(player.getUUID(), 1);
            long price = BAZAAR_PRICE.getOrDefault(player.getUUID(), Math.max(1L, CoinEconomy.sellPrice(new ItemStack(item))));
            if (slot == 10) {
                int count = market.buyNow(player, item, amount);
                player.sendSystemMessage(Component.literal(count > 0 ? "Bought " + count + " " + new ItemStack(item).getHoverName().getString() + "." : "No matching sell offers or insufficient coins.")
                        .withStyle(count > 0 ? ChatFormatting.GREEN : ChatFormatting.RED));
                openBazaarItem(player, item);
            } else if (slot == 12) {
                int count = market.sellNow(player, item, amount);
                player.sendSystemMessage(Component.literal(count > 0 ? "Sold " + count + " " + new ItemStack(item).getHoverName().getString() + "." : "No matching buy orders or you do not have the item.")
                        .withStyle(count > 0 ? ChatFormatting.GREEN : ChatFormatting.RED));
                openBazaarItem(player, item);
            } else if (slot == 14) {
                boolean ok = market.createBuyOrder(player, item, amount, price);
                player.sendSystemMessage(Component.literal(ok ? "Buy order created. Coins have been reserved." : "Not enough coins for that buy order.")
                        .withStyle(ok ? ChatFormatting.GREEN : ChatFormatting.RED));
                openBazaarItem(player, item);
            } else if (slot == 16) {
                boolean ok = market.createSellOffer(player, item, amount, price);
                player.sendSystemMessage(Component.literal(ok ? "Sell offer created. Items have been reserved." : "You do not have enough of that item.")
                        .withStyle(ok ? ChatFormatting.GREEN : ChatFormatting.RED));
                openBazaarItem(player, item);
            } else if (slot == 28 || slot == 30) {
                long step = Math.max(1L, price / 10L);
                BAZAAR_PRICE.put(player.getUUID(), slot == 28 ? Math.max(1L, price - step)
                        : (price > Long.MAX_VALUE - step ? Long.MAX_VALUE : price + step));
                openBazaarItem(player, item);
            } else if (slot == 32 || slot == 33) {
                player.sendSystemMessage(Component.literal("Set an exact amount with /bazaar amount <number> (1-2,304).")
                        .withStyle(ChatFormatting.YELLOW));
                openBazaarItem(player, item);
            } else if (slot == 34) {
                int inventoryAmount = 0;
                for (int i = 0; i < player.getInventory().getContainerSize(); i++) {
                    ItemStack stack = player.getInventory().getItem(i);
                    if (stack.is(item)) inventoryAmount += stack.getCount();
                }
                BAZAAR_AMOUNT.put(player.getUUID(), Math.max(1, Math.min(2304, inventoryAmount)));
                openBazaarItem(player, item);
            } else if (slot == 48) {
                openBazaarOrders(player);
            } else if (slot == 45) {
                openBazaarItems(player, BAZAAR_CATEGORY.getOrDefault(player.getUUID(), "Mining"));
            } else if (slot == 50) {
                openBazaar(player);
            } else if (slot == 49) {
                clearBazaarSearch(player);
                OPEN_MENUS.remove(player.getUUID());
                player.closeContainer();
            }
            return true;
        }
        if (title.equals("Bazaar Order Book")) {
            if (slot == 49) {
                Item item = BAZAAR_SELECTED.get(player.getUUID());
                if (item != null) openBazaarItem(player, item); else openBazaar(player);
            }
            return true;
        }
        if (title.equals("Bazaar Orders")) {
            if (slot == 49) {
                Item item = BAZAAR_SELECTED.get(player.getUUID());
                if (item != null) openBazaarItem(player, item); else openBazaar(player);
            } else {
                List<UUID> ids = BAZAAR_ORDER_SLOTS.getOrDefault(player.getUUID(), List.of());
                if (slot >= 0 && slot < ids.size()) {
                    boolean cancelled = BazaarMarket.get((ServerLevel) player.level()).cancel(player, ids.get(slot));
                    player.sendSystemMessage(Component.literal(cancelled ? "Order cancelled and escrow returned." : "Could not cancel that order.")
                            .withStyle(cancelled ? ChatFormatting.GREEN : ChatFormatting.RED));
                    openBazaarOrders(player);
                }
            }
            return true;
        }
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
        if (title.equals("Advancements")) {
            int page=ADVANCEMENT_PAGE.getOrDefault(player.getUUID(), 0);
            int pages=(ADVANCEMENT_LIST.length+6)/7;
            if(slot==18&&page>0)changeAdvancementPage(player,page-1);
            else if(slot==22){ADVANCEMENT_PAGE.remove(player.getUUID());openMain(player);}
            else if(slot==26){
                if(page<pages-1)changeAdvancementPage(player,page+1);
                else {
                    long now=System.currentTimeMillis();long[] s=HIDDEN_CLICKS.get(player.getUUID());
                    if(s==null||now-s[0]>10000L)s=new long[]{now,1};else s=new long[]{s[0],s[1]+1};
                    if(s[1]>=10){HIDDEN_CLICKS.remove(player.getUUID());openAdvancements(player,page,true);}
                    else {HIDDEN_CLICKS.put(player.getUUID(),s);}
                }
            } else if(slot>=10&&slot<=16) {
                int index = page * 7 + slot - 10;
                if (index >= 0 && index < ADVANCEMENT_LIST.length) {
                    String[] entry = ADVANCEMENT_LIST[index];
                    if (SkyblockAdvancements.claim(player, entry[0], entry[1]))
                        openAdvancements(player, page, false);
                }
            }
            return true;
        } else if(title.equals("Hidden Advancements")) {
            if(slot==49)openAdvancements(player,(ADVANCEMENT_LIST.length-1)/7,false);
            else if(slot>=0&&slot<HIDDEN_LIST.length) {
                String[] entry = HIDDEN_LIST[slot];
                if (SkyblockAdvancements.claim(player, entry[0], entry[1]))
                    openAdvancements(player, 0, true);
            }
            return true;
        } else if (title.equals("Super Hidden Advancements")) {
            if (slot == 22) {
                openMain(player);
            } else if (slot == 15) {
                SkyblockPlayerState.get(player).recordNotGonnaWorkBudClick(player);
                openSuperHidden(player);
            }
            return true;
        }
        if (title.equals("Menu")) {
            switch (slot) {
                case 0 -> openBazaar(player);
                case 1 -> openStats(player);
                case 2 -> AccessoryBag.open(player);
                case 3 -> openLevels(player);
                case 4 -> WardrobeHandler.open(player);
                case 5 -> { SkyblockPlayerState.get(player).toggleLevelMessages(); openMain(player); }
                case 6 -> { SkyblockPlayerState.get(player).toggleKeepInventory(); openMain(player); }
                case 7 -> { SkyblockPlayerState.get(player).toggleAutoPickup(); openMain(player); }
                case 8 -> openSell(player);
                case 9 -> openAdvancements(player,0,false);
                case 10 -> { if (SkyblockPlayerState.get(player).superHiddenTabUnlocked()) openSuperHidden(player); }
            }
        } else if ((title.equals("Stats") && slot == 49) || (title.equals("Levels") && slot == 22)) {
            openMain(player);
        } else if (title.equals("Levels") && slot == 20) {
            SkyblockPlayerState.get(player).sendTutorial(player);
            openLevels(player);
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
                UUID.nameUUIDFromBytes("hypixel:sell_menu".getBytes(StandardCharsets.UTF_8)),
                "Sell", properties);
        ItemStack stack = new ItemStack(Items.PLAYER_HEAD);
        stack.set(DataComponents.PROFILE, ResolvableProfile.createResolved(gameProfile));
        stack.set(DataComponents.CUSTOM_NAME, Component.literal("SELL")
                .withStyle(style -> style.withColor(ChatFormatting.GOLD)
                        .withUnderlined(true).withBold(true).withItalic(false)));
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
        // One pane in 25 menu openings is deliberately inconsistent with the other panes.
        int anomalousSlot = -1;
        if (player.getRandom().nextInt(25) == 0) {
            List<Integer> panes = new ArrayList<>();
            for (int i = 0; i < c.getContainerSize(); i++) {
                ItemStack stack = c.getItem(i);
                if (!stack.isEmpty() && (BuiltInRegistries.ITEM.getKey(stack.getItem()).getPath().endsWith("stained_glass_pane")
                        || BuiltInRegistries.ITEM.getKey(stack.getItem()).getPath().equals("glass_pane")))
                    panes.add(i);
            }
            if (!panes.isEmpty()) {
                anomalousSlot = panes.get(player.getRandom().nextInt(panes.size()));
                ItemStack pane = c.getItem(anomalousSlot).copy();
                boolean glint = pane.getOrDefault(DataComponents.ENCHANTMENT_GLINT_OVERRIDE, false);
                pane.set(DataComponents.ENCHANTMENT_GLINT_OVERRIDE, !glint);
                c.setItem(anomalousSlot, pane);
            }
        }
        int menuId = player.openMenu(new SimpleMenuProvider(
                (id, inventory, owner) -> new ChestMenu(type, id, inventory, c, rows),
                Component.literal(title))).orElse(-1);
        OPEN_MENUS.put(player.getUUID(), new OpenMenu(menuId, title, c.getContainerSize()));
        if (anomalousSlot >= 0 && menuId >= 0) {
            ANOMALOUS_PANES.put(player.getUUID(), new AnomalousPane(menuId, anomalousSlot));
        } else {
            ANOMALOUS_PANES.remove(player.getUUID());
        }
    }
}
