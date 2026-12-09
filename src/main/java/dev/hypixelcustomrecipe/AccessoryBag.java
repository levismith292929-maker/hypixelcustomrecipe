package dev.hypixelcustomrecipe;

import com.mojang.serialization.Codec;
import com.mojang.serialization.JsonOps;
import com.google.gson.JsonParser;
import com.google.gson.JsonElement;
import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import net.minecraft.core.NonNullList;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.inventory.ChestMenu;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;

import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/** Persistent 36-slot accessory storage and its four-row inventory screen. */
public final class AccessoryBag {
    private static final int SIZE = 36;
    private static final Map<UUID, NonNullList<ItemStack>> CONTENTS = new ConcurrentHashMap<>();
    private static final Map<UUID, List<Long>> RECENT_KILLS = new ConcurrentHashMap<>();
    private static final Map<UUID, Map<UUID, Integer>> TARANTULA_HITS = new ConcurrentHashMap<>();
    private static final Codec<Map<String, ItemStack>> STACK_MAP = Codec.unboundedMap(Codec.STRING, ItemStack.CODEC);

    private AccessoryBag() {}

    public static boolean isAccessory(ItemStack stack) {
        return !stack.isEmpty() && (stack.is(DatapackItems.ADMIN_RING)
                || stack.is(GemstoneAccessoryItems.RUBY_MASK)
                || stack.is(GemstoneAccessoryItems.AMETHYST_MASK)
                || stack.is(GemstoneAccessoryItems.AMBER_MASK)
                || stack.is(GemstoneAccessoryItems.TOPAZ_MASK)
                || stack.is(GemstoneAccessoryItems.SAPPHIRE_MASK)
                || stack.is(GemstoneAccessoryItems.JADE_MASK)
                || stack.is(GemstoneAccessoryItems.OPAL_MASK)
                || stack.is(GemstoneAccessoryItems.JASPER_MASK)
                || stack.is(GemstoneAccessoryItems.NATURE_GEM)
                || stack.is(GemstoneAccessoryItems.GEM_TANK)
                || stack.is(DatapackItems.ZOMBIE_RING)
                || stack.is(DatapackItems.ZOMBIE_RING_2)
                || stack.is(DatapackItems.DEVOUR_RING)
                || stack.is(DatapackItems.ZOMBIE_ARTIFACT)
                || stack.is(DatapackItems.REAPER_ORB)
                || stack.is(DatapackItems.SPIDER_RING)
                || stack.is(DatapackItems.SPIDER_RING_2)
                || stack.is(DatapackItems.TARANTULA_TALISMAN)
                || stack.is(DatapackItems.SPIDER_ARTIFACT)
                || stack.is(DatapackItems.RED_CLAW_TALISMAN)
                || stack.is(DatapackItems.RED_CLAW_RING)
                || stack.is(DatapackItems.RED_CLAW_ARTIFACT)
                || stack.is(DatapackItems.HUNTER_TALISMAN)
                || stack.is(DatapackItems.HUNTER_RING)
                || stack.is(DatapackItems.MANA_AMPLIFIER)
                || stack.is(DatapackItems.SPEED_TALISMAN));
    }

    public static SkyblockStats applyAdminRing(ServerPlayer player, SkyblockStats stats) {
        if (!hasAdminRing(player)) return stats;
        return new SkyblockStats(timesFive(stats.health()), timesFive(stats.defense()),
                timesFive(stats.strength()), timesFive(stats.armorStrength()), timesFive(stats.weaponStrength()),
                timesFive(stats.critChance()), timesFive(stats.critDamage()), timesFive(stats.intelligence()),
                timesFive(stats.manaMaximum()), timesFive(stats.manaRegeneration()), stats.weaponDamage() * 5.0);
    }

    /** Applies the Mana Amplifier to final maximum mana without changing regeneration. */
    public static int applyManaMaximumMultiplier(ServerPlayer player, int maximumMana) {
        return has(player, DatapackItems.MANA_AMPLIFIER)
                ? (int) Math.min(Integer.MAX_VALUE, Math.ceil(maximumMana * 7.0D))
                : maximumMana;
    }

