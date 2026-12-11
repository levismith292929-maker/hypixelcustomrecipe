package dev.hypixelcustomrecipe;

import com.google.common.collect.ImmutableMultimap;
import com.mojang.authlib.GameProfile;
import com.mojang.authlib.properties.Property;
import com.mojang.authlib.properties.PropertyMap;
import eu.pb4.polymer.core.api.item.SimplePolymerItem;
import net.fabricmc.fabric.api.networking.v1.context.PacketContext;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.ResolvableProfile;
import net.minecraft.world.item.Items;
import net.minecraft.core.component.DataComponents;
import net.minecraft.world.item.component.ItemLore;
import net.minecraft.world.item.component.ItemAttributeModifiers;
import net.minecraft.world.entity.EquipmentSlotGroup;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;

import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.UUID;
import java.util.List;

/**
 * Real registered item IDs for items that were previously represented by
 * vanilla items plus custom_data in the old datapack.
 */
public final class DatapackItems {
    private static final String NAMESPACE = "hypixel";

    public static final Item AOTV = register("aotv", "Aspect of the Void", Items.DIAMOND_SWORD,
            "Damage: 120", "Strength: 100",
            "Ability: Instant Transmission  RIGHT CLICK",
            "Sneak to preview your destination.",
            "Teleport to the targeted block.",
            "Mana Cost: 50",
            "Cooldown: 3 ticks");
    public static final Item AOTD = register("aotd", "Aspect of the Dragon", Items.NETHERITE_SWORD,
            "Damage: 225", "Strength: 100",
            "Ability: Dragon Rage  RIGHT CLICK",
            "Breathe fire up to 15 blocks in a wide cone in the direction you look.",
            "Deals 100 base ability damage. Scales with Strength and Intelligence.",
            "Mana Cost: 80",
            "Cooldown: 12 ticks", "Supports Auto-Smelt.");
    public static final Item ASTRAEA = registerColored("astraea", "Astraea", Items.NETHERITE_SWORD, 0xFF55FF,
            "Damage: 270", "Strength: 150", "Defense: 250", "Intelligence: 50",
            "Ability: Wither Shield  RIGHT CLICK",
            "Gain Resistance II and Absorption IV for 10 seconds.",
            "Mana Cost: 40",
            "Cooldown: 10 seconds", "Supports Auto-Smelt.");
    public static final Item HYPERION = registerColored("hyperion", "Hyperion", Items.NETHERITE_SWORD, 0xFFAA00,
            "Damage: 260", "Strength: 150", "Intelligence: 350",
            "Ability: Implosion  RIGHT CLICK",
            "Deals 200 base ability damage to enemies within 5 blocks.",
            "Scales with Strength and Intelligence.",
            "Mana Cost: 150",
            "Cooldown: 5 seconds", "Supports Auto-Smelt.");
    public static final Item VOIDSPLIT_KATANA = register("voidsplit_katana", "Voidsplit Katana", Items.NETHERITE_SWORD,
            "A katana infused with the Void.", "Supports Auto-Smelt.");
    public static final Item SOUL_BLADE = register("soul_blade", "Soul Blade", Items.NETHERITE_HOE,
            "Ability: Soul Slash  RIGHT CLICK",
            "Unleash a slash that deals true damage based on the target's maximum Health.",
            "Wither Trial damage is capped at 1% of maximum Health per hit.",
            "Cannot critically strike Wither Trial bosses.",
            "Deals up to 50,000 damage to Goldor's shield crystals.",
            "Mana Cost: 100",
            "Cooldown: 1 tick", "Supports Auto-Smelt.");
    public static final Item NECRONS_SCYTHE = register("necrons_scythe", "Necron's Scythe", Items.DIAMOND_HOE,
            "Ability: Rainbow Requiem  RIGHT CLICK",
            "Strikes every tick for 10 ticks.",
            "Hold RIGHT CLICK to repeat the attack.",
            "Range: 3 blocks",
            "Deals a percentage of current Health each tick, based on the target's maximum Health.",
            "Minimum damage: 0.5% (at least 1 Health) per tick.",
            "Passive: Every 50 hits, unleash a Rainbow Slash.",
            "Deals 50% of the target's scaled maximum Health as true damage.",
            "Mana Cost: 1",
            "No cooldown", "Supports Auto-Smelt.");
    public static final Item ATOMSPLIT_KATANA = register("atomsplit_katana", "Atomsplit Katana", Items.NETHERITE_SWORD,
            "Damage: 305", "Strength: 100", "Crit Damage: 50%", "Intelligence: 300", "Supports Auto-Smelt.");
    public static final Item LIVID_DAGGER = register("livid_dagger", "Livid Dagger", Items.DIAMOND_SWORD,
            "Damage: 210", "Strength: 60", "Crit Chance: 100%", "Crit Damage: 50%", "Supports Auto-Smelt.");
    public static final Item DARK_CLAYMORE = register("dark_claymore", "Dark Claymore", Items.NETHERITE_SWORD,
            "Damage: 500", "Strength: 100", "Crit Damage: 100%", "Supports Auto-Smelt.");
    public static final Item HALBERD_OF_THE_SHREDDED = register("halberd_of_the_shredded", "Halberd of the Shredded", Items.NETHERITE_AXE,
            "Damage: 140", "Strength: 115");
    public static final Item COMPACT_IRON_INGOT = registerStackableGlint("compact_iron_ingot", "Compact Iron Ingot", Items.IRON_INGOT, "Crafted from 8 Iron Ingots and 1 Block of Iron.");
    public static final Item COMPACT_IRON_BLOCK = registerStackableGlint("compact_iron_block", "Compact Iron Block", Items.IRON_BLOCK, "Crafted from 9 Compact Iron Ingots.");
    public static final Item COMPACT_GOLD_INGOT = registerStackableGlint("compact_gold_ingot", "Compact Gold Ingot", Items.GOLD_INGOT, "Crafted from 8 Gold Ingots and 1 Block of Gold.");
    public static final Item COMPACT_GOLD_BLOCK = registerStackableGlint("compact_gold_block", "Compact Gold Block", Items.GOLD_BLOCK, "Crafted from 9 Compact Gold Ingots.");
    public static final Item COMPACT_COAL = registerStackableGlint("compact_coal", "Compact Coal", Items.COAL, "Crafted from 8 Coal and 1 Block of Coal.");
    public static final Item COMPACT_COAL_BLOCK = registerStackableGlint("compact_coal_block", "Compact Coal Block", Items.COAL_BLOCK, "Crafted from 9 Compact Coal.");
    public static final Item COMPACT_COPPER = registerStackableGlint("compact_copper", "Compact Copper", Items.RAW_COPPER, "Crafted from 8 Raw Copper and 1 Block of Raw Copper.");
    public static final Item COMPACT_COPPER_BLOCK = registerStackableGlint("compact_copper_block", "Compact Copper Block", Items.RAW_COPPER_BLOCK, "Crafted from 9 Compact Copper.");
    public static final Item COMPACT_REDSTONE = registerStackableGlint("compact_redstone", "Compact Redstone", Items.REDSTONE, "Crafted from 8 Redstone Dust and 1 Block of Redstone.");
    public static final Item COMPACT_REDSTONE_BLOCK = registerStackableGlint("compact_redstone_block", "Compact Redstone Block", Items.REDSTONE_BLOCK, "Crafted from 9 Compact Redstone.");
    public static final Item COMPACT_LAPIS = registerStackableGlint("compact_lapis", "Compact Lapis Lazuli", Items.LAPIS_LAZULI, "Crafted from 8 Lapis Lazuli and 1 Block of Lapis Lazuli.");
    public static final Item COMPACT_LAPIS_BLOCK = registerStackableGlint("compact_lapis_block", "Compact Lapis Lazuli Block", Items.LAPIS_BLOCK, "Crafted from 9 Compact Lapis Lazuli.");
    public static final Item COMPACT_DIAMOND = registerStackableGlint("compact_diamond", "Compact Diamond", Items.DIAMOND, "Crafted from 8 Diamonds and 1 Block of Diamond.");
    public static final Item COMPACT_DIAMOND_BLOCK = registerStackableGlint("compact_diamond_block", "Compact Diamond Block", Items.DIAMOND_BLOCK, "Crafted from 9 Compact Diamonds.");
    public static final Item COMPACT_EMERALD = registerStackableGlint("compact_emerald", "Compact Emerald", Items.EMERALD, "Crafted from 8 Emeralds and 1 Block of Emerald.");
    public static final Item COMPACT_EMERALD_BLOCK = registerStackableGlint("compact_emerald_block", "Compact Emerald Block", Items.EMERALD_BLOCK, "Crafted from 9 Compact Emeralds.");
    public static final Item COMPACT_QUARTZ = registerStackableGlint("compact_quartz", "Compact Nether Quartz", Items.QUARTZ, "Crafted from 8 Nether Quartz and 1 Block of Quartz.");
    public static final Item COMPACT_QUARTZ_BLOCK = registerStackableGlint("compact_quartz_block", "Compact Nether Quartz Block", Items.QUARTZ_BLOCK, "Crafted from 9 Compact Nether Quartz.");
    public static final Item COMPACT_NETHERITE_INGOT = registerStackableGlint("compact_netherite_ingot", "Compact Netherite Ingot", Items.NETHERITE_INGOT, "Crafted from 8 Netherite Ingots and 1 Block of Netherite.");
    public static final Item COMPACT_NETHERITE_BLOCK = registerStackableGlint("compact_netherite_block", "Compact Netherite Block", Items.NETHERITE_BLOCK, "Crafted from 9 Compact Netherite Ingots.");
    public static final Item COMPACT_ANCIENT_DEBRIS = registerStackableGlint("compact_ancient_debris", "Compact Ancient Debris", Items.ANCIENT_DEBRIS, "Crafted from 9 Ancient Debris.");
    public static final Item COMPACT_DEEPSLATE_EMERALD_ORE = registerStackableGlint("compact_deepslate_emerald_ore", "Compact Deepslate Emerald Ore", Items.DEEPSLATE_EMERALD_ORE, "Crafted from 9 Deepslate Emerald Ore.");
    public static final Item SUPER_COMPACT_DEEPSLATE_EMERALD_ORE = registerStackableGlint("super_compact_deepslate_emerald_ore", "Super Compact Deepslate Emerald Ore", Items.DEEPSLATE_EMERALD_ORE, "A joke item. No use, purpose, or value.");
    public static final Item GOLDEN_GEM = registerProfileHead("golden_gem", "Golden Gem", null,
            "eyJ0ZXh0dXJlcyI6eyJTS0lOIjp7InVybCI6Imh0dHA6Ly90ZXh0dXJlcy5taW5lY3JhZnQubmV0L3RleHR1cmUvY2U4MDI4NjFjOWM2Yzg5NGQxOGExZmUyZTIzOGQ2OTA4NTQ2OGNjODc1N2UxMzU3NTY0YmJhOTdlMDY3ZmVkMCJ9fX0=",
            "Rare drop from Gold Ore.",
            "Requires Greed IV.",
            "Drop chance: 1% (guaranteed within 1,000 eligible blocks).");
    public static final Item MIDAS_PICKAXE = register("midas_pickaxe", "Midas Pickaxe", Items.GOLDEN_PICKAXE,
            "Mining Ability: Midas Touch  RIGHT CLICK", "Netherite-tier mining speed.",
            "Gold Ore drops: +2,400%",
            "Shows the nearest Gold Ore vein within 32 blocks.");
    public static final Item HUNTER_KNIFE = register("hunter_knife", "Hunter Knife", Items.IRON_SWORD,
            "A blade made for the hunt.", "Supports Auto-Smelt.");
    public static final Item RAIDER_AXE = register("raider_axe", "Raider Axe", Items.IRON_AXE,
            "A well-balanced axe favored by raiders.");
    public static final Item VENGENCE = register("vengence", "Vengence", Items.NETHERITE_AXE,
            "Damage: 50", "Strength: 25", "Crit Chance: -100%",
            "Ability: Bloodlust",
            "Gain +5% Damage and Strength per kill for 3 seconds.",
            "Kills refresh the duration. No cap.");
    public static final Item BLADE_HANDLE = register("blade_handle", "Blade Handle", Items.STICK);
    public static final Item IRON_ALLOY = registerStackableGlint("iron_alloy", "Iron Alloy", Items.IRON_BLOCK);
    public static final Item DRILL_BIT = registerStackableGlint("drill_bit", "Drill Bit", Items.PRISMARINE_SHARD);
    public static final Item RUBY_DRILL = registerMiningTool("ruby_drill", "Ruby Drill", "Ruby–Amethyst");
    public static final Item AMETHYST_DRILL = registerMiningTool("amethyst_drill", "Amethyst Drill", "Ruby–Amber");
    public static final Item AMBER_DRILL = registerMiningTool("amber_drill", "Amber Drill", "Ruby–Topaz");
    public static final Item TOPAZ_DRILL = registerMiningTool("topaz_drill", "Topaz Drill", "Ruby–Sapphire");
    public static final Item SAPPHIRE_DRILL = registerMiningTool("sapphire_drill", "Sapphire Drill", "Ruby–Jade");
    public static final Item JADE_DRILL = registerMiningTool("jade_drill", "Jade Drill", "Ruby–Opal");
    public static final Item OPAL_DRILL = registerMiningTool("opal_drill", "Opal Drill", "Ruby–Jasper");
    public static final Item JASPER_DRILL = registerMiningTool("jasper_drill", "Jasper Drill", "All Gemstones");
    public static final Item ADMIN_DRILL = register("admin_drill", "Admin Drill", Items.PRISMARINE_SHARD,
            "Admin Item", "Instantly mines blocks.", "Spread: Mines in a directional 3x3 pattern.",
                "Spread blocks do not use extra durability.", "Auto-Smelt: Smelts ores, Ancient Debris, and raw food.",
                "Greed: Grants bonus ore drops. Greed IV: +15 Ancient Debris (requires Auto-Smelt).");
    public static final Item GEMSTONE_GAUNTLET = registerMiningTool("gemstone_gauntlet", "Gemstone Gauntlet", "All Gemstones");
    public static final Item ENCHANTED_DIAMOND = registerStackableGlint("enchanted_diamond", "Enchanted Diamond", Items.DIAMOND, "Legacy item. No longer craftable.", "Use Compact Diamond instead.");
    public static final Item ENCHANTED_DIAMOND_BLOCK = registerStackableGlint("enchanted_diamond_block", "Enchanted Diamond Block", Items.DIAMOND_BLOCK, "Legacy item. No longer craftable.", "Use Compact Diamond Block instead.");
    public static final Item ZOMBIE_SWORD = register("zombie_sword", "Zombie Sword", Items.GOLDEN_SWORD,
            "Damage: 100", "Strength: 50", "Intelligence: 50",
            "Ability: Instant Healing  RIGHT CLICK", "Heals 5% of your maximum Health.",
            "Mana Cost: 50", "Cooldown: 1 second", "Supports Auto-Smelt.");
    public static final Item ORNATE_ZOMBIE_SWORD = registerHealingSword("ornate_zombie_sword", "Ornate Zombie Sword",
            "Ability: Instant Healing  RIGHT CLICK", "Heals 15% of your maximum Health.",
            "Nearby players: Heal 2% of their maximum Health.",
            "Radius: 2 blocks (+0.1 per Intelligence digit).",
            "Mana Cost: 100", "Cooldown: 20 ticks", "Supports Auto-Smelt.");
    public static final Item EMBELLISHED_ZOMBIE_SWORD = registerHealingSword("embellished_zombie_sword", "Embellished Zombie Sword",
            "Ability: Instant Healing  RIGHT CLICK", "Heals 25% of your maximum Health.",
            "Nearby players: Heal 6% of their maximum Health.",
            "Radius: 2.5 blocks (+0.2 per Intelligence digit).",
            "Mana Cost: 300", "Cooldown: 10 seconds", "Supports Auto-Smelt.");
    public static final Item ORE_TRACKER = register("ore_tracker", "Ore Tracker I", Items.COMPASS,
            "Ability: Ore Search  RIGHT CLICK",
            "Reveals the nearest Coal, Copper, and Iron veins",
            "Range: 20 blocks", "Veins are marked with colored beams.", "Can be enchanted with Tunneler.", "Mana Cost: 100", "Cooldown: 30 seconds");
    public static final Item ORE_TRACKER_2 = register("ore_tracker_2", "Ore Tracker II", Items.COMPASS,
            "Ability: Ore Search  RIGHT CLICK",
            "Reveals the nearest Coal, Copper, Iron, and Gold veins",
            "Range: 30 blocks", "Veins are marked with colored beams.", "Can be enchanted with Tunneler.", "Mana Cost: 100", "Cooldown: 30 seconds");
    public static final Item ORE_TRACKER_3 = register("ore_tracker_3", "Ore Tracker III", Items.COMPASS,
            "Ability: Ore Search  RIGHT CLICK",
            "Reveals the nearest Coal, Copper, Iron, Gold, and Diamond veins",
            "Range: 40 blocks", "Veins are marked with colored beams.", "Can be enchanted with Tunneler.", "Mana Cost: 100", "Cooldown: 30 seconds");
    public static final Item ORE_TRACKER_4 = register("ore_tracker_4", "Ore Tracker IV", Items.COMPASS,
            "Ability: Ore Search  RIGHT CLICK",
            "Reveals the nearest Coal, Copper, Iron, Gold, Diamond, and Emerald veins",
            "Range: 50 blocks", "Veins are marked with colored beams.", "Can be enchanted with Tunneler.", "Mana Cost: 100", "Cooldown: 30 seconds");
    public static final Item ORE_TRACKER_5 = register("ore_tracker_5", "Ore Tracker V", Items.COMPASS,
            "Ability: Ore Search  RIGHT CLICK",
            "Reveals the nearest Coal, Copper, Iron, Gold, Diamond, Emerald, and Netherite veins",
            "Range: 60 blocks", "Veins are marked with colored beams.", "Can be enchanted with Tunneler.", "Mana Cost: 100", "Cooldown: 30 seconds");
    public static final Item STAT_VIEWER = register("stat_viewer", "Menu", Items.NETHER_STAR, "RIGHT CLICK to open the Menu.",
            " ");
    public static final Item EXTRA_ROTTEN_FLESH = register("extra_rotten_flesh", "Extra Rotten Flesh", Items.ZOMBIE_HEAD,
            "A rare 5% drop from Zombies.", "Used to craft Zombie Slayer accessories.");
    public static final Item WEAVER_SILK = register("weaver_silk", "Weaver Silk", Items.STRING,
            "A rare 5% drop from Spiders.", "Used to craft Spider Slayer accessories.");
    public static final Item ZOMBIE_RING = registerProfileHead("zombie_ring", "Zombie Ring", null,
            "eyJ0ZXh0dXJlcyI6eyJTS0lOIjp7InVybCI6Imh0dHA6Ly90ZXh0dXJlcy5taW5lY3JhZnQubmV0L3RleHR1cmUvNTVkOTk2Y2I1YThlNWE3MWEyNzQyNzVmNDY5NDRiOTQ0ZWVlYWNkMmUxY2FkZWY5MThiMDViODc5YTAzMzM2ZiJ9fX0=",
            "Accessory", "-15% damage taken from Undead.", "Earned by killing 250 Zombies.");
    public static final Item ZOMBIE_RING_2 = registerProfileHead("zombie_ring_2", "Zombie Ring", null,
            "eyJ0ZXh0dXJlcyI6eyJTS0lOIjp7InVybCI6Imh0dHA6Ly90ZXh0dXJlcy5taW5lY3JhZnQubmV0L3RleHR1cmUvNTVkOTk2Y2I1YThlNWE3MWEyNzQyNzVmNDY5NDRiOTQ0ZWVlYWNkMmUxY2FkZWY5MThiMDViODc5YTAzMzM2ZiJ9fX0=",
            "Accessory", "-15% damage taken from Undead.", "Earned by killing 500 Zombies.");
    public static final Item DEVOUR_RING = registerProfileHead("devour_ring", "Devour Ring", null,
            "eyJ0ZXh0dXJlcyI6eyJTS0lOIjp7InVybCI6Imh0dHA6Ly90ZXh0dXJlcy5taW5lY3JhZnQubmV0L3RleHR1cmUvOGE3ZDFhNTJlOGM4ZGRhYWYwYzQyOGUxZmU0OTAxZWYzM2VmZjI1MWYyODlkZTI3MTYzOTVjYWQyMGJmMzA5YiJ9fX0=",
            "Accessory", "Heal 2% of your maximum Health on kill.", "Crafted using a Zombie Ring and Extra Rotten Flesh.");
    public static final Item ZOMBIE_ARTIFACT = registerProfileHead("zombie_artifact", "Zombie Artifact", null,
            "eyJ0ZXh0dXJlcyI6eyJTS0lOIjp7InVybCI6Imh0dHA6Ly90ZXh0dXJlcy5taW5lY3JhZnQubmV0L3RleHR1cmUvZDM3MTJkOWEzZTRiYjAyZDg0NzczZjliNWUxMDg2YjljMjg0NTQ2MTg2OGU3ZmFkYmVhYTkzNWMyZWJhNThmYiJ9fX0=",
            "Accessory", "-25% damage taken from Undead.", "Damage reduction does not affect bosses.");
    public static final Item REAPER_ORB = registerProfileHead("reaper_orb", "Reaper Orb", null,
            "eyJ0ZXh0dXJlcyI6eyJTS0lOIjp7InVybCI6Imh0dHA6Ly90ZXh0dXJlcy5taW5lY3JhZnQubmV0L3RleHR1cmUvOTRkMTlmYzM3ZjI2ZjAwZWIzNmVlNTNjYWMxYjliMDhjOTY4YjYxMWIxNGM4YWZlOGUwYzUwNmNlMzhhNmUyMyJ9fX0=",
            "Accessory", "+2 Strength per kill in the last 5 seconds.", "Earned by getting 50 consecutive kills with Vengence without letting its buffs expire.");
    public static final Item SPIDER_RING = registerProfileHead("spider_ring", "Spider Ring", null,
            "eyJ0ZXh0dXJlcyI6eyJTS0lOIjp7InVybCI6Imh0dHA6Ly90ZXh0dXJlcy5taW5lY3JhZnQubmV0L3RleHR1cmUvYjA5N2QwOGFkYThiZGU2OTIyODM0NWI2ZDEwNTY1Yzg1NGY3YWU5ZDI0NGExMjg5ZjFiZjlmMmU4NDk0NTU4MCJ9fX0=",
            "Accessory", "-15% damage taken from Arthropods.", "Earned by killing 250 Spiders.");
    public static final Item SPIDER_RING_2 = registerProfileHead("spider_ring_2", "Spider Ring", null,
            "eyJ0ZXh0dXJlcyI6eyJTS0lOIjp7InVybCI6Imh0dHA6Ly90ZXh0dXJlcy5taW5lY3JhZnQubmV0L3RleHR1cmUvYjA5N2QwOGFkYThiZGU2OTIyODM0NWI2ZDEwNTY1Yzg1NGY3YWU5ZDI0NGExMjg5ZjFiZjlmMmU4NDk0NTU4MCJ9fX0=",
            "Accessory", "-15% damage taken from Arthropods.", "Earned by killing 500 Spiders.");
    public static final Item TARANTULA_TALISMAN = registerProfileHead("tarantula_talisman", "Tarantula Talisman", null,
            "eyJ0ZXh0dXJlcyI6eyJTS0lOIjp7InVybCI6Imh0dHA6Ly90ZXh0dXJlcy5taW5lY3JhZnQubmV0L3RleHR1cmUvNGJkNjYxN2MxM2U5MDQ5OWQxYzhkMTU2NGNkYWU3YTk4NjU1OTRmMzNiZjBiYTA0Yzk0MWIyNDlhYTNmMzBkNCJ9fX0=",
            "Accessory", "Every 10th hit deals +10% damage.", "Crafted using a Spider Ring and Weaver Silk.");
    public static final Item SPIDER_ARTIFACT = registerProfileHead("spider_artifact", "Spider Artifact", null,
            "eyJ0ZXh0dXJlcyI6eyJTS0lOIjp7InVybCI6Imh0dHA6Ly90ZXh0dXJlcy5taW5lY3JhZnQubmV0L3RleHR1cmUvNDQyY2Y4Y2U0ODdiNzhmYTIwM2Q1NmNmMDE0OTE0MzRiNGMzM2U1ZDIzNjgwMmM2ZDY5MTQ2YTUxNDM1YjAzZCJ9fX0=",
            "Accessory", "-25% damage taken from Arthropods.", "Damage reduction does not affect bosses.");
    public static final Item RED_CLAW_TALISMAN = registerProfileHead("red_claw_talisman", "Red Claw", null,
            "eyJ0ZXh0dXJlcyI6eyJTS0lOIjp7InVybCI6Imh0dHA6Ly90ZXh0dXJlcy5taW5lY3JhZnQubmV0L3RleHR1cmUvNTlkOWIzMjdmZjgyZjZlMTA5Yjg3NDZjNDhiZmI3ZjY0MWUxNTUyODU1NDkzZGQ0MTE4YmUyNGQ1YjAyYmMwYSJ9fX0=",
            "Accessory", "+1% Crit Damage.");
    public static final Item RED_CLAW_RING = registerProfileHead("red_claw_ring", "Red Claw Ring", null,
            "eyJ0ZXh0dXJlcyI6eyJTS0lOIjp7InVybCI6Imh0dHA6Ly90ZXh0dXJlcy5taW5lY3JhZnQubmV0L3RleHR1cmUvMzE3YjUxZTA4NmYyMDE0NDhhNGI0NWIwYjkxZTk3ZmFmNGQxNzM5MDcxNDgwYmU2ZDVjYWIwYTA1NDUxMjE2NCJ9fX0=",
            "Accessory", "+3% Crit Damage.");
    public static final Item RED_CLAW_ARTIFACT = registerProfileHead("red_claw_artifact", "Red Claw Artifact", null,
            "eyJ0ZXh0dXJlcyI6eyJTS0lOIjp7InVybCI6Imh0dHA6Ly90ZXh0dXJlcy5taW5lY3JhZnQubmV0L3RleHR1cmUvY2FmNTliOGFhMGY4MzU0NmVmMGQxNzhjY2Y4N2U3ZWQ4OGNmNzg1OGNhYWU3OWIzNjMzY2JkNzViNjUwNTI1ZiJ9fX0=",
            "Accessory", "+5% Crit Damage.");
    public static final Item HUNTER_TALISMAN = registerProfileHead("hunter_talisman", "Hunter Talisman", null,
            "eyJ0ZXh0dXJlcyI6eyJTS0lOIjp7InVybCI6Imh0dHA6Ly90ZXh0dXJlcy5taW5lY3JhZnQubmV0L3RleHR1cmUvNWM1NzdlN2QzMWU1ZTA0YzJjZTcxZTEzZTM5NjIxOTJkODBiZDU0YjU1ZWZhYWNhYWVhMTI5NjZmZTI3YmY5In19fQ==",
            "Accessory", "+2 Combat XP per kill.", "Granted at Combat Level 10.");
    public static final Item HUNTER_RING = registerProfileHead("hunter_ring", "Hunter Ring", null,
            "eyJ0ZXh0dXJlcyI6eyJTS0lOIjp7InVybCI6Imh0dHA6Ly90ZXh0dXJlcy5taW5lY3JhZnQubmV0L3RleHR1cmUvNWM1NzdlN2QzMWU1ZTA0YzJjZTcxZTEzZTM5NjIxOTJkODBiZDU0YjU1ZWZhYWNhYWVhMTI5NjZmZTI3YmY5In19fQ==",
            "Accessory", "+5 Combat XP per kill.", "Granted at Combat Level 25.");
    public static final Item MANA_AMPLIFIER = register("mana_amplifier", "Mana Syphon", Items.BARRIER,
            "Accessory", "Maximum Mana: x7",
            "Ability Mana Cost: x8 (reduced by cost digit count for costs of 100+).");
    public static final Item SPEED_TALISMAN = register("speed_talisman", "Speed Talisman", Items.RABBIT_FOOT,
            "Accessory", "Ability: Dash  RIGHT CLICK with an empty hand",
            "Dash: 10 blocks without Dash Armor.",
            "Mana Cost: 5% of maximum Mana.",
            "With Dash Armor: +5 blocks and +4% Mana Cost.",
            "Cooldown: 0.2s");
    public static final Item ADMIN_RING = registerProfileHead("admin_ring", "Admin Ring", null,
            "eyJ0ZXh0dXJlcyI6eyJTS0lOIjp7InVybCI6Imh0dHA6Ly90ZXh0dXJlcy5taW5lY3JhZnQubmV0L3RleHR1cmUvNzQwZTdjMDE2YTgzYzdjNTgwNmI4ZWZmMGZhMTJmMjczYzAzNmExOGU1MDY2YmRlZDI4MGZhNmJlZGU3Y2M5ZCJ9fX0=", "Accessory", "+100% Damage", "All Stats: x5");

