package dev.hypixelcustomrecipe;

import net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

import java.util.HashMap;
import java.util.Map;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/** Per-player coins, kill rewards, and the item valuation table for the SELL menu. */
public final class CoinEconomy {
    private static final Map<Item, Long> SELL_PRICES = new HashMap<>();

    private CoinEconomy() {}

    public static void initialize() {
        registerPrices();
        ServerLivingEntityEvents.AFTER_DEATH.register((entity, source) -> {
            if (entity instanceof ServerPlayer) return;
            Entity killer = source.getEntity();
            if (!(killer instanceof ServerPlayer player) || !player.isAlive()) return;
            long base = baseMobCoins(entity);
            if (base <= 0) return;
            double coefficient = 0.01D;
            String id = BuiltInRegistries.ENTITY_TYPE.getKey(entity.getType()).getPath();
            if (id.startsWith("voidridden_") && id.equals("voidridden_ravager")) {
                coefficient = 0.03D;
            } else if (id.equals("wither") || id.equals("warden") || id.equals("ender_dragon")) {
                coefficient = 0.02D;
            }
            int level = SkyblockPlayerState.get(player).level();
            long reward = scaledReward(base, level, coefficient);
            SkyblockPlayerState.get(player).addCoins(player, reward);
        });
    }

    private static long scaledReward(long base, int level, double coefficient) {
        double value = Math.pow(base, 1.0D + Math.max(0, level) * coefficient);
        if (!Double.isFinite(value) || value >= Long.MAX_VALUE) return Long.MAX_VALUE;
        return Math.max(1L, (long) Math.ceil(value));
    }

    private static long baseMobCoins(LivingEntity entity) {
        String id = BuiltInRegistries.ENTITY_TYPE.getKey(entity.getType()).getPath();
        if (id.startsWith("voidridden_")) {
            return switch (id) {
                case "voidridden_creeper" -> 250L;
                case "voidridden_spider" -> 300L;
                case "voidridden_zombie" -> 325L;
                case "voidridden_skeleton" -> 350L;
                case "voidridden_enderman" -> 400L;
                case "voidridden_ravager" -> 2500L;
                default -> 0L;
            };
        }
        return switch (id) {
            case "wither", "warden", "ender_dragon" -> 500L;
            case "vex" -> 45L;
            case "vindicator" -> 50L;
            case "evoker" -> 80L;
            case "ravager" -> 85L;
            case "wither_skeleton" -> 70L;
            case "blaze" -> 65L;
            default -> {
                MobCategory category = entity.getType().getCategory();
                if (category == MobCategory.CREATURE || category == MobCategory.WATER_CREATURE
                        || category == MobCategory.AMBIENT || category == MobCategory.AXOLOTLS
                        || category == MobCategory.WATER_AMBIENT
                        || category == MobCategory.UNDERGROUND_WATER_CREATURE) {
                    yield 5L;
                }
                if (category != MobCategory.MONSTER) yield 0L;
                if (entity.level().dimension() == net.minecraft.world.level.Level.NETHER) {
                    yield id.equals("enderman") ? 40L : 60L;
                }
                yield 40L;
            }
        };
    }

    public static long sellPrice(ItemStack stack) {
        if (stack.isEmpty()) return 0L;
        Item item = stack.getItem();
        Long exact = SELL_PRICES.get(item);
        if (exact != null) return exact;
        String path = BuiltInRegistries.ITEM.getKey(item).getPath();
        if (path.endsWith("_seeds") || path.equals("wheat_seeds") || path.equals("beetroot_seeds")) return 1L;
        if (path.endsWith("_log") || path.endsWith("_wood")
                || path.startsWith("stripped_") && (path.endsWith("_log") || path.endsWith("_wood"))) return 3L;
        if (path.equals("stone") || path.equals("cobblestone") || path.equals("deepslate")
                || path.equals("cobbled_deepslate") || path.equals("netherrack")
                || path.equals("blackstone") || path.equals("gravel") || path.equals("sand")
                || path.equals("red_sand") || path.equals("flint")) return 1L;
        return 0L;
    }

    public static List<Item> sellableItems() {
        return BuiltInRegistries.ITEM.stream()
                .filter(item -> sellPrice(new ItemStack(item)) > 0L)
                .sorted(Comparator.comparing(item -> BuiltInRegistries.ITEM.getKey(item).toString()))
                .toList();
    }

