package dev.hypixelcustomrecipe;

import com.google.common.collect.ImmutableMultimap;
import com.mojang.authlib.GameProfile;
import com.mojang.authlib.properties.Property;
import com.mojang.authlib.properties.PropertyMap;
import eu.pb4.polymer.core.api.item.SimplePolymerItem;
import net.fabricmc.fabric.api.networking.v1.context.PacketContext;
import net.minecraft.ChatFormatting;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.Registry;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.tags.TagKey;
import net.minecraft.util.Unit;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.DyedItemColor;
import net.minecraft.world.item.component.ItemLore;
import net.minecraft.world.item.component.ResolvableProfile;
import net.minecraft.world.item.component.TooltipDisplay;
import net.minecraft.world.item.equipment.ArmorMaterial;
import net.minecraft.world.item.equipment.ArmorType;
import net.minecraft.world.item.equipment.EquipmentAssets;
import net.minecraft.world.item.equipment.EquipmentAsset;
import net.minecraft.world.item.equipment.Equippable;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Base64;
import java.util.EnumMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.Map;
import java.util.UUID;

public final class ModArmorItems {
    private static final String NAMESPACE = "hypixel";
    private static final ArmorMaterial MATERIAL = createMaterial(EquipmentAssets.LEATHER);
    private static final ArmorMaterial KNIGHT_MATERIAL = createMaterial(ResourceKey.create(
            EquipmentAssets.ROOT_ID, Identifier.fromNamespaceAndPath(NAMESPACE, "knight")));
    private static final Map<UUID, Integer> KNIGHT_HITS = new java.util.concurrent.ConcurrentHashMap<>();
    private static final ThreadLocal<Boolean> KNIGHT_REFLECTING = ThreadLocal.withInitial(() -> false);
    private static final Map<String, Item> REGISTERED = new java.util.LinkedHashMap<>();
    private static final Map<String, Stats> REGISTERED_STATS = new java.util.LinkedHashMap<>();
    private static final Map<String, Integer> VANILLA_ARMOR_STRENGTH = Map.of(
            "chainmail_helmet", 4, "chainmail_chestplate", 8,
            "chainmail_leggings", 6, "chainmail_boots", 3
    );
    private static final Map<String, Integer> VANILLA_ARMOR_DEFENSE = Map.ofEntries(
            Map.entry("leather_helmet", 5), Map.entry("leather_chestplate", 10),
            Map.entry("leather_leggings", 7), Map.entry("leather_boots", 3),
            Map.entry("golden_helmet", 10), Map.entry("golden_chestplate", 18),
            Map.entry("golden_leggings", 15), Map.entry("golden_boots", 7),
            Map.entry("chainmail_helmet", 11), Map.entry("chainmail_chestplate", 19),
            Map.entry("chainmail_leggings", 16), Map.entry("chainmail_boots", 8),
            Map.entry("iron_helmet", 13), Map.entry("iron_chestplate", 21),
            Map.entry("iron_leggings", 18), Map.entry("iron_boots", 10),
            Map.entry("diamond_helmet", 17), Map.entry("diamond_chestplate", 30),
            Map.entry("diamond_leggings", 24), Map.entry("diamond_boots", 13),
            Map.entry("netherite_helmet", 23), Map.entry("netherite_chestplate", 36),
            Map.entry("netherite_leggings", 30), Map.entry("netherite_boots", 19),
            Map.entry("copper_helmet", 9), Map.entry("copper_chestplate", 17),
            Map.entry("copper_leggings", 14), Map.entry("copper_boots", 6)
    );

    private ModArmorItems() {
    }


    public static int getVanillaArmorDefense(String itemPath) {
        return VANILLA_ARMOR_DEFENSE.getOrDefault(itemPath, 0);
    }

    public static int getVanillaArmorStrength(String itemPath) {
        return VANILLA_ARMOR_STRENGTH.getOrDefault(itemPath, 0);
    }

    /** Fixed progression values for the two added early-game armor sets. */
    private static int getAddedArmorProgressionScore(String itemPath) {
        String base = itemPath;
        int stars = 0;
        if (base.endsWith("_3star_void")) {
            base = base.substring(0, base.length() - "_3star_void".length());
            stars = 3;
        } else {
            java.util.regex.Matcher matcher = java.util.regex.Pattern
                    .compile("_(\\d+)star$").matcher(base);
            if (matcher.find()) {
                stars = Integer.parseInt(matcher.group(1));
                base = base.substring(0, matcher.start());
            }
        }
        int score = switch (base) {
            case "lapis_helmet", "lapis_chestplate", "lapis_leggings", "lapis_boots" -> 4;
            case "rosetta_helmet", "rosetta_leggings", "rosetta_boots" -> 8;
            case "rosetta_chestplate" -> 9;
            default -> 0;
        };
        for (int i = 0; i < stars && score > 0; i++) {
            score = (score * 3 + 1) / 2; // ceil(score * 1.5), compounded per star
        }
        return score;
    }