    public static final Item PET_ENDERMAN = registerProfileHead("pet_enderman", "Enderman", "MHF_Enderman", null,
            "Ability: Summon Pet", "Max Mana: 1000", "Mana Regeneration: 50/sec", "Damage: -20%");
    public static final Item PET_ENDER_DRAGON = registerProfileHead("pet_ender_dragon", "Ender Dragon", null,
            "eyJ0ZXh0dXJlcyI6eyJTS0lOIjp7InVybCI6Imh0dHA6Ly90ZXh0dXJlcy5taW5lY3JhZnQubmV0L3RleHR1cmUvYWVjM2ZmNTYzMjkwYjEzZmYzYmNjMzY4OThhZjdlYWE5ODhiNmNjMThkYzI1NDE0N2Y1ODM3NGFmZTliMjFiOSJ9fX0=",
            "Ability: Summon Pet", "Max Mana: 300", "Mana Regeneration: 20/sec", "Damage: +15%");
    public static final Item PET_GOLDEN_DRAGON = registerProfileHead("pet_golden_dragon", "Golden Dragon", null,
            "eyJ0ZXh0dXJlcyI6eyJTS0lOIjp7InVybCI6Imh0dHA6Ly90ZXh0dXJlcy5taW5lY3JhZnQubmV0L3RleHR1cmUvMmU5ZjliMWZjMDE0MTY2Y2I0NmEwOTNlNTM0OWIyYmY2ZWRkMjAxYjY4MGQ2MmU0OGRiZjNhZjliMDQ1OTExNiJ9fX0=",
            "Ability: Summon Pet", "Damage: +40%", "Max Mana: 750", "Mana Regeneration: 10/sec");
    public static final Item PET_IRON_GOLEM = registerProfileHead("pet_iron_golem", "Iron Golem", "MHF_Golem", null,
            "Ability: Summon Pet", "Damage: +5%", "Max Mana: 600", "Mana Regeneration: 30/sec", "Permanent Resistance I");
    public static final Item MAXOR_PET = registerProfileHead("maxor_pet", "Maxor Pet", null,
            "eyJ0ZXh0dXJlcyI6eyJTS0lOIjp7InVybCI6Imh0dHA6Ly90ZXh0dXJlcy5taW5lY3JhZnQubmV0L3RleHR1cmUvNzhjZDNlMTBiM2E0M2MwNTY0MTI3OWU5YjhlZWFmZWI3OWFiODY1ZWM0MTRjNjJhODJiN2M3MTkzZDE2OWUyIn19fQ==",
            "Pet Ability: Hardened Presence",
            "+100% Defense",
            "+10 True Defense",
            "Necron's Guard summons 20 guards instead of 2 when ready.");
    public static final Item STORM_PET = registerProfileHead("storm_pet", "Storm Pet", null,
            "eyJ0ZXh0dXJlcyI6eyJTS0lOIjp7InVybCI6Imh0dHA6Ly90ZXh0dXJlcy5taW5lY3JhZnQubmV0L3RleHR1cmUvOTliYWVjNWZiNGNkOWRjNTk2ZDYxMGI2YzZiZDM4YWI5OTAxYjY4Yzk1OTQ5ZTJkNzFiOTI1MzE3MjcwZDAxMSJ9fX0=",
            "Pet Ability: Soul Surge",
            "+5 True Defense",
            "Soul Blade: +0.5% damage vs. Wither Trial bosses",
            "Soul Blade: +6.5% damage vs. other enemies",
            "Soul Blade is returned on death.");
    public static final Item GOLDOR_PET = registerProfileHead("goldor_pet", "Goldor Pet", null,
            "eyJ0ZXh0dXJlcyI6eyJTS0lOIjp7InVybCI6Imh0dHA6Ly90ZXh0dXJlcy5taW5lY3JhZnQubmV0L3RleHR1cmUvOTZlZDM3YTI5ZDRjNTI5ODA5MmY1OGEzMDMyYmFhODQ4Mjk2ZThhZDYxOWNlYzVhM2FmODQ3ZDIzMDllNzAxNCJ9fX0=",
            "Pet Ability: Swordfall",
            "+100% Strength",
            "-10% Intelligence",
            "+5 True Defense",
            "Every 3rd Dark Claymore hit summons a sword",
            "dealing 15% of the target's maximum Health.");
    public static final Item NECRON_PET = registerProfileHead("necron_pet", "Necron Pet", null,
            "eyJ0ZXh0dXJlcyI6eyJTS0lOIjp7InVybCI6Imh0dHA6Ly90ZXh0dXJlcy5taW5lY3JhZnQubmV0L3RleHR1cmUvNDA4MmQ1MTg4OTEyZWE2MjNjZDkyMzAyZDQ4OTYwMWY2MmJmMzg1MjEyN2QxOGRlZjg4YzRjODE0MWUxMjczYyJ9fX0=",
            "Pet Ability: Withering Aura",
            "+25 True Defense",
            "+50% Damage",
            "+100% to every stat",
            "Soul Blade: +6.5 percentage points against Wither Trial targets",
            "Soul Blade: +21.5 percentage points against other targets",
            "Drains 1% of nearby enemies' maximum Health per second (2 block radius)",
            "Necron's Scythe: No Mana Cost or Cooldown.");
    public static final Item PET_REMOVER = registerProfileHead("pet_remover", "Pet Remover", "MHF_TNT2", null,
            "Ability: Dismiss Pet", "Dismisses your active pet.");