    /** Applies the Mana Amplifier's digit-scaled ability cost. */
    public static int adjustAbilityManaCost(ServerPlayer player, int originalCost) {
        if (originalCost <= 0) return originalCost;
        long adjusted = originalCost;
        if (has(player, DatapackItems.MANA_AMPLIFIER)) {
            int digits = Integer.toString(originalCost).length();
            int divisor = digits >= 3 ? digits : 1;
            adjusted = (long) Math.ceil((double) originalCost * 8.0D / divisor);
        }
        SkyblockPlayerState state = SkyblockPlayerState.get(player);
        if (state.hasMewGoodLuck()) adjusted = (long) Math.ceil(adjusted * 0.90D);
        else if (state.mewBadLuckStacks() > 0) {
            adjusted = (long) Math.ceil(adjusted * Math.pow(2.0D, state.mewBadLuckStacks()));
        }
        return (int) Math.min(Integer.MAX_VALUE, Math.max(1L, adjusted));
    }

    /** Applies the unique gemstone accessories once; duplicates are rejected by the bag. */
    public static SkyblockStats applyGemstoneAccessories(ServerPlayer player, SkyblockStats original) {
        double health = 1.0, defense = 1.0, strength = 1.0, critChance = 1.0;
        double critDamage = 1.0, intelligence = 1.0, mana = 1.0, manaRegen = 1.0, weaponDamage = 1.0;

        if (has(player, GemstoneAccessoryItems.RUBY_MASK)) health += 0.10;

        if (has(player, GemstoneAccessoryItems.AMBER_MASK)) strength += 0.10;
        if (has(player, GemstoneAccessoryItems.TOPAZ_MASK)) critChance += 0.05;
        if (has(player, GemstoneAccessoryItems.SAPPHIRE_MASK)) intelligence += 0.15;
        if (has(player, GemstoneAccessoryItems.JADE_MASK)) defense += 0.20;
        if (has(player, GemstoneAccessoryItems.OPAL_MASK)) critDamage += 0.25;
        if (has(player, GemstoneAccessoryItems.JASPER_MASK)) {
            health += 0.04; defense += 0.04; strength += 0.04;
            critChance += 0.04; critDamage += 0.04; intelligence += 0.04;
            mana += 0.04; manaRegen += 0.04; weaponDamage += 0.04;
        }
        if (has(player, GemstoneAccessoryItems.NATURE_GEM)) {
            health += 0.02; defense += 0.02;
        }

        // Gem Tank contents only grant their auras while the Gem Tank itself is in the Accessory Bag.
        if (has(player, GemstoneAccessoryItems.GEM_TANK)) {
            health += GemTankMenu.qualityPercentFor(player, 0) / 100.0;
            strength += GemTankMenu.qualityPercentFor(player, 2) / 100.0;
            critChance += GemTankMenu.qualityPercentFor(player, 3) / 100.0;
            intelligence += GemTankMenu.qualityPercentFor(player, 4) / 100.0;
            defense += GemTankMenu.qualityPercentFor(player, 5) / 100.0;
            critDamage += GemTankMenu.qualityPercentFor(player, 6) / 100.0;
            double all = GemTankMenu.qualityPercentFor(player, 7) / 100.0;
            health += all; defense += all; strength += all;
            critChance += all; critDamage += all; intelligence += all;
            mana += all; manaRegen += all; weaponDamage += all;
        }

        int reaperStrength = has(player, DatapackItems.REAPER_ORB) ? recentKillCount(player) * 2 : 0;
        int redClawCritDamage = (has(player, DatapackItems.RED_CLAW_ARTIFACT) ? 5 : 0)
                + (has(player, DatapackItems.RED_CLAW_RING) ? 3 : 0)
                + (has(player, DatapackItems.RED_CLAW_TALISMAN) ? 1 : 0);

        return new SkyblockStats(
                scale(original.health(), health), scale(original.defense(), defense),
                scale(original.strength(), strength) + reaperStrength, scale(original.armorStrength(), strength),
                scale(original.weaponStrength(), strength), scale(original.critChance(), critChance),
                scale(original.critDamage(), critDamage) + redClawCritDamage, scale(original.intelligence(), intelligence),
                scale(original.manaMaximum(), mana), scale(original.manaRegeneration(), manaRegen),
                original.weaponDamage() * weaponDamage
        );
    }