    /** Progression score for armor items, including pieces stored in inventory. */
    public static int getProgressionArmorScore(ItemStack stack) {
        if (stack == null || stack.isEmpty()) return 0;
        Identifier id = BuiltInRegistries.ITEM.getKey(stack.getItem());
        String path = id.getPath();
        int progressionScore = getAddedArmorProgressionScore(path);
        if (progressionScore > 0) return progressionScore;
        Stats custom = getStats(stack);
        if (custom != null) {
            return Math.max(0, custom.health / 10 + custom.defense
                    + custom.strength * 4 + custom.intelligence / 2
                    + custom.critChance * 3 + custom.critDamage / 2);
        }
        if (!(path.endsWith("_helmet") || path.endsWith("_chestplate")
                || path.endsWith("_leggings") || path.endsWith("_boots"))) return 0;
        return VANILLA_ARMOR_DEFENSE.getOrDefault(path, 0)
                + VANILLA_ARMOR_STRENGTH.getOrDefault(path, 0) * 4;
    }

    public static void initialize() {
        if (!REGISTERED.isEmpty()) {
            return;
        }

        // Dragon armor — Holy Dragon is intentionally excluded, matching the existing armor lineup.
        registerSet(new ArmorSet(
                "old_dragon", "Old Dragon", 0xAA00AA, 11184810,
                "eyJ0ZXh0dXJlcyI6eyJTS0lOIjp7InVybCI6Imh0dHA6Ly90ZXh0dXJlcy5taW5lY3JhZnQubmV0L3RleHR1cmUvNTI0YzRkYTZhYjI3ZTljOTNmYmY0OWVhMWIxZmVmYWVmYmUyZDRjMGM4YjIyMmUyZmY2YjE4MTc5ZmI1YWRkZiJ9fX0=",
                new Stats(900,110,0,0), new Stats(1500,160,0,0), new Stats(1300,140,0,0), new Stats(800,90,0,0)
        ));
        registerSet(new ArmorSet(
                "protector_dragon", "Protector Dragon", 0xAA00AA, 10066329,
                "eyJ0ZXh0dXJlcyI6eyJTS0lOIjp7InVybCI6Imh0dHA6Ly90ZXh0dXJlcy5taW5lY3JhZnQubmV0L3RleHR1cmUvMWYxYTFjY2JiMDI0ZWQxZDI4NDcxYmM0YjNjMjhkMDkzMjc3MTYxYTM4NzFkMjY5OWQ2OGU1ZDJjMzg3OTY0In19fQ==",
                new Stats(700,135,0,0), new Stats(1200,185,0,0), new Stats(1000,165,0,0), new Stats(600,115,0,0)
        ));
        registerSet(new ArmorSet(
                "strong_dragon", "Strong Dragon", 0xAA00AA, 11141290,
                "eyJ0ZXh0dXJlcyI6eyJTS0lOIjp7InVybCI6Imh0dHA6Ly90ZXh0dXJlcy5taW5lY3JhZnQubmV0L3RleHR1cmUvNzhiYzY1NTFiZWIyMTQ4ZDkzOWI2OTkyNTE0MGQyMzc5ZmUwZmFiNmU3ZDMxZjY1ZGY1MGI1OWU5Zjc3YTBlNCJ9fX0=",
                new Stats(700,110,25,0), new Stats(1200,160,25,0), new Stats(1000,140,25,0), new Stats(600,90,25,0)
        ));
        registerSet(new ArmorSet(
                "superior_dragon", "Superior Dragon", 0xFFAA00, 16766720,
                "eyJ0ZXh0dXJlcyI6eyJTS0lOIjp7InVybCI6Imh0dHA6Ly90ZXh0dXJlcy5taW5lY3JhZnQubmV0L3RleHR1cmUvMWUwMzI5ZjQyMTkyZWU3YzFhMGM3MDRmODJkYmJiZTdjMDBmYmZhM2YwMjBjMTA2N2EyMDg2MzBiOTkxYjk4OCJ9fX0=",
                new Stats(900,130,10,25,2,10), new Stats(1500,190,10,25,2,10), new Stats(1300,170,10,25,2,10), new Stats(800,110,10,25,2,10)
        ));
        registerSet(new ArmorSet(
                "unstable_dragon", "Unstable Dragon", 0xAA00AA, 5570634,
                "eyJ0ZXh0dXJlcyI6eyJTS0lOIjp7InVybCI6Imh0dHA6Ly90ZXh0dXJlcy5taW5lY3JhZnQubmV0L3RleHR1cmUvNjA1ZmM0ZTJiNjhjNDUwNTlhZmVmMzk5OWU5YTk1YWEzZDg5NDM1OTdhNzg5NGU1NjkzOTdkNmNmNWQxNjcyYSJ9fX0=",
                new Stats(700,110,0,25,5,15), new Stats(1200,160,0,0,5,15), new Stats(1000,140,0,0,5,15), new Stats(600,90,0,0,5,15)
        ));
        registerSet(new ArmorSet(
                "wise_dragon", "Wise Dragon", 0xAA00AA, 5636095,
                "eyJ0ZXh0dXJlcyI6eyJTS0lOIjp7InVybCI6Imh0dHA6Ly90ZXh0dXJlcy5taW5lY3JhZnQubmV0L3RleHR1cmUvNTc5N2M3N2NjZWUzYzA0YzNkZWVkNzcwNTk1ZWE4M2VhMWU4NGM5YTQ2MjliNzUzYWY1ZDM1MWMwY2MxMWE3NCJ9fX0=",
                new Stats(700,110,0,125), new Stats(1200,160,0,75), new Stats(1000,140,0,75), new Stats(600,90,0,75)
        ));
        registerSet(new ArmorSet(
                "young_dragon", "Young Dragon", 0xAA00AA, 5635925,
                "eyJ0ZXh0dXJlcyI6eyJTS0lOIjp7InVybCI6Imh0dHA6Ly90ZXh0dXJlcy5taW5lY3JhZnQubmV0L3RleHR1cmUvYTBlODFlZDA3ZGZiMDI0NGQ1NmY0ZDVmMmIzNzU1M2VjMDI2ZmI0Nzk2ZjBmYjBjNTdhOGViMjY0OTgzZTFlMCJ9fX0=",
                new Stats(700,110,0,0), new Stats(1200,160,0,0), new Stats(1000,140,0,0), new Stats(600,90,0,0)
        ));

        // Necron armor keeps its custom player-head helmet and its per-piece leather dye colours.
        registerSet(new ArmorSet(
                "lapis", "Lapis", 0x5555FF, 0x283D9B, null,
                new Stats(550,11,0,0), new Stats(900,19,0,0),
                new Stats(750,16,0,0), new Stats(450,8,0,0)
        ));
        registerSet(new ArmorSet(
                "rosetta", "Rosetta's", 0x55FFFF, 0x6B9CBB, null,
                new Stats(850,20,0,0), new Stats(1350,33,0,0),
                new Stats(1100,27,0,0), new Stats(700,16,0,0)
        ));
        // Dash armor is a movement-focused set; it has no additional SkyBlock stat bonuses.
        registerSet(new ArmorSet(
                "dash", "Dash", 0x55FFFF, 0x2277AA, null,
                new Stats(0,0,0,0), new Stats(0,0,0,0),
                new Stats(0,0,0,0), new Stats(0,0,0,0)
        ));
        registerSet(new ArmorSet(
                "knight", "Knight", 0xFFD700, 0xC9A34A, null,
                new Stats(350,28,7,0,2,5),
                new Stats(600,40,11,0,4,8),
                new Stats(450,35,10,0,3,7),
                new Stats(300,20,5,0,1,4)
        ));
        registerSet(new ArmorSet(
                "necron", "Necron's", 0xFFD000, 15155516,
                "eyJ0ZXh0dXJlcyI6eyJTS0lOIjp7InVybCI6Imh0dHA6Ly90ZXh0dXJlcy5taW5lY3JhZnQubmV0L3RleHR1cmUvMmJiYjJmYTdhNmNhMDg3MjgwZWEwY2I1NjRiNDFlZjFhZTQwNGExOWY3YTgxMjhkM2QyOGM1MTlhODVlMDYzZiJ9fX0=",
                new Stats(1800,100,40,30,0,30), new Stats(2600,140,40,10,0,30), new Stats(2300,125,40,10,0,30), new Stats(1450,85,40,10,0,30),
                new int[]{15155516,15162428,15162428,15167036}, true
        ));
        // Roaring is forged from fully Void-upgraded Necron armor. Its stats match
        // the existing 3-star VOID Necron tier, while its set bonus adds the movement trail.
        registerSet(new ArmorSet(
                "roaring", "Roaring", 0xFFFFFF, 0x090710,
                "eyJ0ZXh0dXJlcyI6eyJTS0lOIjp7InVybCI6Imh0dHA6Ly90ZXh0dXJlcy5taW5lY3JhZnQubmV0L3RleHR1cmUvNWExN2QzNmQxNWM2Yjk5N2FiZDdkYTAwYTA2ZTliMjVmNDBjY2FmMzBiMTBhYzQzYTM5MzYyY2VlM2Q2NTMyYiJ9fX0=",
                new Stats(15660,870,348,484,0,264),
                new Stats(22620,1218,348,165,0,264),
                new Stats(20010,1086,348,165,0,264),
                new Stats(12618,738,348,165,0,264)
        ));
    }