    public static final Item FARMING_ESSENCE = registerStackableGlint("farming_essence", "Farming Essence", Items.WHEAT, "Rare drop from Farming.");
    public static final Item MINING_ESSENCE = registerStackableGlint("mining_essence", "Mining Essence", Items.STONE, "Rare drop from Mining.");
    public static final Item COMBAT_ESSENCE = registerStackableGlint("combat_essence", "Combat Essence", Items.ROTTEN_FLESH, "Rare drop from Combat.");
    public static final Item PERSONAL_DELETOR_1 = registerStackableGlint("personal_deletor_1", "Personal Deletor I", Items.DROPPER, "RIGHT CLICK to configure 4 item types.", "Automatically deletes selected items from your inventory.");
    public static final Item PERSONAL_DELETOR_2 = registerStackableGlint("personal_deletor_2", "Personal Deletor II", Items.DROPPER, "RIGHT CLICK to configure 6 item types.", "Automatically deletes selected items from your inventory.");
    public static final Item PERSONAL_DELETOR_3 = registerStackableGlint("personal_deletor_3", "Personal Deletor III", Items.DROPPER, "RIGHT CLICK to configure 8 item types.", "Automatically deletes selected items from your inventory.");
    public static final Item PERSONAL_DELETOR_4 = registerStackableGlint("personal_deletor_4", "Personal Deletor IV", Items.DROPPER, "RIGHT CLICK to configure 10 item types.", "Automatically deletes selected items from your inventory.");
    public static final Item PERSONAL_DELETOR_5 = registerStackableGlint("personal_deletor_5", "Personal Deletor V", Items.DROPPER, "RIGHT CLICK to configure 12 item types.", "Automatically deletes selected items from your inventory.");
    public static final Item MATHEMATICAL_HOE_BLUEPRINT = registerStackableGlint("mathematical_hoe_blueprint", "Mathematical Hoe Blueprint", Items.PAPER, "Used to craft the Gardener's Hoe.");
    public static final Item GARDENERS_HOE = register("gardeners_hoe", "Gardener's Hoe", Items.DIAMOND_HOE, "Farming Fortune: +50", "Harvests 2 nearby crops.", "Delicate and Auto-Plant compatible.", "Cultivation: +20 Farming Fortune per level.");
    public static final Item FARMERS_HOE = register("farmers_hoe", "Farmer's Hoe", Items.DIAMOND_HOE, "Farming Fortune: +100", "Harvests fully grown crops only.", "Harvests 5 nearby crops.", "Tills a 2x2 area.", "Delicate and Auto-Plant compatible.");
    public static final Item RANCHERS_HOE = register("ranchers_hoe", "Rancher's Hoe", Items.DIAMOND_HOE, "Farming Fortune: +200", "Harvests fully grown crops only.", "Harvests 9 nearby crops.", "Tills a 5x5 area (water in the center).", "Delicate and Auto-Plant compatible.");
    public static final Item TREECAPITATOR = register("treecapitator", "Treecapitator", Items.DIAMOND_AXE, "Chops connected tree logs with one swing.");