    /** Records Slayer accessory kill effects and grants Devour Ring healing. */
    public static void onMobKill(ServerPlayer player) {
        long now = player.level().getGameTime();
        List<Long> kills = RECENT_KILLS.computeIfAbsent(player.getUUID(),
                ignored -> java.util.Collections.synchronizedList(new java.util.ArrayList<>()));
        synchronized (kills) {
            kills.add(now);
            kills.removeIf(tick -> now - tick > 100);
        }
        if (has(player, DatapackItems.DEVOUR_RING)) {
            SkyblockPlayerState state = SkyblockPlayerState.get(player);
            state.heal(Math.max(1, (int) Math.ceil(state.maximumHealth() * 0.02D)));
        }
    }

    private static int recentKillCount(ServerPlayer player) {
        List<Long> kills = RECENT_KILLS.get(player.getUUID());
        if (kills == null) return 0;
        long now = player.level().getGameTime();
        synchronized (kills) {
            kills.removeIf(tick -> now - tick > 100);
            return kills.size();
        }
    }

    /** Additional flat Combat XP awarded for each mob kill. */
    public static int combatXpBonus(ServerPlayer player) {
        return (has(player, DatapackItems.HUNTER_TALISMAN) ? 2 : 0)
                + (has(player, DatapackItems.HUNTER_RING) ? 5 : 0);
    }

    /** Applies the Tarantula Talisman's every-tenth-hit bonus per target. */
    public static float applyTarantulaTalisman(ServerPlayer player, net.minecraft.world.entity.LivingEntity target,
                                               float damage) {
        if (!has(player, DatapackItems.TARANTULA_TALISMAN)) return damage;
        Map<UUID, Integer> hits = TARANTULA_HITS.computeIfAbsent(player.getUUID(),
                ignored -> new ConcurrentHashMap<>());
        int count = hits.merge(target.getUUID(), 1, Integer::sum);
        if (count >= 10) {
            hits.put(target.getUUID(), 0);
            return damage * 1.10F;
        }
        return damage;
    }

    /** Reduces incoming damage from Undead or Arthropod mobs while the matching accessory is worn. */
    public static float incomingDamageMultiplier(ServerPlayer player, net.minecraft.world.entity.LivingEntity attacker) {
        String type = net.minecraft.core.registries.BuiltInRegistries.ENTITY_TYPE
                .getKey(attacker.getType()).getPath();
        boolean undead = java.util.Set.of("zombie", "husk", "drowned", "skeleton", "stray",
                "wither_skeleton", "zombie_villager", "zombified_piglin", "zoglin", "phantom",
                "wither", "skeleton_horse", "zombie_horse").contains(type);
        boolean arthropod = java.util.Set.of("spider", "cave_spider", "bee", "silverfish",
                "endermite").contains(type);
        double reduction = 0.0;
        boolean boss = isBoss(attacker);
        if (undead) {
            if (!boss && has(player, DatapackItems.ZOMBIE_ARTIFACT)) reduction = 0.25;
            else if (has(player, DatapackItems.ZOMBIE_RING) || has(player, DatapackItems.ZOMBIE_RING_2)) reduction = 0.15;
        } else if (arthropod) {
            if (!boss && has(player, DatapackItems.SPIDER_ARTIFACT)) reduction = 0.25;
            else if (has(player, DatapackItems.SPIDER_RING) || has(player, DatapackItems.SPIDER_RING_2)) reduction = 0.15;
        }
        return (float) (1.0 - reduction);
    }