    /** Counts equipped Dash armor pieces, including any starred variants. */
    public static int dashPieceCount(net.minecraft.world.entity.player.Player player) {
        int count = 0;
        if (isSetPiece(player, EquipmentSlot.HEAD, "dash_helmet")) count++;
        if (isSetPiece(player, EquipmentSlot.CHEST, "dash_chestplate")) count++;
        if (isSetPiece(player, EquipmentSlot.LEGS, "dash_leggings")) count++;
        if (isSetPiece(player, EquipmentSlot.FEET, "dash_boots")) count++;
        return count;
    }

    public static int knightPieceCount(LivingEntity player) {
        int count = 0;
        if (isSetPiece(player, EquipmentSlot.HEAD, "knight_helmet")) count++;
        if (isSetPiece(player, EquipmentSlot.CHEST, "knight_chestplate")) count++;
        if (isSetPiece(player, EquipmentSlot.LEGS, "knight_leggings")) count++;
        if (isSetPiece(player, EquipmentSlot.FEET, "knight_boots")) count++;
        return count;
    }

    public static boolean isWearingFullKnightSet(LivingEntity player) {
        return knightPieceCount(player) == 4;
    }

    /** Applies the Knight set's every-Nth-hit reduction and reflection. */
    public static float applyKnightHitBonus(LivingEntity defender, net.minecraft.world.damagesource.DamageSource source,
                                             float damage) {
        if (KNIGHT_REFLECTING.get()) return damage;
        int pieces = knightPieceCount(defender);
        if (pieces < 2) return damage;
        int hit = KNIGHT_HITS.merge(defender.getUUID(), 1, Integer::sum);
        int interval = pieces == 4 ? 3 : pieces == 3 ? 6 : 10;
        if (hit % interval != 0) return damage;
        float reduction = pieces == 4 ? 0.15F : pieces == 3 ? 0.10F : 0.05F;
        float reduced = damage * (1.0F - reduction);
        if (pieces >= 3 && source.getEntity() instanceof LivingEntity attacker && attacker != defender
                && defender.level() instanceof ServerLevel level) {
            float reflect = damage * (pieces == 4 ? 0.15F : 0.10F);
            try {
                KNIGHT_REFLECTING.set(true);
                attacker.hurtServer(level, level.damageSources().thorns(defender), reflect);
            } finally {
                KNIGHT_REFLECTING.remove();
            }
        }
        return reduced;
    }