    private DatapackItems() {}

    private static Item registerHealingSword(String path, String name, String... loreLines) {
        ResourceKey<Item> key = ResourceKey.create(Registries.ITEM,
                Identifier.fromNamespaceAndPath(NAMESPACE, path));
        Identifier modelId = Identifier.fromNamespaceAndPath(NAMESPACE, path);
        Item.Properties properties = new Item.Properties()
                .setId(key)
                .stacksTo(1)
                .enchantable(15)
                .component(DataComponents.CUSTOM_NAME, ItemFormatting.name(name, ItemFormatting.rarityColor(path)))
                .component(DataComponents.ENCHANTMENT_GLINT_OVERRIDE, true)
                .component(DataComponents.ATTRIBUTE_MODIFIERS, ItemAttributeModifiers.EMPTY)
                .component(DataComponents.ITEM_MODEL, modelId);
        if (loreLines.length > 0) {
            properties.component(DataComponents.LORE, new ItemLore(Arrays.stream(loreLines)
                    .<Component>map(ItemFormatting::lore).toList()));
        }
        return Registry.register(BuiltInRegistries.ITEM, key,
                new TexturedPolymerItem(properties, Items.GOLDEN_SWORD, modelId));
    }

    private static Item registerStackableGlint(String path, String name, Item fallback, String... loreLines) {
        ResourceKey<Item> key = ResourceKey.create(Registries.ITEM,
                Identifier.fromNamespaceAndPath(NAMESPACE, path));
        Item.Properties properties = new Item.Properties()
                .setId(key)
                .stacksTo(64)
                .component(DataComponents.CUSTOM_NAME, ItemFormatting.name(name, ItemFormatting.rarityColor(path)))
                .component(DataComponents.ENCHANTMENT_GLINT_OVERRIDE, !isMiningTool(path))
                .component(DataComponents.ATTRIBUTE_MODIFIERS, ItemAttributeModifiers.EMPTY);
        if (loreLines.length > 0) {
            List<Component> lore = Arrays.stream(loreLines)
                    .<Component>map(ItemFormatting::lore)
                    .toList();
            properties.component(DataComponents.LORE, new ItemLore(lore));
        }
        Item item = isTexturedWeapon(path)
                ? new TexturedPolymerItem(properties, fallback,
                        Identifier.fromNamespaceAndPath(NAMESPACE, path))
                : new eu.pb4.polymer.core.api.item.SimplePolymerItem(properties, fallback);
        return Registry.register(BuiltInRegistries.ITEM, key, item);
    }