    private static boolean isBoss(net.minecraft.world.entity.LivingEntity entity) {
        if (entity instanceof net.minecraft.world.entity.boss.wither.WitherBoss
                || entity instanceof net.minecraft.world.entity.boss.enderdragon.EnderDragon
                || entity instanceof net.minecraft.world.entity.monster.warden.Warden) return true;
        String type = net.minecraft.core.registries.BuiltInRegistries.ENTITY_TYPE.getKey(entity.getType()).getPath();
        if (java.util.Set.of("maxor", "storm", "goldor", "necron", "livid", "wither_king").contains(type)
                || type.contains("boss")) return true;
        return entity.getCustomName() != null && java.util.Set.of("Maxor", "Storm", "Goldor", "Necron", "Livid")
                .contains(entity.getCustomName().getString());
    }

    /** Total additive Gemstone Fortune percentage from accessories and the Gem Tank. */
    public static double gemstoneFortuneBonusPercent(ServerPlayer player) {
        double bonus = 0.0;
        if (has(player, GemstoneAccessoryItems.AMETHYST_MASK)) bonus += 10.0;
        if (has(player, GemstoneAccessoryItems.NATURE_GEM)) bonus += 2.0;
        if (has(player, GemstoneAccessoryItems.JASPER_MASK)) bonus += 4.0;
        // Gem Tank Fortune is active only while the Gem Tank is in the Accessory Bag.
        if (has(player, GemstoneAccessoryItems.GEM_TANK)) {
            bonus += GemTankMenu.qualityPercentFor(player, 1);
            bonus += GemTankMenu.qualityPercentFor(player, 7);
        }
        return bonus;
    }

    private static int scale(int value, double multiplier) {
        return (int) Math.min(Integer.MAX_VALUE, Math.round(value * multiplier));
    }

    private static boolean has(ServerPlayer player, Item item) {
        return contents(player).stream().anyMatch(stack -> stack.is(item));
    }

    public static boolean hasSpeedTalisman(ServerPlayer player) {
        return has(player, DatapackItems.SPEED_TALISMAN);
    }

    public static double damageBonusMultiplier(ServerPlayer player) {
        return hasAdminRing(player) ? 2.0 : 1.0;
    }

    private static int timesFive(int value) {
        return (int) Math.min(Integer.MAX_VALUE, (long) value * 5L);
    }

    public static boolean hasAdminRing(ServerPlayer player) {
        NonNullList<ItemStack> items = contents(player);
        return items.stream().anyMatch(stack -> stack.is(DatapackItems.ADMIN_RING));
    }

    /** Clears in-memory player caches when an integrated/server world closes. */
    public static void clearWorldCache() {
        CONTENTS.clear();
        RECENT_KILLS.clear();
        TARANTULA_HITS.clear();
    }

    private static NonNullList<ItemStack> contents(ServerPlayer player) {
        return CONTENTS.computeIfAbsent(player.getUUID(), ignored ->
                NonNullList.withSize(SIZE, ItemStack.EMPTY));
    }

    /** Returns copies of stored accessories so permanent progression can inspect owned items. */
    public static List<ItemStack> progressionStacks(ServerPlayer player) {
        return contents(player).stream().filter(stack -> !stack.isEmpty())
                .map(ItemStack::copy).toList();
    }

    public static void clear(ServerPlayer player) {
        NonNullList<ItemStack> items = contents(player);
        for (int i = 0; i < SIZE; i++) items.set(i, ItemStack.EMPTY);
        RECENT_KILLS.remove(player.getUUID());
        TARANTULA_HITS.remove(player.getUUID());
    }

    public static void open(ServerPlayer player) {
        NonNullList<ItemStack> saved = contents(player);
        boolean[] loading = {true};
        SimpleContainer container = new SimpleContainer(SIZE) {
            @Override
            public boolean canPlaceItem(int slot, ItemStack stack) {
                if (!isAccessory(stack)) return false;
                for (int i = 0; i < getContainerSize(); i++) {
                    if (i != slot && getItem(i).is(stack.getItem())) return false;
                }
                return true;
            }

            @Override
            public void setChanged() {
                super.setChanged();
                if (!loading[0]) {
                    NonNullList<ItemStack> current = contents(player);
                    for (int i = 0; i < SIZE; i++) current.set(i, getItem(i).copy());
                }
            }
        };
        for (int i = 0; i < SIZE; i++) container.setItem(i, saved.get(i).copy());
        loading[0] = false;
        player.openMenu(new net.minecraft.world.SimpleMenuProvider(
                (id, inventory, owner) ->
                        new ChestMenu(MenuType.GENERIC_9x4, id, inventory, container, 4),
                Component.literal("Accessory Bag")));
    }