    public static int getCriticalChance(net.minecraft.world.entity.player.Player player) {
        int chance = SkyblockPlayerState.get(player).level();
        for (EquipmentSlot slot : new EquipmentSlot[]{EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET}) {
            ItemStack stack = player.getItemBySlot(slot);
            Stats stats = getStats(stack);
            if (stats != null) chance += stats.critChance();
        }
        if (isWearingFullRoaringSet(player)) chance += 15;
        return Math.min(chance, 100);
    }

    public static int getCriticalDamage(net.minecraft.world.entity.player.Player player) {
        int damage = SkyblockPlayerState.get(player).level() * 10;
        for (EquipmentSlot slot : new EquipmentSlot[]{EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET}) {
            ItemStack stack = player.getItemBySlot(slot);
            Stats stats = getStats(stack);
            if (stats != null) damage += stats.critDamage();
        }
        return damage;
    }

    /**
     * Collect the registered custom armor stats worn by a player.
     * This is the single equipment aggregation entry point used by the
     * migrated stat engine, HUD, and Stat Viewer.
     */
    public static SkyblockStats getSkyblockStats(LivingEntity player) {
        int health = SkyblockStats.BASE.health();
        int defense = SkyblockStats.BASE.defense();
        int strength = SkyblockStats.BASE.strength();
        int armorStrength = SkyblockStats.BASE.armorStrength();
        int intelligence = SkyblockStats.BASE.intelligence();
        int critChance = SkyblockStats.BASE.critChance();
        int critDamage = SkyblockStats.BASE.critDamage();

        for (EquipmentSlot slot : new EquipmentSlot[]{
                EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET
        }) {
            ItemStack equipped = player.getItemBySlot(slot);
            Stats piece = getStats(equipped);
            if (piece != null) {
                health += piece.health();
                defense += piece.defense();
                strength += piece.strength();
                intelligence += piece.intelligence();
                critChance += piece.critChance();
                critDamage += piece.critDamage();
            } else if (!equipped.isEmpty()) {
                Identifier itemId = BuiltInRegistries.ITEM.getKey(equipped.getItem());
                defense += VANILLA_ARMOR_DEFENSE.getOrDefault(itemId.getPath(), 0);
                armorStrength += VANILLA_ARMOR_STRENGTH.getOrDefault(itemId.getPath(), 0);
            }
            if (player instanceof ServerPlayer serverPlayer) {
                health += EnchantmentSupport.level(serverPlayer, equipped, "growth") * 25;
                intelligence += EnchantmentSupport.level(serverPlayer, equipped, "mana_vampire") * 50;
            }
        }

        boolean roaringSet = isWearingFullRoaringSet(player);
        boolean darkRoaring = isWearingFullDarkRoaringSet(player);
        // This is a separate full-set bonus, deliberately not part of piece stats,
        // so stars, VOID, and DARK upgrades cannot scale it.
        if (roaringSet) critChance += 15;
        return new SkyblockStats(
                health, defense, strength, armorStrength, 0, critChance, critDamage,
                intelligence, darkRoaring ? 10000 : SkyblockStats.BASE.manaMaximum() + intelligence,
                darkRoaring ? 100 : SkyblockStats.BASE.manaRegeneration() + (intelligence + 2) / 4, 1.0
        );
    }