    private static Item registerMiningTool(String path, String name, String gemstoneRange) {
        // Use a netherite pickaxe as the vanilla mining fallback so drills can
        // also mine ordinary blocks; gemstone tier restrictions are enforced separately.
        return register(path, name, Items.NETHERITE_PICKAXE,
                "Mining Tool",
                "",
                "Gemstone Mining",
                "Can mine: " + gemstoneRange,
                "",
                "A specialized tool forged for gemstone mining.",
                "Can mine ordinary blocks as well as gemstones.",
                "Spread mines in a directional plus pattern.",
                "Auto-Smelt smelts raw ores before sack storage.",
                "Greed: Grants bonus ore drops. Greed IV: +15 Ancient Debris (requires Auto-Smelt).");
    }

    private static Item register(String path, String name, Item fallback, String... loreLines) {
        return register(path, name, fallback, null, loreLines);
    }

    private static Item registerColored(String path, String name, Item fallback,
                                        Integer color, String... loreLines) {
        return register(path, name, fallback, color, loreLines);
    }

    private static Item register(String path, String name, Item fallback,
                                 Integer color, String... loreLines) {
        ResourceKey<Item> key = ResourceKey.create(Registries.ITEM,
                Identifier.fromNamespaceAndPath(NAMESPACE, path));
        Component displayName = color != null
                ? ItemFormatting.name(name, color)
                : path.equals("golden_gem")
                    ? Component.literal(name).withStyle(style -> style.withColor(net.minecraft.ChatFormatting.GOLD)
                            .withUnderlined(true).withBold(true).withItalic(false))
                    : ItemFormatting.name(name, ItemFormatting.rarityColor(path));
        Item.Properties properties = new Item.Properties()
                .setId(key)
                .stacksTo(1)
                .component(DataComponents.CUSTOM_NAME, displayName)
                .component(DataComponents.ATTRIBUTE_MODIFIERS, fallbackAttributeModifiers(fallback));
        // Mining tools normally suppress vanilla glint; Midas is enchantable, so
        // leave its glint override unset and let applied enchantments render normally.
        if (!isMiningTool(path) || !path.equals("midas_pickaxe")) {
            properties.component(DataComponents.ENCHANTMENT_GLINT_OVERRIDE, !isMiningTool(path));
        }
        if (isEnchantableGear(path)) {
            properties.enchantable(15);
        }
        // Mining components are copied onto the held Midas stack at runtime.
        // Reading vanilla item components here is unsafe during static registry initialization.
        // Explicitly point the client at this mod's item definition so Polymer
        // sends the custom weapon model instead of only the vanilla fallback.
        if (isTexturedWeapon(path)) {
            properties.component(DataComponents.ITEM_MODEL,
                    Identifier.fromNamespaceAndPath(NAMESPACE, path));
        }
        if (loreLines.length > 0) {
            List<Component> lore = Arrays.stream(loreLines)
                    .<Component>map(ItemFormatting::lore)
                    .toList();
            properties.component(DataComponents.LORE, new ItemLore(lore));
        }
        Item item = isTexturedWeapon(path)
                ? new TexturedPolymerItem(properties, fallback,
                        Identifier.fromNamespaceAndPath(NAMESPACE, path))
                : new eu.pb4.polymer.core.api.item.SimplePolymerItem(properties, fallback);
        return Registry.register(BuiltInRegistries.ITEM, key, item);
    }