    private static void registerPrices() {
        // Common mining blocks and materials.
        price(1, "stone", "cobblestone", "deepslate", "cobbled_deepslate", "netherrack",
                "blackstone", "gravel", "sand", "red_sand", "flint");
        price(5, "obsidian");
        price(2, "clay_ball");
        price(8, "clay");
        price(3, "coal", "redstone");
        price(4, "raw_copper", "lapis_lazuli");
        price(5, "copper_ingot");
        price(8, "raw_iron");
        price(10, "iron_ingot");
        price(12, "raw_gold");
        price(15, "gold_ingot");
        price(8, "quartz");
        price(30, "diamond");
        price(35, "emerald");
        price(100, "ancient_debris");
        price(150, "netherite_scrap");
        price(600, "netherite_ingot");

        // Ore blocks.
        price(4, "coal_ore", "redstone_ore");
        price(5, "deepslate_coal_ore", "copper_ore", "lapis_ore");
        price(6, "deepslate_copper_ore", "deepslate_lapis_ore", "deepslate_redstone_ore");
        price(9, "iron_ore");
        price(10, "deepslate_iron_ore");
        price(14, "gold_ore", "nether_gold_ore");
        price(15, "deepslate_gold_ore");
        price(33, "diamond_ore");
        price(40, "deepslate_diamond_ore");
        price(39, "emerald_ore");
        price(1500, "deepslate_emerald_ore");
        price(9, "nether_quartz_ore");

        // Accepted compact-item values, plus a modest premium for the newer compact materials.
        customPrice(92, "compact_iron_ingot");
        customPrice(828, "compact_iron_block");
        customPrice(137, "compact_gold_ingot");
        customPrice(1234, "compact_gold_block");
        customPrice(264, "compact_diamond");
        customPrice(2376, "compact_diamond_block");
        customPrice(54, "compact_coal");
        customPrice(510, "compact_coal_block");
        customPrice(72, "compact_copper");
        customPrice(680, "compact_copper_block");
        customPrice(54, "compact_redstone");
        customPrice(510, "compact_redstone_block");
        customPrice(72, "compact_lapis");
        customPrice(680, "compact_lapis_block");
        customPrice(625, "compact_emerald");
        customPrice(5907, "compact_emerald_block");
        customPrice(143, "compact_quartz");
        customPrice(1350, "compact_quartz_block");
        customPrice(10710, "compact_netherite_ingot");
        customPrice(101227, "compact_netherite_block");
        customPrice(945, "compact_ancient_debris");
        customPrice(14175, "compact_deepslate_emerald_ore");
        customPrice(0, "super_compact_deepslate_emerald_ore");

        // Gemstones: all eight types, with the agreed five-tier values.
        gemPrices("ruby", 5, 21, 87, 357, 1464);
        gemPrices("amethyst", 5, 21, 87, 357, 1464);
        gemPrices("amber", 6, 25, 101, 415, 1700);
        gemPrices("topaz", 7, 29, 119, 488, 2001);
        gemPrices("sapphire", 8, 33, 135, 554, 2271);
        gemPrices("jade", 8, 33, 135, 554, 2271);
        gemPrices("opal", 12, 50, 205, 841, 3447);
        gemPrices("jasper", 15, 62, 254, 1041, 4268);
        customPrice(250, "rainbow_gem");

        // Farming.
        price(3, "wheat", "carrot", "potato", "cocoa_beans", "glow_berries", "apple");
        price(2, "beetroot", "sugar_cane", "cactus", "sweet_berries", "brown_mushroom",
                "red_mushroom");
        price(1, "melon_slice", "kelp", "bamboo");
        price(9, "melon");
        price(5, "pumpkin", "chorus_fruit");
        price(30, "hay_block");
        price(2, "dried_kelp");
        price(4, "nether_wart");

        // Combat loot.
        price(2, "rotten_flesh", "bone", "arrow", "feather");
        price(3, "string", "rabbit_hide", "ink_sac");
        price(4, "spider_eye", "gunpowder");
        price(5, "slime_ball", "prismarine_shard", "prismarine_crystals");
        price(8, "magma_cream", "glow_ink_sac", "rabbit_foot");
        price(12, "blaze_rod");
        price(15, "ender_pearl", "phantom_membrane", "breeze_rod");
        price(40, "ghast_tear");
        price(150, "wither_skeleton_skull");
        price(1000, "nether_star");
        price(30, "shulker_shell", "nautilus_shell");
        price(100, "trident");
        price(50, "dragon_breath");
        price(5, "wind_charge");
        price(500, "heavy_core");
        price(20, "turtle_scute");
    }

    private static void gemPrices(String type, long rough, long flawed, long fine, long flawless, long perfect) {
        customPrice(rough, "rough_" + type + "_gemstone");
        customPrice(flawed, "flawed_" + type + "_gemstone");
        customPrice(fine, "fine_" + type + "_gemstone");
        customPrice(flawless, "flawless_" + type + "_gemstone");
        customPrice(perfect, "perfect_" + type + "_gemstone");
    }

    private static void price(long value, String... paths) {
        for (String path : paths) {
            Item item = BuiltInRegistries.ITEM.getValue(Identifier.fromNamespaceAndPath("minecraft", path));
            if (item != Items.AIR) SELL_PRICES.put(item, value);
        }
    }

    private static void customPrice(long value, String path) {
        Item item = BuiltInRegistries.ITEM.getValue(Identifier.fromNamespaceAndPath("hypixelcustomrecipe", path));
        if (item == Items.AIR) item = BuiltInRegistries.ITEM.getValue(Identifier.fromNamespaceAndPath("hypixel", path));
        if (item != Items.AIR) SELL_PRICES.put(item, value);
    }
}