    /** True only when all four Roaring armor pieces are equipped. */
    public static boolean isWearingFullRoaringSet(LivingEntity player) {
        return isRoaringPiece(player, EquipmentSlot.HEAD, "roaring_helmet")
                && isRoaringPiece(player, EquipmentSlot.CHEST, "roaring_chestplate")
                && isRoaringPiece(player, EquipmentSlot.LEGS, "roaring_leggings")
                && isRoaringPiece(player, EquipmentSlot.FEET, "roaring_boots");
    }

    /** True only when every piece of the DARK Roaring tier is equipped. */
    public static boolean isWearingFullDarkRoaringSet(LivingEntity player) {
        return isDarkPiece(player, EquipmentSlot.HEAD, "roaring_helmet")
                && isDarkPiece(player, EquipmentSlot.CHEST, "roaring_chestplate")
                && isDarkPiece(player, EquipmentSlot.LEGS, "roaring_leggings")
                && isDarkPiece(player, EquipmentSlot.FEET, "roaring_boots");
    }

    private static boolean isRoaringPiece(LivingEntity player,
                                          EquipmentSlot slot, String baseId) {
        String path = BuiltInRegistries.ITEM.getKey(player.getItemBySlot(slot).getItem()).getPath();
        return path.equals(baseId) || path.equals(baseId + "_dark")
                || (path.startsWith(baseId + "_")
                && path.substring((baseId + "_").length()).matches("(?:[0-9]+star|3star_void)"));
    }

    private static boolean isDarkPiece(LivingEntity player,
                                       EquipmentSlot slot, String baseId) {
        return BuiltInRegistries.ITEM.getKey(player.getItemBySlot(slot).getItem()).getPath()
                .equals(baseId + "_dark");
    }

    /** True only when all four Necron armor slots are equipped. */
    public static boolean isWearingFullNecronSet(LivingEntity player) {
        return isSetPiece(player, EquipmentSlot.HEAD, "necron_helmet")
                && isSetPiece(player, EquipmentSlot.CHEST, "necron_chestplate")
                && isSetPiece(player, EquipmentSlot.LEGS, "necron_leggings")
                && isSetPiece(player, EquipmentSlot.FEET, "necron_boots");
    }