    private static boolean isMiningTool(String path) {
        return switch (path) {
            case "drill_bit", "midas_pickaxe", "ruby_drill", "amethyst_drill", "amber_drill", "topaz_drill",
                    "sapphire_drill", "jade_drill", "opal_drill", "jasper_drill", "gemstone_gauntlet" -> true;
            default -> false;
        };
    }

    private static boolean isGemstoneDrill(String path) {
        return switch (path) {
            case "ruby_drill", "amethyst_drill", "amber_drill", "topaz_drill",
                    "sapphire_drill", "jade_drill", "opal_drill", "jasper_drill" -> true;
            default -> false;
        };
    }

    private static boolean isEnchantableGear(String path) {
        return isGemstoneDrill(path) || switch (path) {
            case "gemstone_gauntlet", "admin_drill", "midas_pickaxe",
                    "gardeners_hoe", "farmers_hoe", "ranchers_hoe",
                    "aotv", "aotd", "astraea", "hyperion", "voidsplit_katana",
                    "atomsplit_katana", "livid_dagger", "dark_claymore", "hunter_knife",
                    "zombie_sword", "ornate_zombie_sword", "embellished_zombie_sword",
                    "soul_blade", "necrons_scythe" -> true;
            default -> false;
        };
    }

    private static boolean isTexturedWeapon(String path) {
        return switch (path) {
            case "drill_bit", "ruby_drill", "amethyst_drill", "amber_drill", "topaz_drill",
                    "sapphire_drill", "jade_drill", "opal_drill", "jasper_drill", "gemstone_gauntlet",
                    "aotv", "aotd", "astraea", "hyperion", "voidsplit_katana",
                    "livid_dagger", "dark_claymore", "halberd_of_the_shredded",
                    "zombie_sword", "ornate_zombie_sword", "embellished_zombie_sword", "gardeners_hoe", "farmers_hoe", "ranchers_hoe", "treecapitator" -> true;
            default -> false;
        };
    }

