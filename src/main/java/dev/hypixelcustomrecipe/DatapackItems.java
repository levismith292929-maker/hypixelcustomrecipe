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
            "Hold it in your main hand to see where you are aiming.",
            "Right-click to teleport onto that block (up to 64 blocks away).",
            "Mana Cost: 50",
            "Cooldown: 3 ticks", "Auto-Smelt cooks raw food drops before sack storage.");
    public static final Item AOTD = register("aotd", "Aspect of the Dragon", Items.NETHERITE_SWORD,
            "Damage: 225", "Strength: 100",
            "Ability: Dragon Rage  RIGHT CLICK",
            "Breathe fire up to 15 blocks in a wide cone in the direction you look.",
            "Each target is hit once for 100 base ability damage, increased by Strength and Intelligence.",
            "Mana Cost: 80",
            "Cooldown: 12 ticks", "Supports Auto-Smelt.");
    public static final Item ASTRAEA = registerColored("astraea", "Astraea", Items.NETHERITE_SWORD, 0xFF55FF,
            "Damage: 270", "Strength: 150", "Defense: 250", "Intelligence: 50",
            "Ability: Wither Shield  RIGHT CLICK",
            "Gain Resistance II and Absorption IV for 10 seconds,",
            "with wither orbs spinning around you.",
            "Mana Cost: 40",
            "Cooldown: 10 seconds", "Supports Auto-Smelt.");
    public static final Item HYPERION = registerColored("hyperion", "Hyperion", Items.NETHERITE_SWORD, 0xFFAA00,
            "Damage: 260", "Strength: 150", "Intelligence: 350",
            "Ability: Implosion  RIGHT CLICK",
            "Deal 200 base ability damage to every target within 5 blocks.",
            "Damage scales with Strength and Intelligence.",
            "Mana Cost: 150",
            "Cooldown: 5 seconds", "Supports Auto-Smelt.");
    public static final Item VOIDSPLIT_KATANA = register("voidsplit_katana", "Voidsplit Katana", Items.NETHERITE_SWORD,
            "A blade forged using the power of the Void.",
            "Crafted with 8 Void Fragments and an Aspect of the Void.", "Supports Auto-Smelt.");
    public static final Item SOUL_BLADE = register("soul_blade", "Soul Blade", Items.NETHERITE_HOE,
            "Ability: Soul Slash  RIGHT CLICK",
            "Slash forward, dealing true damage based on each target's Max Health and digit count.",
            "Wither Trial bosses: maximum 1% of their Max Health per hit.",
            "Can critically hit non-Trial enemies; Trial boss damage cannot crit.",
            "The only weapon that can damage Maxor and the Easy Boss.",
            "Can damage Goldor's four shield crystals; each hit deals up to 50,000 crystal damage.",
            "Mana Cost: exactly 100 (never scales with your maximum Mana or stats)",
            "Cooldown: 1 tick", "Supports Auto-Smelt.");
    public static final Item NECRONS_SCYTHE = register("necrons_scythe", "Necron's Scythe", Items.DIAMOND_HOE,
            "Ability: Rainbow Requiem  RIGHT CLICK",
            "Each activation strikes every tick for 10 ticks.",
            "Hold right-click to repeat 10-tick sweeping attacks.",
            "Hits targets up to 3 blocks ahead.",
            "Removes (9 - max Health digit count)% of current Health per tick.",
            "Minimum damage: 0.5% of current Health (at least 1 HP) per tick.",
            "Passive: Every 50 successful hits on the same target triggers a rainbow slash.",
            "The rainbow slash deals 50% of the target's scaled maximum Health as true damage.",
            "Damage scales with the target's maximum Health.",
            "Mana Cost: 1 per attack (not charged again while refreshing the active sweep)",
            "No cooldown", "Supports Auto-Smelt.");
    public static final Item ATOMSPLIT_KATANA = register("atomsplit_katana", "Atomsplit Katana", Items.NETHERITE_SWORD,
            "Damage: 305", "Strength: 100", "Crit Damage: 50%", "Intelligence: 300", "Supports Auto-Smelt.");
    public static final Item LIVID_DAGGER = register("livid_dagger", "Livid Dagger", Items.DIAMOND_SWORD,
            "Damage: 210", "Strength: 60", "Crit Chance: 100%", "Crit Damage: 50%", "Supports Auto-Smelt.");
    public static final Item DARK_CLAYMORE = register("dark_claymore", "Dark Claymore", Items.NETHERITE_SWORD,
            "Damage: 500", "Strength: 100", "Crit Damage: 100%", "Supports Auto-Smelt.");
    public static final Item HALBERD_OF_THE_SHREDDED = register("halberd_of_the_shredded", "Halberd of the Shredded", Items.NETHERITE_AXE,
            "Damage: 140", "Strength: 115");
    public static final Item COMPACT_IRON_INGOT = registerStackableGlint("compact_iron_ingot", "Compact Iron Ingot", Items.IRON_INGOT);
    public static final Item COMPACT_IRON_BLOCK = registerStackableGlint("compact_iron_block", "Compact Iron Block", Items.IRON_BLOCK);
    public static final Item COMPACT_GOLD_INGOT = registerStackableGlint("compact_gold_ingot", "Compact Gold Ingot", Items.GOLD_INGOT);
    public static final Item COMPACT_GOLD_BLOCK = registerStackableGlint("compact_gold_block", "Compact Gold Block", Items.GOLD_BLOCK);
    public static final Item GOLDEN_GEM = registerProfileHead("golden_gem", "Golden Gem", null,
            "eyJ0ZXh0dXJlcyI6eyJTS0lOIjp7InVybCI6Imh0dHA6Ly90ZXh0dXJlcy5taW5lY3JhZnQubmV0L3RleHR1cmUvY2U4MDI4NjFjOWM2Yzg5NGQxOGExZmUyZTIzOGQ2OTA4NTQ2OGNjODc1N2UxMzU3NTY0YmJhOTdlMDY3ZmVkMCJ9fX0=",
            "A rare drop from Gold Ore, Deepslate Gold Ore, and Nether Gold Ore.",
            "Requires Greed IV or higher.",
            "1% drop chance; guaranteed within 1,000 eligible gold ore blocks.");
    public static final Item MIDAS_PICKAXE = register("midas_pickaxe", "Midas Pickaxe", Items.GOLDEN_PICKAXE,
            "Mining Ability: Midas Touch", "Mines blocks with Netherite-tier pickaxe effectiveness.",
            "Multiplies all drops from Gold Ore, Deepslate Gold Ore, and Nether Gold Ore by 25.",
            "Crafted with 4 Golden Gems in the corners and 4 Compact Gold Ingots on the edges.",
            "While held, outlines every block in the nearest gold ore vein within 32 blocks.",
            "Uses invisible, block-sized glowing Sulfur Cubes to mark the vein.",
            "Supports Efficiency, Fortune, Silk Touch, Unbreaking, Mending, Greed, Spread, and Auto-Smelt.");
    public static final Item HUNTER_KNIFE = register("hunter_knife", "Hunter Knife", Items.IRON_SWORD,
            "A compact, deadly hunting blade.", "Supports Auto-Smelt.");
    public static final Item RAIDER_AXE = register("raider_axe", "Raider Axe", Items.IRON_AXE,
            "A sturdy axe favored by raiders.");
    public static final Item VENGENCE = register("vengence", "Vengence", Items.NETHERITE_AXE,
            "Damage: 50", "Strength: 25", "Crit Chance: -100%",
            "Ability: Bloodlust",
            "Each kill multiplies Damage and Strength by 1.05x for 3 seconds.",
            "Kills refresh the duration. No stack limit.");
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
            "Admin Item", "Instantly mines any block.", "Spread mines layered 3x3 patterns in the direction you look (up to Spread XV).",
                "Extra Spread blocks do not consume extra tool durability.", "Auto-Smelt smelts raw ores, Ancient Debris, and raw food drops before sack storage.",
                "Greed replaces Fortune with guaranteed extra ore drops; Greed IV gives +15 Ancient Debris, smelted into Netherite Scrap with Auto-Smelt.");
    public static final Item GEMSTONE_GAUNTLET = registerMiningTool("gemstone_gauntlet", "Gemstone Gauntlet", "All Gemstones");
    public static final Item ENCHANTED_DIAMOND = registerStackableGlint("enchanted_diamond", "Enchanted Diamond", Items.DIAMOND, "Needs 160 diamonds to craft");
    public static final Item ENCHANTED_DIAMOND_BLOCK = registerStackableGlint("enchanted_diamond_block", "Enchanted Diamond Block", Items.DIAMOND_BLOCK, "Needs 80 enchanted diamonds to craft");
    public static final Item ZOMBIE_SWORD = register("zombie_sword", "Zombie Sword", Items.GOLDEN_SWORD,
            "Damage: 100", "Strength: 50", "Intelligence: 50",
            "Ability: Instant Healing  RIGHT CLICK", "Heals 5% of your maximum Health.",
            "Mana Cost: 50", "Cooldown: 1 second", "Supports Auto-Smelt.");
    public static final Item ORNATE_ZOMBIE_SWORD = registerHealingSword("ornate_zombie_sword", "Ornate Zombie Sword",
            "Ability: Instant Healing  RIGHT CLICK", "Heals 15% of your maximum Health.",
            "Heals other players for 2% of their maximum Health.",
            "Base healing radius: 2 blocks (+0.1 blocks per Intelligence digit).",
            "Mana Cost: 100", "Cooldown: 20 ticks", "Supports Auto-Smelt.");
    public static final Item EMBELLISHED_ZOMBIE_SWORD = registerHealingSword("embellished_zombie_sword", "Embellished Zombie Sword",
            "Ability: Instant Healing  RIGHT CLICK", "Heals 25% of your maximum Health.",
            "Heals other players for 6% of their maximum Health.",
            "Base healing radius: 2.5 blocks (+0.2 blocks per Intelligence digit).",
            "Mana Cost: 300", "Cooldown: 10 seconds", "Supports Auto-Smelt.");
    public static final Item ORE_TRACKER = register("ore_tracker", "Ore Tracker I", Items.COMPASS,
            "Ability: Ore Search  RIGHT CLICK",
            "Finds the nearest coal, copper, or iron ore vein",
            "within 20 blocks in your current dimension.", "Keeps colored particle beams pointing toward each nearest vein until right-clicked again.", "Mana Cost: 100", "Cooldown: 30 seconds");
    public static final Item ORE_TRACKER_2 = register("ore_tracker_2", "Ore Tracker II", Items.COMPASS,
            "Ability: Ore Search  RIGHT CLICK",
            "Finds the nearest coal, copper, iron, or gold ore vein",
            "within 30 blocks in your current dimension.", "Keeps colored particle beams pointing toward each nearest vein until right-clicked again.", "Mana Cost: 100", "Cooldown: 30 seconds");
    public static final Item ORE_TRACKER_3 = register("ore_tracker_3", "Ore Tracker III", Items.COMPASS,
            "Ability: Ore Search  RIGHT CLICK",
            "Finds the nearest coal, copper, iron, gold, or diamond ore vein",
            "within 40 blocks in your current dimension.", "Keeps colored particle beams pointing toward each nearest vein until right-clicked again.", "Mana Cost: 100", "Cooldown: 30 seconds");
    public static final Item ORE_TRACKER_4 = register("ore_tracker_4", "Ore Tracker IV", Items.COMPASS,
            "Ability: Ore Search  RIGHT CLICK",
            "Finds the nearest coal, copper, iron, gold, diamond, or emerald ore vein",
            "within 50 blocks in your current dimension.", "Keeps colored particle beams pointing toward each nearest vein until right-clicked again.", "Mana Cost: 100", "Cooldown: 30 seconds");
    public static final Item ORE_TRACKER_5 = register("ore_tracker_5", "Ore Tracker V", Items.COMPASS,
            "Ability: Ore Search  RIGHT CLICK",
            "Finds the nearest coal, copper, iron, gold, diamond, emerald, or netherite vein",
            "within 60 blocks in your current dimension.", "Keeps colored particle beams pointing toward each nearest vein until right-clicked again.", "Mana Cost: 100", "Cooldown: 30 seconds");
    public static final Item STAT_VIEWER = register("stat_viewer", "Menu", Items.NETHER_STAR, "Right-click to open the Menu.",
            "View Stats, Accessory Bag, and Levels.",
            "Toggle Level Up Messages, Keep Inventory, and Auto Pickup.",
            "Keep Inventory applies a 5% stat penalty while enabled.");
    public static final Item ZOMBIE_RING = register("zombie_ring", "Zombie Ring", Items.ROTTEN_FLESH,
            "Accessory", "Take 10% less damage from Undead creatures.");
    public static final Item DEVOUR_RING = register("devour_ring", "Devour Ring", Items.GOLDEN_APPLE,
            "Accessory", "Heal 5 Health when you defeat a creature.");
    public static final Item ZOMBIE_ARTIFACT = register("zombie_artifact", "Zombie Artifact", Items.ZOMBIE_HEAD,
            "Accessory", "Take 15% less damage from Undead creatures.");
    public static final Item REAPER_ORB = register("reaper_orb", "Reaper Orb", Items.WITHER_SKELETON_SKULL,
            "Accessory", "Gain +2 Strength for each creature defeated in the last 5 seconds.");
    public static final Item SPIDER_RING = register("spider_ring", "Spider Ring", Items.SPIDER_EYE,
            "Accessory", "Take 10% less damage from Arthropods.");
    public static final Item TARANTULA_TALISMAN = register("tarantula_talisman", "Tarantula Talisman", Items.FERMENTED_SPIDER_EYE,
            "Accessory", "Every 10th melee hit against the same target deals 10% extra damage.");
    public static final Item SPIDER_ARTIFACT = register("spider_artifact", "Spider Artifact", Items.COBWEB,
            "Accessory", "Take 15% less damage from Arthropods.");
    public static final Item RED_CLAW_TALISMAN = register("red_claw_talisman", "Red Claw Talisman", Items.REDSTONE,
            "Accessory", "+1% Crit Damage.");
    public static final Item RED_CLAW_RING = register("red_claw_ring", "Red Claw Ring", Items.REDSTONE,
            "Accessory", "+3% Crit Damage.");
    public static final Item RED_CLAW_ARTIFACT = register("red_claw_artifact", "Red Claw Artifact", Items.REDSTONE_BLOCK,
            "Accessory", "+5% Crit Damage.");
    public static final Item HUNTER_TALISMAN = register("hunter_talisman", "Hunter Talisman", Items.BONE,
            "Accessory", "+2 Combat XP when defeating a creature.");
    public static final Item HUNTER_RING = register("hunter_ring", "Hunter Ring", Items.BONE_BLOCK,
            "Accessory", "+5 Combat XP when defeating a creature.");
    public static final Item MANA_AMPLIFIER = register("mana_amplifier", "Mana Syphon", Items.BARRIER,
            "Accessory", "Maximum Mana: x7",
            "Ability Mana Costs: x8, divided by the original cost digit count for costs of 100 or more. Soul Blade always costs 100 Mana.");
    public static final Item SPEED_TALISMAN = register("speed_talisman", "Speed Talisman", Items.RABBIT_FOOT,
            "Accessory", "Ability: Dash  RIGHT CLICK with an empty hand",
            "Without Dash Armor: Dash 10 blocks in the direction you are looking.",
            "Mana Cost without Dash Armor: 5% of your maximum Mana.",
            "With Dash Armor: Adds 5 blocks to the armor dash and 4 percentage points to its Mana cost.",
            "Cooldown: 4 ticks (0.2 seconds)");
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
            "Soul Blade: +0.5 percentage points against Wither Trial targets",
            "Soul Blade: +6.5 percentage points against other targets",
            "Soul Blade is returned to you when you die.");
    public static final Item GOLDOR_PET = registerProfileHead("goldor_pet", "Goldor Pet", null,
            "eyJ0ZXh0dXJlcyI6eyJTS0lOIjp7InVybCI6Imh0dHA6Ly90ZXh0dXJlcy5taW5lY3JhZnQubmV0L3RleHR1cmUvOTZlZDM3YTI5ZDRjNTI5ODA5MmY1OGEzMDMyYmFhODQ4Mjk2ZThhZDYxOWNlYzVhM2FmODQ3ZDIzMDllNzAxNCJ9fX0=",
            "Pet Ability: Swordfall",
            "+100% Strength",
            "-10% Intelligence",
            "+5 True Defense",
            "Every 3rd Dark Claymore hit summons a sword above the target",
            "that deals 15% of the target's maximum Health.");
    public static final Item NECRON_PET = registerProfileHead("necron_pet", "Necron Pet", null,
            "eyJ0ZXh0dXJlcyI6eyJTS0lOIjp7InVybCI6Imh0dHA6Ly90ZXh0dXJlcy5taW5lY3JhZnQubmV0L3RleHR1cmUvNDA4MmQ1MTg4OTEyZWE2MjNjZDkyMzAyZDQ4OTYwMWY2MmJmMzg1MjEyN2QxOGRlZjg4YzRjODE0MWUxMjczYyJ9fX0=",
            "Pet Ability: Withering Aura",
            "+25 True Defense",
            "+50% Damage",
            "+100% to every stat",
            "Soul Blade: +6.5 percentage points against Wither Trial targets",
            "Soul Blade: +21.5 percentage points against other targets",
            "Drains 1% of nearby targets' maximum Health per second within 2 blocks",
            "Necron's Scythe has no mana cost or cooldown.");
    public static final Item PET_REMOVER = registerProfileHead("pet_remover", "Pet Remover", "MHF_TNT2", null,
            "Ability: Dismiss Pet", "Removes your active pet and restores your normal mana stats.");

    public static final Item FARMING_ESSENCE = registerStackableGlint("farming_essence", "Farming Essence", Items.WHEAT, "A rare drop from actions that grant Farming XP.");
    public static final Item MINING_ESSENCE = registerStackableGlint("mining_essence", "Mining Essence", Items.STONE, "A rare drop from actions that grant Mining XP.");
    public static final Item COMBAT_ESSENCE = registerStackableGlint("combat_essence", "Combat Essence", Items.ROTTEN_FLESH, "A rare drop from actions that grant Combat XP.");
    public static final Item PERSONAL_DELETOR_1 = registerStackableGlint("personal_deletor_1", "Personal Deletor I", Items.DROPPER, "Right-click to configure 4 item types.", "Matching items are removed from your inventory like /clear.", "Existing matching stacks are cleared too.");
    public static final Item PERSONAL_DELETOR_2 = registerStackableGlint("personal_deletor_2", "Personal Deletor II", Items.DROPPER, "Right-click to configure 6 item types.", "Matching items are removed from your inventory like /clear.", "Existing matching stacks are cleared too.");
    public static final Item PERSONAL_DELETOR_3 = registerStackableGlint("personal_deletor_3", "Personal Deletor III", Items.DROPPER, "Right-click to configure 8 item types.", "Matching items are removed from your inventory like /clear.", "Existing matching stacks are cleared too.");
    public static final Item PERSONAL_DELETOR_4 = registerStackableGlint("personal_deletor_4", "Personal Deletor IV", Items.DROPPER, "Right-click to configure 10 item types.", "Matching items are removed from your inventory like /clear.", "Existing matching stacks are cleared too.");
    public static final Item PERSONAL_DELETOR_5 = registerStackableGlint("personal_deletor_5", "Personal Deletor V", Items.DROPPER, "Right-click to configure 12 item types.", "Matching items are removed from your inventory like /clear.", "Existing matching stacks are cleared too.");
    public static final Item MATHEMATICAL_HOE_BLUEPRINT = registerStackableGlint("mathematical_hoe_blueprint", "Mathematical Hoe Blueprint", Items.PAPER, "Used to craft the Gardener's Hoe.");
    public static final Item GARDENERS_HOE = register("gardeners_hoe", "Gardener's Hoe", Items.DIAMOND_HOE, "Farming Fortune: +50", "Harvests 2 nearby fully grown crops.", "Delicate protects immature crops; Auto-Plant replants from inventory or Farming Sack.", "Cultivation: +20 Farming Fortune per level.");
    public static final Item FARMERS_HOE = register("farmers_hoe", "Farmer's Hoe", Items.DIAMOND_HOE, "Farming Fortune: +100", "Only breaks fully grown crops.", "Harvests 5 nearby fully grown crops.", "Tills a 2x2 area.", "Supports Delicate, Auto-Plant, and Cultivation.");
    public static final Item RANCHERS_HOE = register("ranchers_hoe", "Rancher's Hoe", Items.DIAMOND_HOE, "Farming Fortune: +200", "Only breaks fully grown crops.", "Harvests 9 nearby fully grown crops.", "Tills a 5x5 area with water in the center.", "Supports Delicate, Auto-Plant, and Cultivation.");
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
                "Greed replaces Fortune with guaranteed extra ore drops; Greed IV gives +15 Ancient Debris, smelted into Netherite Scrap with Auto-Smelt.");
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