    private static boolean isSetPiece(LivingEntity player,
                                      EquipmentSlot slot, String baseId) {
        String path = BuiltInRegistries.ITEM.getKey(player.getItemBySlot(slot).getItem()).getPath();
        return path.equals(baseId) || (path.startsWith(baseId + "_")
                && path.substring((baseId + "_").length()).matches("(?:[0-9]+star|3star_void)"));
    }

    private static Stats getStats(ItemStack stack) {
        if (stack.isEmpty()) return null;
        Identifier id = BuiltInRegistries.ITEM.getKey(stack.getItem());
        if (!NAMESPACE.equals(id.getNamespace())) return null;
        return REGISTERED_STATS.get(id.getPath());
    }

    public static Item get(String id) {
        return REGISTERED.get(id);
    }

    public static Map<String, Item> all() {
        return Map.copyOf(REGISTERED);
    }

    private static void registerSet(ArmorSet set) {
        registerPiece(set, "helmet", "Helmet", ArmorType.HELMET, set.helmetTexture == null ? Items.LEATHER_HELMET : Items.PLAYER_HEAD, set.helmetTexture, set.pieceStats[0], set.dyeFor(0));
        registerPiece(set, "chestplate", "Chestplate", ArmorType.CHESTPLATE, Items.LEATHER_CHESTPLATE, null, set.pieceStats[1], set.dyeFor(1));
        registerPiece(set, "leggings", "Leggings", ArmorType.LEGGINGS, Items.LEATHER_LEGGINGS, null, set.pieceStats[2], set.dyeFor(2));
        registerPiece(set, "boots", "Boots", ArmorType.BOOTS, Items.LEATHER_BOOTS, null, set.pieceStats[3], set.dyeFor(3));
    }