    private static ItemAttributeModifiers fallbackAttributeModifiers(Item fallback) {
        // Never inspect fallback.components() during item registration: the component
        // registry is not bound yet at this point in startup.
        if (fallback == Items.DIAMOND_SWORD) return swordAttributes(6.0, -2.4);
        if (fallback == Items.NETHERITE_SWORD) return swordAttributes(7.0, -2.4);
        if (fallback == Items.GOLDEN_SWORD) return swordAttributes(4.0, -2.4);
        if (fallback == Items.NETHERITE_AXE) return swordAttributes(10.0, -3.1);
        if (fallback == Items.DIAMOND_HOE) return swordAttributes(1.0, -3.0);
        return ItemAttributeModifiers.EMPTY;
    }

    private static ItemAttributeModifiers swordAttributes(double attackDamage, double attackSpeed) {
        return ItemAttributeModifiers.EMPTY
                .withModifierAdded(
                        Attributes.ATTACK_DAMAGE,
                        new AttributeModifier(
                                Identifier.fromNamespaceAndPath("minecraft", "base_attack_damage"),
                                attackDamage,
                                AttributeModifier.Operation.ADD_VALUE
                        ),
                        EquipmentSlotGroup.MAINHAND
                )
                .withModifierAdded(
                        Attributes.ATTACK_SPEED,
                        new AttributeModifier(
                                Identifier.fromNamespaceAndPath("minecraft", "base_attack_speed"),
                                attackSpeed,
                                AttributeModifier.Operation.ADD_VALUE
                        ),
                        EquipmentSlotGroup.MAINHAND
                )
                .withModifierAdded(
                        Attributes.ATTACK_DAMAGE,
                        new AttributeModifier(
                                Identifier.fromNamespaceAndPath("hypixelcustomrecipe", "melee_hit_placeholder"),
                                0.01,
                                AttributeModifier.Operation.ADD_VALUE
                        ),
                        EquipmentSlotGroup.MAINHAND
                );
    }