    public static void save(ServerPlayer player, ValueOutput output) {
        try {
            // Empty ItemStack entries encode as minecraft:air with count 0, which
            // the 26.2 item codec rejects. Store only occupied slots, keyed by index.
            Map<String, ItemStack> occupied = new java.util.TreeMap<>();
            NonNullList<ItemStack> items = contents(player);
            for (int i = 0; i < SIZE; i++) {
                ItemStack stack = items.get(i);
                if (!stack.isEmpty()) occupied.put(Integer.toString(i), stack.copy());
            }
            String json = STACK_MAP.encodeStart(
                    player.registryAccess().createSerializationContext(JsonOps.INSTANCE),
                    occupied).getOrThrow().toString();
            output.putString("hypixel_accessory_bag", json);
        } catch (Exception exception) {
            HypixelCustomRecipe.LOGGER.error("Could not save accessory bag for {}", player.getGameProfile().name(), exception);
        }
    }

    public static void load(ServerPlayer player, ValueInput input) {
        String json = input.getStringOr("hypixel_accessory_bag", "");
        NonNullList<ItemStack> items = NonNullList.withSize(SIZE, ItemStack.EMPTY);
        if (!json.isEmpty()) {
            try {
                JsonElement root = JsonParser.parseString(json);
                var ops = player.registryAccess().createSerializationContext(JsonOps.INSTANCE);
                java.util.Set<net.minecraft.world.item.Item> seenItems = new java.util.HashSet<>();
                boolean[] usedGemTypes = new boolean[SIZE];

                // New format: sparse object, so empty slots are never serialized.
                if (root.isJsonObject()) {
                    Map<String, ItemStack> decoded = STACK_MAP.parse(ops, root).getOrThrow();
                    for (Map.Entry<String, ItemStack> entry : decoded.entrySet()) {
                        int slot;
                        try { slot = Integer.parseInt(entry.getKey()); }
                        catch (NumberFormatException ignored) { continue; }
                        if (slot < 0 || slot >= SIZE) continue;
                        ItemStack stack = entry.getValue();
                        if (stack.isEmpty()) continue;
                        boolean allowed = isAccessory(stack) && seenItems.add(stack.getItem());
                        if (allowed) {
                            items.set(slot, stack.copyWithCount(1));
                            
                        }
                    }
                } else if (root.isJsonArray()) {
                    // Backward compatibility: read the old positional array one slot
                    // at a time. A malformed/empty entry no longer discards the other slots.
                    JsonArray legacy = root.getAsJsonArray();
                    for (int i = 0; i < Math.min(SIZE, legacy.size()); i++) {
                        JsonElement element = legacy.get(i);
                        if (element == null || element.isJsonNull()) continue;
                        final int slotIndex = i;
                        ItemStack stack = ItemStack.CODEC.parse(ops, element)
                                .resultOrPartial(message -> HypixelCustomRecipe.LOGGER.warn(
                                        "Skipping invalid legacy accessory bag slot {} for {}: {}", slotIndex,
                                        player.getGameProfile().name(), message))
                                .orElse(ItemStack.EMPTY);
                        if (stack.isEmpty()) continue;
                        boolean allowed = isAccessory(stack) && seenItems.add(stack.getItem());
                        if (allowed) {
                            items.set(i, stack.copyWithCount(1));
                            
                        }
                    }
                }
            } catch (Exception exception) {
                HypixelCustomRecipe.LOGGER.error("Could not load accessory bag for {}", player.getGameProfile().name(), exception);
            }
        }
        CONTENTS.put(player.getUUID(), items);
    }
}