    private static void registerPiece(ArmorSet set, String slotId, String slotName, ArmorType type,
                                      Item fallback, String profileTexture, Stats baseStats, int dye) {
        String baseId = set.id + "_" + slotId;
        for (int stars = 0; stars <= (set.id.equals("roaring") ? 5 : 4); stars++) {
            boolean voidUpgraded = stars == 4;
            boolean darkUpgraded = stars == 5;
            String itemId = darkUpgraded ? baseId + "_dark" : voidUpgraded ? baseId + "_3star_void"
                    : (stars == 0 ? baseId : baseId + "_" + stars + "star");
            String displayName = set.displayName + " " + slotName
                    + (darkUpgraded ? " DARK" : voidUpgraded ? " VOID" : (stars == 0 ? "" : " " + "★".repeat(stars)));
            Stats scaled;
            if (darkUpgraded) {
                // DARK Roaring doubles the established Roaring/VOID stat line.
                scaled = baseStats.scale(2);
            } else if (voidUpgraded) {
                Stats threeStar = baseStats.scale(3);
                // Void armor keeps the existing +500% bonus to its other stats,
                // while Intelligence receives a +1000% bonus (11x total).
                scaled = new Stats(
                        threeStar.health * 6,
                        threeStar.defense * 6,
                        threeStar.strength * 6,
                        threeStar.intelligence * 11,
                        threeStar.critChance * 6,
                        threeStar.critDamage * 6
                );
            } else {
                scaled = baseStats.scale(stars);
            }
            List<Component> lore = new ArrayList<>();
            lore.add(ItemFormatting.lore("Health: " + Integer.toString((int) Math.round(scaled.health / 10.0))));
            lore.add(ItemFormatting.lore("Defense: " + scaled.defense));
            lore.add(ItemFormatting.lore("Growth: +25 Health per level."));
            lore.add(ItemFormatting.lore("Rejuvenate: +10 Health Regen per level."));
            lore.add(ItemFormatting.lore("Mana Vampire: +50 Intelligence per level."));
            if (scaled.strength != 0) {
                lore.add(ItemFormatting.lore("Strength: " + scaled.strength));
            }
            if (scaled.intelligence != 0) {
                lore.add(ItemFormatting.lore("Intelligence: " + scaled.intelligence));
            }
            if (scaled.critChance != 0) {
                lore.add(ItemFormatting.lore("Crit Chance: " + scaled.critChance + "%"));
            }
            if (scaled.critDamage != 0) {
                lore.add(ItemFormatting.lore("Crit Damage: " + scaled.critDamage + "%"));
            }
            if (set.id.equals("dash")) {
                lore.add(ItemFormatting.lore("Passive Ability: DASH"));
                lore.add(ItemFormatting.lore("Right Click with an empty hand to dash."));
                lore.add(ItemFormatting.lore("Cooldown: 5 ticks"));
                lore.add(ItemFormatting.lore("1 Piece: 3 block dash - 1% Max Mana"));
                lore.add(ItemFormatting.lore("2 Pieces: 6 block dash - 3% Max Mana"));
                lore.add(ItemFormatting.lore("3 Pieces: 9 block dash - 5% Max Mana"));
                lore.add(ItemFormatting.lore("4 Pieces: 12 block dash - 6% Max Mana"));
                lore.add(ItemFormatting.lore("Speed Talisman alone: 10 block dash - 5% Max Mana"));
                lore.add(ItemFormatting.lore("With Speed Talisman: +5 blocks and +4 percentage points to Mana cost."));
                lore.add(ItemFormatting.lore("Cooldown: 5 ticks"));
            }
            if (set.id.equals("knight")) {
                lore.add(ItemFormatting.lore("Full Set Bonus: Knight's Resolve"));
                lore.add(ItemFormatting.lore("2 Pieces: Every 10th hit taken reduces damage by 5%."));
                lore.add(ItemFormatting.lore("3 Pieces: Every 6th hit taken reduces damage by 10% and reflects 10%."));
                lore.add(ItemFormatting.lore("4 Pieces: Every 3rd hit taken reduces damage by 15% and reflects 15%."));
                lore.add(ItemFormatting.lore("Full Set Bonus: Shield Mastery"));
                lore.add(ItemFormatting.lore("4 Pieces: You can attack while blocking, but deal 50% less damage."));
            }
            if (set.id.equals("roaring")) {
                lore.add(ItemFormatting.lore("Full Set Bonus: Roaring Momentum"));
                lore.add(ItemFormatting.lore("Full Set: Leaves a white and purple afterimage trail while moving."));
                lore.add(ItemFormatting.lore("Your own afterimages are hidden from your view."));
                lore.add(ItemFormatting.lore("Full Set Bonus: +15% Crit Chance (not increased by stars, VOID, or DARK)."));
                if (darkUpgraded) {
                    lore.add(ItemFormatting.lore("Ability: CHARGE"));
                    lore.add(ItemFormatting.lore("Hold Shift + Ctrl + Right Click to drain all Mana."));
                    lore.add(ItemFormatting.lore("Drains 400 Mana per second (20 per tick)."));
                    lore.add(ItemFormatting.lore("Release Right Click at 0 Mana to fire the instant-kill beam."));
                }
            }
            if (set.necronBonus) {
                lore.add(ItemFormatting.lore("Full Set Bonus: Necron's Guards"));
                lore.add(ItemFormatting.lore("When hit, summons two armored wither skeletons."));
                lore.add(ItemFormatting.lore("Cooldown: 30 seconds"));
            }

            ResourceKey<Item> key = ResourceKey.create(
                    Registries.ITEM,
                    Identifier.fromNamespaceAndPath(NAMESPACE, itemId)
            );
            Item.Properties properties = new Item.Properties()
                    .setId(key)
                    .stacksTo(1)
                    .enchantable(15);
            if (type == ArmorType.HELMET && !set.id.equals("knight")) {
                // Existing dragon/Necron helmets intentionally use player-head rendering.
                properties.component(DataComponents.EQUIPPABLE,
                        Equippable.builder(EquipmentSlot.HEAD).setEquipSound(SoundEvents.ARMOR_EQUIP_LEATHER).build());
            } else {
                // Knight uses its own equipment asset for every armor slot, including the helmet.
                properties.humanoidArmor(set.id.equals("knight") ? KNIGHT_MATERIAL : MATERIAL, type);
            }
            if (set.id.equals("knight")) {
                properties.component(DataComponents.ITEM_MODEL,
                        Identifier.fromNamespaceAndPath(NAMESPACE, "knight_" + slotId));
            }
            properties.component(DataComponents.UNBREAKABLE, Unit.INSTANCE)
                    .component(DataComponents.TOOLTIP_DISPLAY, new TooltipDisplay(false, new LinkedHashSet<>(Set.of(DataComponents.UNBREAKABLE))))
                    .component(DataComponents.CUSTOM_NAME, ItemFormatting.name(displayName, set.nameColor))
                    .component(DataComponents.LORE, new ItemLore(lore));
            if (type != ArmorType.HELMET) {
                properties.component(DataComponents.DYED_COLOR, new DyedItemColor(dye));
            }
            if (profileTexture != null) {
                properties.component(DataComponents.PROFILE, createProfile(profileTexture, itemId));
            }

            Item item = new SimplePolymerItem(properties, fallback) {
                @Override
                public void modifyBasePolymerItemStack(ItemStack out, ItemStack stack, PacketContext context, HolderLookup.Provider lookup) {
                    var profile = stack.get(DataComponents.PROFILE);
                    if (profile != null) {
                        out.set(DataComponents.PROFILE, profile);
                    }
                    if (set.id.equals("knight")) {
                        out.set(DataComponents.ITEM_MODEL,
                                Identifier.fromNamespaceAndPath(NAMESPACE, "knight_" + slotId));
                        // Polymer's leather fallback must retain the custom equipment asset
                        // so the client renders the Knight armor layer instead of a missing texture.
                        var equippable = stack.get(DataComponents.EQUIPPABLE);
                        if (equippable != null) {
                            out.set(DataComponents.EQUIPPABLE, equippable);
                        }
                    }
                    var dyedColor = stack.get(DataComponents.DYED_COLOR);
                    if (dyedColor != null) {
                        out.set(DataComponents.DYED_COLOR, dyedColor);
                    }
                }
            };
            Registry.register(BuiltInRegistries.ITEM, key, item);
            REGISTERED.put(itemId, item);
            REGISTERED_STATS.put(itemId, scaled);
        }
    }