    private static Item registerProfileHead(String path, String name, String profileName,
                                             String textureValue, String... loreLines) {
        ResourceKey<Item> key = ResourceKey.create(Registries.ITEM,
                Identifier.fromNamespaceAndPath(NAMESPACE, path));
        ResolvableProfile profile;
        if (textureValue != null) {
            Property texture = new Property("textures", textureValue);
            PropertyMap properties = new PropertyMap(ImmutableMultimap.of("textures", texture));
            GameProfile gameProfile = new GameProfile(
                    UUID.nameUUIDFromBytes(("hypixel:" + path).getBytes(StandardCharsets.UTF_8)),
                    "HypixelPet", properties);
            profile = ResolvableProfile.createResolved(gameProfile);
        } else {
            profile = ResolvableProfile.createUnresolved(profileName);
        }

        Item.Properties properties = new Item.Properties()
                .setId(key)
                .stacksTo(1)
                .component(DataComponents.CUSTOM_NAME, ItemFormatting.name(name, ItemFormatting.rarityColor(path)))
                .component(DataComponents.ENCHANTMENT_GLINT_OVERRIDE, true)
                .component(DataComponents.ATTRIBUTE_MODIFIERS, ItemAttributeModifiers.EMPTY)
                .component(DataComponents.PROFILE, profile);
        if (loreLines.length > 0) {
            List<Component> lore = Arrays.stream(loreLines).<Component>map(ItemFormatting::lore).toList();
            properties.component(DataComponents.LORE, new ItemLore(lore));
        }
        Item item = new SimplePolymerItem(properties, Items.PLAYER_HEAD) {
            @Override
            public void modifyBasePolymerItemStack(ItemStack out, ItemStack stack,
                                                   PacketContext context, HolderLookup.Provider lookup) {
                ResolvableProfile itemProfile = stack.get(DataComponents.PROFILE);
                if (itemProfile != null) out.set(DataComponents.PROFILE, itemProfile);
            }
        };
        return Registry.register(BuiltInRegistries.ITEM, key, item);
    }

    public static void initialize() {
        // Referencing this class initializes and registers every field above.
    }
}