    private static ResolvableProfile createProfile(String textureValue, String itemId) {
        Property texture = new Property("textures", textureValue);
        PropertyMap properties = new PropertyMap(ImmutableMultimap.of("textures", texture));
        GameProfile profile = new GameProfile(
                UUID.nameUUIDFromBytes(("hypixel:" + itemId).getBytes(StandardCharsets.UTF_8)),
                "Hypixel",
                properties
        );
        return ResolvableProfile.createResolved(profile);
    }

    private static ArmorMaterial createMaterial(ResourceKey<EquipmentAsset> assetKey) {
        Map<ArmorType, Integer> defense = new EnumMap<>(ArmorType.class);
        defense.put(ArmorType.HELMET, 0);
        defense.put(ArmorType.CHESTPLATE, 0);
        defense.put(ArmorType.LEGGINGS, 0);
        defense.put(ArmorType.BOOTS, 0);
        TagKey<Item> repairTag = TagKey.create(
                Registries.ITEM,
                Identifier.fromNamespaceAndPath("minecraft", "repairs_leather_armor")
        );
        return new ArmorMaterial(
                5,
                defense,
                15,
                SoundEvents.ARMOR_EQUIP_LEATHER,
                0.0f,
                0.0f,
                repairTag,
                assetKey
        );
    }

    private record ArmorSet(
            String id,
            String displayName,
            int nameColor,
            String helmetTexture,
            Stats[] pieceStats,
            int[] perPieceDyes,
            boolean necronBonus
    ) {
        ArmorSet(String id, String displayName, int nameColor, int dyeColor, String helmetTexture,
                 Stats helmet, Stats chestplate, Stats leggings, Stats boots) {
            this(id, displayName, nameColor, helmetTexture,
                    new Stats[]{helmet, chestplate, leggings, boots},
                    new int[]{dyeColor, dyeColor, dyeColor, dyeColor}, false);
        }

        ArmorSet(String id, String displayName, int nameColor, int dyeColor, String helmetTexture,
                 Stats helmet, Stats chestplate, Stats leggings, Stats boots,
                 int[] perPieceDyes, boolean necronBonus) {
            this(id, displayName, nameColor, helmetTexture,
                    new Stats[]{helmet, chestplate, leggings, boots}, perPieceDyes, necronBonus);
        }

        int dyeFor(int index) {
            return perPieceDyes[index];
        }
    }

    private record Stats(int health, int defense, int strength, int intelligence, int critChance, int critDamage) {
        Stats(int health, int defense, int strength, int intelligence) {
            this(health, defense, strength, intelligence, 0, 0);
        }

        Stats multiply(int multiplier) {
            return new Stats(health * multiplier, defense * multiplier, strength * multiplier,
                    intelligence * multiplier, critChance * multiplier, critDamage * multiplier);
        }

        Stats scale(int stars) {
            double multiplier = switch (stars) {
                case 1 -> 1.10;
                case 2 -> 1.25;
                case 3 -> 1.45;
                default -> 1.0;
            };
            return new Stats(
                    (int) Math.round(health * multiplier),
                    (int) Math.round(defense * multiplier),
                    (int) Math.round(strength * multiplier),
                    (int) Math.round(intelligence * multiplier),
                    (int) Math.round(critChance * multiplier),
                    (int) Math.round(critDamage * multiplier)
            );
        }
    }
}
