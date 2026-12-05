package dev.hypixelcustomrecipe;

import net.fabricmc.fabric.api.event.lifecycle.v1.ServerEntityEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.boss.enderdragon.EnderDragon;
import net.minecraft.world.entity.boss.wither.WitherBoss;
import net.minecraft.world.entity.monster.warden.Warden;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Permanent player gear records and the non-Voidridden enemy gear/AI progression.
 * Scores are progression gates, not damage values.
 */
public final class EnemyGearProgression {
    private static final Map<UUID, Progress> PLAYER_PROGRESS = new ConcurrentHashMap<>();
    private static final Map<UUID, Long> LAST_DODGE = new ConcurrentHashMap<>();
    private static final Map<UUID, Long> LAST_DAMAGE_DODGE = new ConcurrentHashMap<>();
    private static final Map<UUID, Mob> PENDING_EQUIPMENT = new ConcurrentHashMap<>();
    private static final Map<UUID, Long> NEXT_ABILITY = new ConcurrentHashMap<>();
    private static final Map<UUID, Integer> TARANTULA_HITS = new ConcurrentHashMap<>();
    private static final Map<UUID, Integer> SCYTHE_USES = new ConcurrentHashMap<>();
    private static final Map<UUID, List<Long>> REAPER_KILLS = new ConcurrentHashMap<>();
    private static final Map<UUID, Long> LAST_HEALTHBAR_UPDATE = new ConcurrentHashMap<>();
    // Extended maxima are stored separately because Minecraft's MAX_HEALTH
    // attribute is clamped to its vanilla attribute range.
    private static final Map<UUID, Double> EXTENDED_MOB_MAX_HEALTH = new ConcurrentHashMap<>();
    private static final Map<UUID, Bloodlust> BLOODLUST = new ConcurrentHashMap<>();
    private static final Map<UUID, Vec3> ROARING_LAST_POSITIONS = new ConcurrentHashMap<>();
    private static final Map<UUID, List<TrailSegment>> ROARING_TRAILS = new ConcurrentHashMap<>();

    private static final Map<String, Double> WEAPON_POINTS = new ConcurrentHashMap<>(Map.ofEntries(
            Map.entry("wooden_sword", 0.1D), Map.entry("stone_sword", 0.25D),
            Map.entry("bow", 1.0D), Map.entry("crossbow", 1.5D), Map.entry("trident", 2.0D),
            Map.entry("iron_sword", 0.5D), Map.entry("golden_sword", 0.4D),
            Map.entry("diamond_sword", 1.0D), Map.entry("netherite_sword", 2.0D),
            Map.entry("wooden_axe", 0.1D), Map.entry("stone_axe", 0.2D),
            Map.entry("iron_axe", 0.4D), Map.entry("golden_axe", 0.4D),
            Map.entry("diamond_axe", 0.8D), Map.entry("netherite_axe", 1.5D),
            Map.entry("copper_sword", 0.65D), Map.entry("copper_axe", 0.5D),
            Map.entry("hunter_knife", 0.5D), Map.entry("raider_axe", 0.75D),
            Map.entry("zombie_sword", 5.0D), Map.entry("ornate_zombie_sword", 8.0D),
            Map.entry("embellished_zombie_sword", 12.0D), Map.entry("aote", 6.0D),
            Map.entry("aotv", 9.0D), Map.entry("aotd", 15.0D),
            Map.entry("livid_dagger", 22.0D), Map.entry("halberd_of_the_shredded", 25.0D),
            Map.entry("atomsplit_katana", 35.0D), Map.entry("dark_claymore", 45.0D),
            Map.entry("astraea", 65.0D), Map.entry("hyperion", 75.0D),
            Map.entry("necrons_scythe", 50.0D), Map.entry("vengence", 15.0D),
            Map.entry("voidsplit_katana", 30.0D), Map.entry("soul_blade", 125.0D)
    ));

    private static final Map<String, Integer> ARMOR_POINTS = new ConcurrentHashMap<>(Map.ofEntries(
            Map.entry("leather_helmet", 1), Map.entry("leather_chestplate", 1),
            Map.entry("leather_leggings", 1), Map.entry("leather_boots", 1),
            Map.entry("golden_helmet", 2), Map.entry("golden_chestplate", 2),
            Map.entry("golden_leggings", 2), Map.entry("golden_boots", 2),
            Map.entry("chainmail_helmet", 3), Map.entry("chainmail_chestplate", 3),
            Map.entry("chainmail_leggings", 3), Map.entry("chainmail_boots", 3),
            Map.entry("copper_helmet", 3), Map.entry("copper_chestplate", 4),
            Map.entry("copper_leggings", 3), Map.entry("copper_boots", 3),
            Map.entry("iron_helmet", 4), Map.entry("iron_chestplate", 5),
            Map.entry("iron_leggings", 4), Map.entry("iron_boots", 4),
            Map.entry("diamond_helmet", 7), Map.entry("diamond_chestplate", 8),
            Map.entry("diamond_leggings", 7), Map.entry("diamond_boots", 7),
            Map.entry("netherite_helmet", 10), Map.entry("netherite_chestplate", 10),
            Map.entry("netherite_leggings", 10), Map.entry("netherite_boots", 10),
            Map.entry("lapis_helmet", 4), Map.entry("lapis_chestplate", 4),
            Map.entry("lapis_leggings", 4), Map.entry("lapis_boots", 4),
            Map.entry("rosetta_helmet", 8), Map.entry("rosetta_chestplate", 9),
            Map.entry("rosetta_leggings", 8), Map.entry("rosetta_boots", 8),
            Map.entry("dash_helmet", 1), Map.entry("dash_chestplate", 1),
            Map.entry("dash_leggings", 1), Map.entry("dash_boots", 1),
            Map.entry("knight_helmet", 15), Map.entry("knight_chestplate", 25),
            Map.entry("knight_leggings", 20), Map.entry("knight_boots", 12),
            Map.entry("old_dragon_helmet", 20), Map.entry("old_dragon_chestplate", 35),
            Map.entry("old_dragon_leggings", 30), Map.entry("old_dragon_boots", 18),
            Map.entry("young_dragon_helmet", 20), Map.entry("young_dragon_chestplate", 35),
            Map.entry("young_dragon_leggings", 30), Map.entry("young_dragon_boots", 18),
            Map.entry("protector_dragon_helmet", 22), Map.entry("protector_dragon_chestplate", 38),
            Map.entry("protector_dragon_leggings", 32), Map.entry("protector_dragon_boots", 20),
            Map.entry("wise_dragon_helmet", 23), Map.entry("wise_dragon_chestplate", 38),
            Map.entry("wise_dragon_leggings", 32), Map.entry("wise_dragon_boots", 20),
            Map.entry("strong_dragon_helmet", 25), Map.entry("strong_dragon_chestplate", 42),
            Map.entry("strong_dragon_leggings", 35), Map.entry("strong_dragon_boots", 22),
            Map.entry("unstable_dragon_helmet", 25), Map.entry("unstable_dragon_chestplate", 40),
            Map.entry("unstable_dragon_leggings", 34), Map.entry("unstable_dragon_boots", 21),
            Map.entry("superior_dragon_helmet", 30), Map.entry("superior_dragon_chestplate", 50),
            Map.entry("superior_dragon_leggings", 42), Map.entry("superior_dragon_boots", 26),
            Map.entry("necron_helmet", 100), Map.entry("necron_chestplate", 150),
            Map.entry("necron_leggings", 130), Map.entry("necron_boots", 80),
            Map.entry("roaring_helmet", 300), Map.entry("roaring_chestplate", 500),
            Map.entry("roaring_leggings", 450), Map.entry("roaring_boots", 275)
    ));

    private static final Map<String, Integer> USABLE_POINTS = new ConcurrentHashMap<>(Map.ofEntries(
            Map.entry("zombie_ring", 1), Map.entry("spider_ring", 1),
            Map.entry("red_claw_talisman", 1), Map.entry("hunter_talisman", 1),
            Map.entry("devour_ring", 2), Map.entry("tarantula_talisman", 2),
            Map.entry("red_claw_ring", 2), Map.entry("hunter_ring", 2),
            Map.entry("speed_talisman", 2), Map.entry("zombie_artifact", 3),
            Map.entry("spider_artifact", 3), Map.entry("red_claw_artifact", 3),
            Map.entry("reaper_orb", 4), Map.entry("mana_amplifier", 5),
            Map.entry("ruby_mask", 4), Map.entry("amethyst_mask", 4),
            Map.entry("amber_mask", 4), Map.entry("topaz_mask", 4),
            Map.entry("sapphire_mask", 4), Map.entry("jade_mask", 4),
            Map.entry("opal_mask", 4), Map.entry("jasper_mask", 4),
            Map.entry("nature_gem", 3), Map.entry("gem_tank", 8),
            Map.entry("admin_ring", 10)
    ));

    // Enemy progression is isolated by dimension: players in one world never
    // raise equipment or health scaling in another world.
    private static final Map<net.minecraft.resources.ResourceKey<net.minecraft.world.level.Level>, Averages>
            WORLD_AVERAGES = new ConcurrentHashMap<>();
    private static final Map<net.minecraft.resources.ResourceKey<net.minecraft.world.level.Level>, Double>
            WORLD_AVERAGE_DAMAGE = new ConcurrentHashMap<>();
    private static long lastPlayerScan = Long.MIN_VALUE;

    private EnemyGearProgression() {}

    /** Register progression values for future custom items as they are added to the mod. */
    public static void registerWeaponPoints(Item item, double points) {
        if (item == null) return;
        if (points <= 0.0D) WEAPON_POINTS.remove(itemPath(item));
        else WEAPON_POINTS.put(itemPath(item), points);
    }

    public static void registerArmorPoints(Item item, int points) {
        if (item == null) return;
        if (points <= 0) ARMOR_POINTS.remove(itemPath(item));
        else ARMOR_POINTS.put(itemPath(item), points);
    }

    public static void registerUsablePoints(Item item, int points) {
        if (item == null) return;
        if (points <= 0) USABLE_POINTS.remove(itemPath(item));
        else USABLE_POINTS.put(itemPath(item), points);
    }

    public static void initialize() {
        ServerLifecycleEvents.SERVER_STOPPING.register(server -> {
            PLAYER_PROGRESS.clear();
            LAST_DODGE.clear();
            LAST_DAMAGE_DODGE.clear();
            PENDING_EQUIPMENT.clear();
            NEXT_ABILITY.clear();
            TARANTULA_HITS.clear();
            SCYTHE_USES.clear();
            REAPER_KILLS.clear();
            LAST_HEALTHBAR_UPDATE.clear();
            EXTENDED_MOB_MAX_HEALTH.clear();
            BLOODLUST.clear();
            ROARING_LAST_POSITIONS.clear();
            ROARING_TRAILS.clear();
            WORLD_AVERAGES.clear();
            WORLD_AVERAGE_DAMAGE.clear();
            lastPlayerScan = Long.MIN_VALUE;
            AccessoryBag.clearWorldCache();
            GemTankMenu.clearWorldCache();
        });
        ServerEntityEvents.ENTITY_LOAD.register((entity, level) -> {
            if (!(entity instanceof Mob mob) || !isEligibleMob(mob)) return;
            disableEquipmentDrops(mob);
            // New mobs can load before the first player-progression scan. Defer
            // their first equipment roll so they never permanently spawn unequipped.
            if (mob.tickCount == 0) {
                if (WORLD_AVERAGES.containsKey(level.dimension())) equipForCurrentProgression(mob, level);
                else PENDING_EQUIPMENT.put(mob.getUUID(), mob);
            }
        });

        ServerTickEvents.END_SERVER_TICK.register(server -> {
            long gameTime = server.overworld().getGameTime();
            for (ServerPlayer player : server.getPlayerList().getPlayers()) scanPlayer(player);
            if (gameTime % 20L == 0L || lastPlayerScan == Long.MIN_VALUE) {
                lastPlayerScan = gameTime;
                for (ServerLevel world : server.getAllLevels()) {
                    WORLD_AVERAGES.put(world.dimension(), calculateAverages(server, world));
                    WORLD_AVERAGE_DAMAGE.put(world.dimension(),
                            calculateAveragePlayerDamage(world));
                }
                for (Mob pending : PENDING_EQUIPMENT.values()) {
                    if (pending.isAlive() && !pending.isRemoved()
                            && pending.level() instanceof ServerLevel pendingLevel
                            && WORLD_AVERAGES.containsKey(pendingLevel.dimension())) {
                        equipForCurrentProgression(pending, pendingLevel);
                    }
                }
                PENDING_EQUIPMENT.entrySet().removeIf(entry ->
                        entry.getValue() == null || entry.getValue().isRemoved()
                                || WORLD_AVERAGES.containsKey(entry.getValue().level().dimension()));
            }
            LAST_DODGE.keySet().removeIf(id -> server.getPlayerList().getPlayer(id) == null);
            NEXT_ABILITY.keySet().removeIf(id -> server.getPlayerList().getPlayer(id) == null);
        });

        ServerLivingEntityEvents.AFTER_DEATH.register((entity, source) -> {
            if (!(source.getEntity() instanceof Mob killer) || !isEligibleMob(killer)) return;
            ItemStack accessory = killer.getOffhandItem();
            String id = itemPath(accessory);
            if (id.equals("devour_ring")) killer.heal(5.0F);
            if (id.equals("reaper_orb")) {
                List<Long> kills = REAPER_KILLS.computeIfAbsent(killer.getUUID(), ignored -> new ArrayList<>());
                long now = killer.level().getGameTime();
                kills.removeIf(tick -> now - tick > 100L);
                kills.add(now);
            }
            if (itemPath(killer.getMainHandItem()).equals("vengence")) {
                long now = killer.level().getGameTime();
                Bloodlust previous = BLOODLUST.get(killer.getUUID());
                int stacks = previous == null || previous.expiresAt < now ? 1 : previous.stacks + 1;
                BLOODLUST.put(killer.getUUID(), new Bloodlust(stacks, now + 60L));
            }
        });
    }

    public static void savePlayer(ServerPlayer player, ValueOutput output) {
        Progress progress = PLAYER_PROGRESS.get(player.getUUID());
        if (progress == null) progress = new Progress();
        output.putDouble("hypixel_enemy_best_weapon", progress.weapon);
        output.putInt("hypixel_enemy_best_usable", progress.usable);
        output.putInt("hypixel_enemy_best_armor_head", progress.armor[0]);
        output.putInt("hypixel_enemy_best_armor_chest", progress.armor[1]);
        output.putInt("hypixel_enemy_best_armor_legs", progress.armor[2]);
        output.putInt("hypixel_enemy_best_armor_feet", progress.armor[3]);
    }

    public static void loadPlayer(ServerPlayer player, ValueInput input) {
        Progress progress = new Progress();
        progress.weapon = Math.max(0.0D, input.getDoubleOr("hypixel_enemy_best_weapon", 0.0D));
        progress.usable = Math.max(0, input.getIntOr("hypixel_enemy_best_usable", 0));
        progress.armor[0] = Math.max(0, input.getIntOr("hypixel_enemy_best_armor_head", 0));
        progress.armor[1] = Math.max(0, input.getIntOr("hypixel_enemy_best_armor_chest", 0));
        progress.armor[2] = Math.max(0, input.getIntOr("hypixel_enemy_best_armor_legs", 0));
        progress.armor[3] = Math.max(0, input.getIntOr("hypixel_enemy_best_armor_feet", 0));
        PLAYER_PROGRESS.put(player.getUUID(), progress);
    }

    private static void scanPlayer(ServerPlayer player) {
        Progress progress = PLAYER_PROGRESS.computeIfAbsent(player.getUUID(), ignored -> new Progress());
        for (int slot = 0; slot < player.getInventory().getContainerSize(); slot++) {
            recordStack(progress, player.getInventory().getItem(slot));
        }
        for (EquipmentSlot slot : new EquipmentSlot[]{EquipmentSlot.HEAD, EquipmentSlot.CHEST,
                EquipmentSlot.LEGS, EquipmentSlot.FEET, EquipmentSlot.OFFHAND}) {
            recordStack(progress, player.getItemBySlot(slot));
        }
        for (ItemStack stack : AccessoryBag.progressionStacks(player)) recordStack(progress, stack);
    }

    private static void recordStack(Progress progress, ItemStack stack) {
        if (stack == null || stack.isEmpty()) return;
        double weapon = weaponPoints(stack);
        if (weapon > progress.weapon) progress.weapon = weapon;
        int armor = armorPoints(stack);
        int slot = armorSlotIndex(stack);
        if (slot >= 0 && armor > progress.armor[slot]) progress.armor[slot] = armor;
        int usable = usablePoints(stack);
        if (usable > progress.usable) progress.usable = usable;
    }

    private static Averages calculateAverages(MinecraftServer server, ServerLevel world) {
        List<ServerPlayer> players = server.getPlayerList().getPlayers().stream()
                .filter(player -> player.level() == world).toList();
        if (players.isEmpty()) return Averages.EMPTY;
        double weapon = 0.0D;
        double usable = 0.0D;
        double[] armor = new double[4];
        for (ServerPlayer player : players) {
            Progress progress = PLAYER_PROGRESS.computeIfAbsent(player.getUUID(), ignored -> new Progress());
            weapon += progress.weapon;
            usable += progress.usable;
            for (int i = 0; i < 4; i++) armor[i] += progress.armor[i];
        }
        double count = players.size();
        for (int i = 0; i < 4; i++) armor[i] /= count;
        return new Averages(weapon / count, armor, usable / count);
    }

    public static double weaponPoints(ItemStack stack) {
        if (stack == null || stack.isEmpty()) return 0.0D;
        Double configured = WEAPON_POINTS.get(itemPath(stack));
        if (configured != null) return configured;
        // Future custom weapons with registered SkyBlock stats join progression automatically.
        Identifier id = BuiltInRegistries.ITEM.getKey(stack.getItem());
        if (id != null && id.getNamespace().equals("hypixel")) {
            int damage = VanillaWeaponStats.get(stack).damage();
            return damage > 0 ? Math.max(0.1D, damage / 100.0D) : 0.0D;
        }
        return 0.0D;
    }

    public static int armorPoints(ItemStack stack) {
        if (stack == null || stack.isEmpty()) return 0;
        String path = itemPath(stack);
        if (path.endsWith("_dark")) {
            String base = path.substring(0, path.length() - 5);
            return switch (base) {
                case "roaring_helmet" -> 8000;
                case "roaring_chestplate" -> 10000;
                case "roaring_leggings" -> 9000;
                case "roaring_boots" -> 7000;
                default -> 0;
            };
        }
        if (path.endsWith("_3star_void")) {
            String base = path.substring(0, path.length() - "_3star_void".length());
            if (base.startsWith("necron_")) {
                return switch (base) {
                    case "necron_helmet" -> 300;
                    case "necron_chestplate" -> 450;
                    case "necron_leggings" -> 390;
                    case "necron_boots" -> 240;
                    default -> 0;
                };
            }
            return applyStarMultiplier(ARMOR_POINTS.getOrDefault(base, 0), 3);
        }
        int stars = 0;
        String base = path;
        java.util.regex.Matcher matcher = java.util.regex.Pattern.compile("_(\\d+)star$").matcher(path);
        if (matcher.find()) {
            stars = Integer.parseInt(matcher.group(1));
            base = path.substring(0, matcher.start());
        }
        int basePoints = ARMOR_POINTS.getOrDefault(base, 0);
        // ModArmorItems already includes the star scaling for custom fallback sets.
        if (basePoints <= 0) return ModArmorItems.getProgressionArmorScore(stack);
        return applyStarMultiplier(basePoints, stars);
    }

    private static int applyStarMultiplier(int base, int stars) {
        int score = base;
        for (int i = 0; i < stars && score > 0; i++) {
            score = (int) Math.min(Integer.MAX_VALUE, ((long) score * 3L + 1L) / 2L);
        }
        return score;
    }

    private static int armorSlotIndex(ItemStack stack) {
        String path = itemPath(stack);
        if (path.endsWith("_helmet")) return 0;
        if (path.endsWith("_chestplate")) return 1;
        if (path.endsWith("_leggings")) return 2;
        if (path.endsWith("_boots")) return 3;
        if (path.endsWith("_dark")) {
            if (path.contains("_helmet_")) return 0;
            if (path.contains("_chestplate_")) return 1;
            if (path.contains("_leggings_")) return 2;
            if (path.contains("_boots_")) return 3;
        }
        if (path.endsWith("_3star_void") || path.matches(".*_[0-9]+star$")) {
            if (path.contains("_helmet_")) return 0;
            if (path.contains("_chestplate_")) return 1;
            if (path.contains("_leggings_")) return 2;
            if (path.contains("_boots_")) return 3;
        }
        return -1;
    }

    private static int usablePoints(ItemStack stack) {
        if (stack == null || stack.isEmpty() || !AccessoryBag.isAccessory(stack)) return 0;
        return USABLE_POINTS.getOrDefault(itemPath(stack), 1);
    }

    private static String itemPath(ItemStack stack) {
        if (stack == null || stack.isEmpty()) return "";
        Identifier id = BuiltInRegistries.ITEM.getKey(stack.getItem());
        return id == null ? "" : id.getPath();
    }

    private static void equipForCurrentProgression(Mob mob, ServerLevel level) {
        Averages current = WORLD_AVERAGES.getOrDefault(level.dimension(), Averages.EMPTY);
        // Clear vanilla random equipment so it cannot bypass the progression cap.
        for (EquipmentSlot slot : new EquipmentSlot[]{EquipmentSlot.MAINHAND, EquipmentSlot.OFFHAND,
                EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET}) {
            mob.setItemSlot(slot, ItemStack.EMPTY);
        }
        Item weapon = chooseWeapon(level, current.weapon * 0.75D);
        if (weapon != null) mob.setItemSlot(EquipmentSlot.MAINHAND, new ItemStack(weapon));

        for (int slot = 0; slot < 4; slot++) {
            Item armor = chooseArmor(level, slot, current.armor[slot] * 0.75D);
            if (armor != null) {
                EquipmentSlot equipmentSlot = switch (slot) {
                    case 0 -> EquipmentSlot.HEAD;
                    case 1 -> EquipmentSlot.CHEST;
                    case 2 -> EquipmentSlot.LEGS;
                    default -> EquipmentSlot.FEET;
                };
                mob.setItemSlot(equipmentSlot, new ItemStack(armor));
            }
        }

        Item usable = chooseUsable(level, current.usable * 0.75D);
        if (usable != null) mob.setItemSlot(EquipmentSlot.OFFHAND, new ItemStack(usable));
        applyMobSpawnHealth(mob);
        disableEquipmentDrops(mob);
    }

    private static void applyMobSpawnHealth(Mob mob) {
        SkyblockStats stats = applyMobAccessoryStats(mob, ModArmorItems.getSkyblockStats(mob));
        var maxHealth = mob.getAttribute(Attributes.MAX_HEALTH);
        if (maxHealth == null) return;
        double armorHealthScale = Math.max(0.1D,
                stats.health() / (double) SkyblockStats.BASE.health());
        // Enemy durability follows the live average weapon tier as well as its
        // equipped armor. This prevents late-game weapons from one-tapping
        // ordinary-health mobs while keeping early-game mobs close to vanilla.
        Averages worldAverages = mob.level() instanceof ServerLevel world
                ? WORLD_AVERAGES.getOrDefault(world.dimension(), Averages.EMPTY) : Averages.EMPTY;
        double weaponProgressionScale = Math.max(1.0D,
                Math.min(50.0D, worldAverages.weapon * 2.0D));
        double scaledHealth = maxHealth.getBaseValue() * armorHealthScale * weaponProgressionScale;
        // Base enemy durability on the average player's damage in this world,
        // rather than the strongest helper's damage. This keeps mobs approachable
        // for less-geared players in co-op while retaining some challenge.
        // Account for enemy armor and the player-vs-managed-enemy damage modifier.
        double effectiveDefense = stats.defense() * 20.0D;
        double enemyReduction = Math.min(0.60D,
                effectiveDefense / (effectiveDefense + 30333.3333333333D));
        // Size enemies against the crit players actually deal after enemy
        // armor and the existing 10% player-to-managed-enemy damage tuning.
        double worldAverageDamage = mob.level() instanceof ServerLevel world
                ? WORLD_AVERAGE_DAMAGE.getOrDefault(world.dimension(), 0.0D) : 0.0D;
        double expectedAppliedDamage = worldAverageDamage * (1.0D - enemyReduction) * 0.90D;
        // Target roughly 70% of one average applied hit: a strong player can
        // still help clear mobs quickly, without their personal damage scaling
        // every mob to an extreme number of hits for everyone else.
        double criticalHealthFloor = Math.ceil(expectedAppliedDamage * 0.70D) + 1.0D;
        // Use the world-average damage benchmark when available. Retain the
        // capped armor/weapon progression fallback for worlds without players.
        double finalHealth = worldAverageDamage > 0.0D
                ? Math.max(1.0D, criticalHealthFloor)
                : Math.min(2_000_000.0D, scaledHealth);
        setExtendedMobMaxHealth(mob, finalHealth);
        // Keep the vanilla attribute valid, but use LivingEntity's normal Health
        // value with the extended getMaxHealth override for the real maximum.
        maxHealth.setBaseValue(Math.max(1.0D, Math.min(1024.0D, finalHealth)));
        mob.setHealth((float) mob.getMaxHealth());
    }

    /**
     * Last-resort safety for mobs that spawned before the strongest-player scan
     * updated, or whose real hit contains a bonus not represented by the preview.
     * Raise maximum health above the actual rolled critical hit before defense
     * is applied and before vanilla can subtract health.
     */
    public static void ensureMobHealthAboveCriticalHit(Mob mob, float criticalDamage) {
        if (!isManagedMob(mob) || criticalDamage <= 0.0F) return;
        var maxHealth = mob.getAttribute(Attributes.MAX_HEALTH);
        if (maxHealth == null) return;

        double oldMaximum = mob.getMaxHealth();
        double requiredMaximum = Math.min((double) Float.MAX_VALUE / 4.0D,
                Math.ceil(criticalDamage * 1.05D) + 1.0D);
        if (requiredMaximum <= oldMaximum) return;

        float oldHealth = mob.getHealth();
        setExtendedMobMaxHealth(mob, requiredMaximum);
        maxHealth.setBaseValue(Math.max(1.0D, Math.min(1024.0D, requiredMaximum)));
        double newMaximum = mob.getMaxHealth();
        // Preserve missing health rather than healing a mob when its cap rises.
        mob.setHealth((float) Math.min(newMaximum,
                oldHealth + Math.max(0.0D, newMaximum - oldMaximum)));
    }

    public static double getExtendedMobMaxHealth(Mob mob) {
        if (mob == null || !isManagedMob(mob)) return 0.0D;
        return EXTENDED_MOB_MAX_HEALTH.getOrDefault(mob.getUUID(), 0.0D);
    }

    private static void setExtendedMobMaxHealth(Mob mob, double maximum) {
        if (mob == null || !isManagedMob(mob) || !Double.isFinite(maximum) || maximum <= 0.0D) return;
        EXTENDED_MOB_MAX_HEALTH.put(mob.getUUID(),
                Math.min((double) Float.MAX_VALUE / 4.0D, maximum));
    }

    public static void saveExtendedMobHealth(LivingEntity entity,
            net.minecraft.world.level.storage.ValueOutput output) {
        if (!(entity instanceof Mob mob) || !isManagedMob(mob)) return;
        double maximum = getExtendedMobMaxHealth(mob);
        if (maximum > 0.0D) output.putDouble("hypixel_extended_max_health", maximum);
    }

    public static void loadExtendedMobHealth(LivingEntity entity,
            net.minecraft.world.level.storage.ValueInput input) {
        if (!(entity instanceof Mob mob) || !isManagedMob(mob)) return;
        double maximum = input.getDoubleOr("hypixel_extended_max_health", 0.0D);
        if (maximum > 0.0D && Double.isFinite(maximum)) {
            setExtendedMobMaxHealth(mob, maximum);
        }
    }

    private static double calculateAveragePlayerDamage(ServerLevel world) {
        double total = 0.0D;
        int count = 0;
        for (ServerPlayer player : world.getServer().getPlayerList().getPlayers()) {
            if (player.level() != world) continue;
            SkyblockPlayerState state = SkyblockPlayerState.get(player);
            SkyblockStats stats = state.applyCategoryBonuses(
                    VanillaWeaponStats.applyHeldWeapon(
                            ModArmorItems.getSkyblockStats(player), player.getMainHandItem()));
            stats = AccessoryBag.applyAdminRing(player, stats);
            stats = AccessoryBag.applyGemstoneAccessories(player, stats);
            stats = SkyblockLevelBonuses.apply(stats, state.level());
            stats = VengenceHandler.applyActiveBuff(player, stats);
            stats = state.applyPetStatBonuses(stats);

            // Use each player's expected maximum melee hit, but average the
            // result across this world. A geared helper should not make every
            // mob as durable as their own weapon would require.
            double damage = stats.calculateWeaponDamage(stats.critChance() > 0)
                    * state.activePet().damageMultiplier()
                    * AccessoryBag.damageBonusMultiplier(player);
            if (Double.isFinite(damage) && damage > 0.0D) {
                total += damage;
                count++;
            }
        }
        return count == 0 ? 0.0D : total / count;
    }

    private static void disableEquipmentDrops(Mob mob) {
        mob.setCanPickUpLoot(false);
        for (EquipmentSlot slot : new EquipmentSlot[]{EquipmentSlot.MAINHAND, EquipmentSlot.OFFHAND,
                EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET}) {
            mob.setDropChance(slot, 0.0F);
        }
    }

    private static Item chooseWeapon(ServerLevel level, double maximum) {
        List<Item> choices = new ArrayList<>();
        // Netherite sword/trident are the highest vanilla tier (2 AWP).
        // Once players reach that average, enemies must use custom weapons.
        if (maximum < 2.0D) {
            for (Item item : vanillaWeapons()) {
                double points = weaponPoints(new ItemStack(item));
                if (points > 0.0D && points <= maximum) choices.add(item);
            }
        }
        for (Item item : BuiltInRegistries.ITEM) {
            Identifier id = BuiltInRegistries.ITEM.getKey(item);
            if (id != null && id.getNamespace().equals("hypixel")) {
                double points = weaponPoints(new ItemStack(item));
                if (points > 0.0D && points <= maximum) choices.add(item);
            }
        }
        return choices.isEmpty() ? null : choices.get(level.getRandom().nextInt(choices.size()));
    }

    private static Item chooseArmor(ServerLevel level, int slot, double maximum) {
        List<Item> choices = new ArrayList<>();
        // Netherite armor is 10 AAP in every slot. At that average and above,
        // only registered custom armor is eligible to spawn.
        if (maximum < 10.0D) {
            for (Item item : vanillaArmor(slot)) {
                if (armorPoints(new ItemStack(item)) <= maximum) choices.add(item);
            }
        }
        for (Item item : ModArmorItems.all().values()) {
            ItemStack stack = new ItemStack(item);
            if (armorSlotIndex(stack) == slot && armorPoints(stack) > 0 && armorPoints(stack) <= maximum) {
                choices.add(item);
            }
        }
        return choices.isEmpty() ? null : choices.get(level.getRandom().nextInt(choices.size()));
    }

    private static Item chooseUsable(ServerLevel level, double maximum) {
        List<Item> choices = new ArrayList<>();
        for (Item item : BuiltInRegistries.ITEM) {
            ItemStack stack = new ItemStack(item);
            if (!AccessoryBag.isAccessory(stack) && !USABLE_POINTS.containsKey(itemPath(item))) continue;
            int points = USABLE_POINTS.getOrDefault(itemPath(item), 1);
            if (points <= maximum) choices.add(item);
        }
        return choices.isEmpty() ? null : choices.get(level.getRandom().nextInt(choices.size()));
    }

    private static List<Item> vanillaWeapons() {
        return List.of(Items.WOODEN_SWORD, Items.STONE_SWORD, Items.IRON_SWORD, Items.GOLDEN_SWORD,
                Items.DIAMOND_SWORD, Items.NETHERITE_SWORD, Items.WOODEN_AXE, Items.STONE_AXE,
                Items.IRON_AXE, Items.GOLDEN_AXE, Items.DIAMOND_AXE, Items.NETHERITE_AXE,
                Items.COPPER_SWORD, Items.COPPER_AXE, Items.BOW, Items.CROSSBOW, Items.TRIDENT);
    }

    private static List<Item> customWeapons() {
        return List.of(ModItems.AOTE, DatapackItems.AOTV, DatapackItems.AOTD,
                DatapackItems.ASTRAEA, DatapackItems.HYPERION, DatapackItems.VOIDSPLIT_KATANA,
                DatapackItems.SOUL_BLADE, DatapackItems.NECRONS_SCYTHE, DatapackItems.ATOMSPLIT_KATANA,
                DatapackItems.LIVID_DAGGER, DatapackItems.DARK_CLAYMORE, DatapackItems.HALBERD_OF_THE_SHREDDED,
                DatapackItems.HUNTER_KNIFE, DatapackItems.RAIDER_AXE, DatapackItems.VENGENCE,
                DatapackItems.ZOMBIE_SWORD, DatapackItems.ORNATE_ZOMBIE_SWORD,
                DatapackItems.EMBELLISHED_ZOMBIE_SWORD);
    }

    private static List<Item> vanillaArmor(int slot) {
        return switch (slot) {
            case 0 -> List.of(Items.LEATHER_HELMET, Items.GOLDEN_HELMET, Items.CHAINMAIL_HELMET,
                    Items.COPPER_HELMET, Items.IRON_HELMET, Items.DIAMOND_HELMET, Items.NETHERITE_HELMET);
            case 1 -> List.of(Items.LEATHER_CHESTPLATE, Items.GOLDEN_CHESTPLATE, Items.CHAINMAIL_CHESTPLATE,
                    Items.COPPER_CHESTPLATE, Items.IRON_CHESTPLATE, Items.DIAMOND_CHESTPLATE, Items.NETHERITE_CHESTPLATE);
            case 2 -> List.of(Items.LEATHER_LEGGINGS, Items.GOLDEN_LEGGINGS, Items.CHAINMAIL_LEGGINGS,
                    Items.COPPER_LEGGINGS, Items.IRON_LEGGINGS, Items.DIAMOND_LEGGINGS, Items.NETHERITE_LEGGINGS);
            default -> List.of(Items.LEATHER_BOOTS, Items.GOLDEN_BOOTS, Items.CHAINMAIL_BOOTS,
                    Items.COPPER_BOOTS, Items.IRON_BOOTS, Items.DIAMOND_BOOTS, Items.NETHERITE_BOOTS);
        };
    }

    private static List<Item> usableItems() {
        return List.of(DatapackItems.ZOMBIE_RING, DatapackItems.DEVOUR_RING,
                DatapackItems.ZOMBIE_ARTIFACT, DatapackItems.REAPER_ORB,
                DatapackItems.SPIDER_RING, DatapackItems.TARANTULA_TALISMAN,
                DatapackItems.SPIDER_ARTIFACT, DatapackItems.RED_CLAW_TALISMAN,
                DatapackItems.RED_CLAW_RING, DatapackItems.RED_CLAW_ARTIFACT,
                DatapackItems.HUNTER_TALISMAN, DatapackItems.HUNTER_RING,
                DatapackItems.MANA_AMPLIFIER, DatapackItems.SPEED_TALISMAN,
                DatapackItems.ADMIN_RING, GemstoneAccessoryItems.RUBY_MASK,
                GemstoneAccessoryItems.AMETHYST_MASK, GemstoneAccessoryItems.AMBER_MASK,
                GemstoneAccessoryItems.TOPAZ_MASK, GemstoneAccessoryItems.SAPPHIRE_MASK,
                GemstoneAccessoryItems.JADE_MASK, GemstoneAccessoryItems.OPAL_MASK,
                GemstoneAccessoryItems.JASPER_MASK, GemstoneAccessoryItems.NATURE_GEM,
                GemstoneAccessoryItems.GEM_TANK);
    }

    public static boolean isEligibleMob(Mob mob) {
        if (mob == null || mob.level().isClientSide()) return false;
        // Livid is a scripted boss encounter, not a normal progression-managed mob.
        if (LividEncounter.isLivid(mob)) return false;
        if (mob.getType().getCategory() != MobCategory.MONSTER) return false;
        if (mob instanceof WitherBoss || mob instanceof EnderDragon || mob instanceof Warden
                || NecronGuardHandler.isNecronGuard(mob)) return false;
        if (HolyWarHandler.isHolyEnemy(mob)) return false;
        String className = mob.getClass().getName();
        if (className.contains(".entity.voidridden.")) return false;
        Identifier typeId = BuiltInRegistries.ENTITY_TYPE.getKey(mob.getType());
        return typeId == null || !typeId.getPath().startsWith("voidridden_");
    }

    public static boolean isManagedMob(Mob mob) {
        return isEligibleMob(mob);
    }

    /** Called from LivingEntity.tick; all behavior remains server-side. */
    public static void tickMob(LivingEntity entity) {
        if (!(entity instanceof Mob mob) || !isEligibleMob(mob) || !(mob.level() instanceof ServerLevel level)) return;
        if (mob.hurtTime > 0) NecronGuardHandler.onMobHit(mob);
        updateMobHealthbar(mob);
        boolean roaring = hasFullArmorSet(mob, "roaring");
        if (roaring) tickRoaringTrail(mob, level);
        else {
            ROARING_LAST_POSITIONS.remove(mob.getUUID());
            ROARING_TRAILS.remove(mob.getUUID());
        }
        if (mob.tickCount % 20 == 0 && (roaring || hasFullArmorSet(mob, "dash")
                || itemPath(mob.getOffhandItem()).equals("speed_talisman"))) {
            mob.addEffect(new MobEffectInstance(MobEffects.SPEED, 30, 0, true, false));
        }
        if (mob.tickCount % 5 != 0) return;
        dodgeIncoming(mob, level);
        repositionForCombat(mob);
        useHeldAbility(mob, level);
    }

    /** Displays a compact live health bar in the mob's vanilla overhead nameplate. */
    private static void updateMobHealthbar(Mob mob) {
        long now = mob.level().getGameTime();
        if (now - LAST_HEALTHBAR_UPDATE.getOrDefault(mob.getUUID(), Long.MIN_VALUE / 2) < 5L) return;
        LAST_HEALTHBAR_UPDATE.put(mob.getUUID(), now);
        double maximum = Math.max(1.0D, mob.getMaxHealth());
        double current = Math.max(0.0D, Math.min(maximum, mob.getHealth()));
        int filled = (int) Math.ceil((current / maximum) * 10.0D);
        String bar = "§c" + "▰".repeat(Math.max(0, Math.min(10, filled)))
                + "§7" + "▱".repeat(Math.max(0, 10 - filled));
        String health = String.format(java.util.Locale.ROOT, "%.0f/%.0f", current, maximum);
        mob.setCustomName(net.minecraft.network.chat.Component.literal(bar + " §f" + health));
        mob.setCustomNameVisible(true);
    }

    /** Repositions rather than blindly charging into the target. */
    private static void repositionForCombat(Mob mob) {
        LivingEntity target = mob.getTarget();
        if (target == null || !target.isAlive() || mob.tickCount % 20 != 0) return;
        double distanceSq = mob.distanceToSqr(target);
        Vec3 away = mob.position().subtract(target.position());
        if (away.lengthSqr() < 1.0E-4D) return;
        away = away.normalize();
        boolean ranged = mob.getMainHandItem().is(Items.BOW) || mob.getMainHandItem().is(Items.CROSSBOW);
        if (ranged && distanceSq < 64.0D) {
            Vec3 destination = mob.position().add(away.scale(4.0D));
            mob.getNavigation().moveTo(destination.x, destination.y, destination.z, 1.15D);
        } else if (!ranged && mob.getHealth() < mob.getMaxHealth() * 0.30F && distanceSq < 36.0D) {
            Vec3 destination = mob.position().add(away.scale(3.0D));
            mob.getNavigation().moveTo(destination.x, destination.y, destination.z, 1.25D);
        } else if (!ranged && distanceSq > 25.0D && distanceSq < 144.0D) {
            Vec3 side = new Vec3(-away.z, 0.0D, away.x).scale(mob.getRandom().nextBoolean() ? 2.0D : -2.0D);
            Vec3 destination = target.position().add(side);
            mob.getNavigation().moveTo(destination.x, destination.y, destination.z, 1.1D);
        }
    }

    /** Enemy OZS/EZS group heals intentionally affect nearby non-player mobs only. */
    private static void healNearbyNonPlayerMobs(Mob healer, ServerLevel level, double fraction, double radius) {
        AABB area = healer.getBoundingBox().inflate(radius);
        for (LivingEntity ally : level.getEntitiesOfClass(LivingEntity.class, area,
                candidate -> candidate != healer && !(candidate instanceof Player)
                        && candidate instanceof Mob && candidate.isAlive()
                        && candidate.distanceToSqr(healer) <= radius * radius)) {
            ally.heal((float) (ally.getMaxHealth() * fraction));
        }
    }

    private static void dodgeIncoming(Mob mob, ServerLevel level) {
        long now = level.getGameTime();
        if (now - LAST_DODGE.getOrDefault(mob.getUUID(), -1000L) < 8L) return;

        // Only make a predictive sidestep for a projectile that is actually
        // on a collision course. Avoid random footwork and repeated melee feints.
        for (Projectile projectile : level.getEntitiesOfClass(Projectile.class,
                mob.getBoundingBox().inflate(9.0D),
                p -> p.isAlive() && p.getOwner() != mob)) {
            Vec3 velocity = projectile.getDeltaMovement();
            double speedSq = velocity.lengthSqr();
            if (speedSq < 0.04D) continue;
            Vec3 center = mob.position().add(0.0D, mob.getBbHeight() * 0.5D, 0.0D);
            double time = center.subtract(projectile.position()).dot(velocity) / speedSq;
            if (time <= 0.0D || time > 7.0D) continue;
            Vec3 closest = projectile.position().add(velocity.scale(time));
            if (closest.distanceToSqr(center) > 2.25D) continue;
            if (mob.getRandom().nextInt(4) != 0) return;
            Vec3 side = new Vec3(-velocity.z, 0.0D, velocity.x);
            if (side.lengthSqr() < 1.0E-5D) return;
            if (mob.getRandom().nextBoolean()) side = side.scale(-1.0D);
            performCombatDodge(mob, side.normalize(), 2.8D);
            LAST_DODGE.put(mob.getUUID(), now);
            return;
        }
    }

    /**
     * Last-chance dodge called at the very start of hurtServer. Returning true
     * means the hit is fully evaded and the damage mixin/vanilla damage path
     * must be cancelled. It has its own cooldown so proactive movement dodges
     * never consume the guaranteed hit-cancel attempt.
     */
    public static boolean tryDodgeIncomingDamage(Mob mob, DamageSource source) {
        if (mob == null || source == null || !isEligibleMob(mob)
                || !(mob.level() instanceof ServerLevel level)) return false;
        net.minecraft.world.entity.Entity attacker = source.getEntity();
        if (attacker == null || attacker == mob) return false;
        long now = level.getGameTime();
        if (now - LAST_DAMAGE_DODGE.getOrDefault(mob.getUUID(), -1000L) < 8L) return false;

        Vec3 direction;
        double distance;
        if (source.getDirectEntity() instanceof Projectile projectile) {
            if (mob.getRandom().nextInt(4) != 0) return false;
            Vec3 velocity = projectile.getDeltaMovement();
            direction = new Vec3(-velocity.z, 0.0D, velocity.x);
            if (direction.lengthSqr() < 1.0E-5D) {
                Vec3 away = mob.position().subtract(projectile.position());
                direction = new Vec3(away.x, 0.0D, away.z);
            }
            distance = 3.0D;
        } else if (source.getDirectEntity() == attacker) {
            // Melee hits have the same 25% trigger chance as the combat AI's
            // close-range sidestep, but a successful trigger cancels this hit.
            if (mob.getRandom().nextInt(4) != 0) return false;
            Vec3 away = mob.position().subtract(attacker.position());
            direction = new Vec3(-away.z, 0.0D, away.x);
            distance = 2.6D;
        } else {
            return false;
        }

        if (direction.lengthSqr() < 1.0E-5D) {
            Vec3 away = mob.position().subtract(attacker.position());
            direction = new Vec3(away.x, 0.0D, away.z);
        }
        if (direction.lengthSqr() < 1.0E-5D) return false;
        if (mob.getRandom().nextBoolean()) direction = direction.scale(-1.0D);
        performCombatDodge(mob, direction.normalize(), distance);
        LAST_DAMAGE_DODGE.put(mob.getUUID(), now);
        return true;
    }

    /** Uses navigation as well as an impulse so the mob's normal AI cannot immediately cancel its sidestep. */
    private static void performCombatDodge(Mob mob, Vec3 direction, double distance) {
        Vec3 destination = mob.position().add(direction.scale(distance));
        if (mob.level() instanceof ServerLevel level
                && level.noCollision(mob, mob.getBoundingBox().move(destination.subtract(mob.position())))) {
            mob.getNavigation().moveTo(destination.x, destination.y, destination.z, 2.0D);
        }
        Vec3 current = mob.getDeltaMovement();
        mob.setDeltaMovement(current.add(direction.scale(0.48D))
                .add(0.0D, mob.onGround() ? 0.28D : 0.08D, 0.0D));
        mob.fallDistance = 0.0F;
    }

    private static void useHeldAbility(Mob mob, ServerLevel level) {
        ItemStack held = mob.getMainHandItem();
        String id = itemPath(held);
        if (id.isEmpty()) return;
        long now = level.getGameTime();
        if (now < NEXT_ABILITY.getOrDefault(mob.getUUID(), 0L)) return;
        LivingEntity target = mob.getTarget();
        if (target == null || !target.isAlive()) return;
        double distanceSq = mob.distanceToSqr(target);

        switch (id) {
            case "zombie_sword" -> {
                if (mob.getHealth() < mob.getMaxHealth() * 0.72F) {
                    mob.heal(mob.getMaxHealth() * 0.05F);
                    NEXT_ABILITY.put(mob.getUUID(), now + 20L);
                }
            }
            case "ornate_zombie_sword" -> {
                if (mob.getHealth() < mob.getMaxHealth() * 0.78F) {
                    mob.heal(mob.getMaxHealth() * 0.15F);
                    healNearbyNonPlayerMobs(mob, level, 0.02D, 2.0D);
                    NEXT_ABILITY.put(mob.getUUID(), now + 40L);
                }
            }
            case "embellished_zombie_sword" -> {
                if (mob.getHealth() < mob.getMaxHealth() * 0.82F) {
                    mob.heal(mob.getMaxHealth() * 0.25F);
                    healNearbyNonPlayerMobs(mob, level, 0.06D, 2.5D);
                    NEXT_ABILITY.put(mob.getUUID(), now + 100L);
                }
            }
            case "aote", "aotv" -> {
                if (distanceSq > 16.0D && distanceSq < 225.0D) {
                    Vec3 direction = target.position().subtract(mob.position()).normalize();
                    double travel = id.equals("aotv") ? 7.0D : 5.0D;
                    Vec3 destination = mob.position().add(direction.scale(Math.min(travel, Math.sqrt(distanceSq) - 2.0D)));
                    if (level.noCollision(mob, mob.getBoundingBox().move(destination.subtract(mob.position())))) {
                        mob.teleportTo(destination.x, destination.y, destination.z);
                        mob.fallDistance = 0.0F;
                        NEXT_ABILITY.put(mob.getUUID(), now + (id.equals("aotv") ? 30L : 40L));
                    }
                }
            }
            case "hyperion" -> {
                if (distanceSq <= 25.0D) {
                    DamageSource source = level.damageSources().mobAttack(mob);
                    float damage = (float) Math.max(20.0D, VanillaWeaponStats.get(held).damage() * 0.15D);
                    for (LivingEntity nearby : level.getEntitiesOfClass(LivingEntity.class,
                            mob.getBoundingBox().inflate(5.0D), e -> e != mob && e.isAlive()
                                    && (e instanceof net.minecraft.world.entity.player.Player || e == target))) {
                        nearby.hurtServer(level, source, damage);
                    }
                    NEXT_ABILITY.put(mob.getUUID(), now + 100L);
                }
            }
            case "aotd" -> {
                if (distanceSq <= 144.0D && mob.hasLineOfSight(target)) {
                    DamageSource source = level.damageSources().mobAttack(mob);
                    Vec3 origin = mob.position().add(0.0D, mob.getBbHeight() * 0.55D, 0.0D);
                    Vec3 direction = target.position().add(0.0D, target.getBbHeight() * 0.5D, 0.0D)
                            .subtract(origin).normalize();
                    java.util.Set<UUID> hit = new java.util.HashSet<>();
                    for (int step = 1; step <= 5; step++) {
                        Vec3 sample = origin.add(direction.scale(step));
                        for (LivingEntity victim : level.getEntitiesOfClass(LivingEntity.class,
                                new AABB(sample, sample).inflate(0.85D),
                                e -> e != mob && e.isAlive() && e instanceof net.minecraft.world.entity.player.Player)) {
                            if (!hit.add(victim.getUUID())) continue;
                            victim.hurtServer(level, source, 100.0F);
                            victim.setRemainingFireTicks(Math.max(victim.getRemainingFireTicks(), 60));
                        }
                    }
                    NEXT_ABILITY.put(mob.getUUID(), now + 12L);
                }
            }
            case "astraea" -> {
                if (mob.getHealth() < mob.getMaxHealth() * 0.60F) {
                    mob.addEffect(new MobEffectInstance(MobEffects.RESISTANCE, 200, 1));
                    mob.addEffect(new MobEffectInstance(MobEffects.ABSORPTION, 200, 3));
                    NEXT_ABILITY.put(mob.getUUID(), now + 200L);
                }
            }
            case "livid_dagger" -> {
                if (distanceSq <= 49.0D) {
                    Vec3 toAttacker = mob.position().subtract(target.position()).normalize();
                    if (target.getLookAngle().dot(toAttacker) < -0.25D) {
                        target.hurtServer(level, level.damageSources().mobAttack(mob),
                                (float) Math.max(1.0D, VanillaWeaponStats.get(held).damage() * 0.35D));
                        NEXT_ABILITY.put(mob.getUUID(), now + 20L);
                    }
                }
            }
            case "atomsplit_katana" -> {
                if (distanceSq <= 36.0D && mob.hasLineOfSight(target)) {
                    String targetType = BuiltInRegistries.ENTITY_TYPE.getKey(target.getType()).getPath();
                    if (targetType.contains("wither") || targetType.equals("zombie")
                            || targetType.equals("skeleton") || targetType.equals("zombified_piglin")) {
                        target.hurtServer(level, level.damageSources().mobAttack(mob),
                                (float) Math.max(10.0D, VanillaWeaponStats.get(held).damage() * 0.25D));
                        NEXT_ABILITY.put(mob.getUUID(), now + 30L);
                    }
                }
            }
            case "halberd_of_the_shredded" -> {
                if (distanceSq <= 16.0D) {
                    DamageSource source = level.damageSources().mobAttack(mob);
                    for (LivingEntity nearby : level.getEntitiesOfClass(LivingEntity.class,
                            mob.getBoundingBox().inflate(3.0D), e -> e != mob && e.isAlive()
                                    && (e instanceof net.minecraft.world.entity.player.Player || e == target))) {
                        if (nearby != target) nearby.hurtServer(level, source,
                                Math.max(1.0F, mobMeleeDamage(mob) * 0.35F));
                    }
                    NEXT_ABILITY.put(mob.getUUID(), now + 25L);
                }
            }
            case "voidsplit_katana" -> {
                if (distanceSq > 9.0D && distanceSq < 100.0D && mob.hasLineOfSight(target)) {
                    Vec3 behind = target.position().subtract(target.getLookAngle().scale(1.5D));
                    if (level.noCollision(mob, mob.getBoundingBox().move(behind.subtract(mob.position())))) {
                        mob.teleportTo(behind.x, behind.y, behind.z);
                        mob.fallDistance = 0.0F;
                        target.hurtServer(level, level.damageSources().mobAttack(mob),
                                (float) Math.max(10.0D, VanillaWeaponStats.get(held).damage() * 0.20D));
                        NEXT_ABILITY.put(mob.getUUID(), now + 50L);
                    }
                }
            }
            case "necrons_scythe" -> {
                if (distanceSq <= 49.0D && !(target instanceof WitherBoss)
                        && !HolyWarHandler.isHolyEnemy(target)) {
                    float damage = SkyblockAbilityHandler.necronScytheDamage(target);
                    if (damage > 0.0F) {
                        SkyblockAbilityHandler.applyScytheTrueDamage(level, target,
                                level.damageSources().mobAttack(mob), damage);
                        int uses = SCYTHE_USES.merge(mob.getUUID(), 1, Integer::sum);
                        if (uses >= 50) {
                            SCYTHE_USES.put(mob.getUUID(), 0);
                            SkyblockAbilityHandler.fireNecronScytheSpecial(mob, level);
                        }
                        NEXT_ABILITY.put(mob.getUUID(), now + 5L);
                    }
                }
            }
            case "soul_blade" -> {
                if (distanceSq <= 100.0D && mob.hasLineOfSight(target)
                        && !(target instanceof WitherBoss || target instanceof EnderDragon || target instanceof Warden)
                        && !MaxorEncounter.isMaxor(target) && !StormEncounter.isStorm(target)
                        && !GoldorEncounter.isGoldor(target) && !NecronEncounter.isNecron(target)
                        && !HolyWarHandler.isHolyEnemy(target)) {
                    double maximumHealth = target instanceof ServerPlayer player
                            ? SkyblockPlayerState.get(player).maximumHealth() : target.getMaxHealth();
                    int digits = Long.toString(Math.max(1L, (long) Math.ceil(maximumHealth))).length();
                    double percentage = Math.max(0.0025D, 0.035D / Math.max(3, digits));
                    float damage = (float) (maximumHealth * percentage);
                    if (target instanceof ServerPlayer player) {
                        SkyblockPlayerState state = SkyblockPlayerState.get(player);
                        state.markCombat();
                        if (state.applyTrueDamage(damage)) {
                            player.setHealth(0.0F);
                            player.die(level.damageSources().mobAttack(mob));
                        }
                    } else {
                        target.setHealth(Math.max(0.0F, target.getHealth() - damage));
                        if (target.getHealth() <= 0.0F) target.die(level.damageSources().mobAttack(mob));
                    }
                    NEXT_ABILITY.put(mob.getUUID(), now + 5L);
                }
            }
            default -> { }
        }

    }

    private static void tickRoaringTrail(Mob mob, ServerLevel level) {
        long now = level.getGameTime();
        UUID id = mob.getUUID();
        Vec3 current = mob.position();
        Vec3 previous = ROARING_LAST_POSITIONS.put(id, current);
        List<TrailSegment> trail = ROARING_TRAILS.computeIfAbsent(id, ignored -> new ArrayList<>());
        trail.removeIf(segment -> segment.expiresAt <= now);
        if (previous != null && previous.distanceToSqr(current) >= 0.0025D) {
            trail.add(new TrailSegment(new AABB(previous, current).inflate(0.35D, 0.15D, 0.35D), now + 30L));
        }
        if (trail.isEmpty()) return;
        java.util.Set<UUID> damaged = new java.util.HashSet<>();
        for (TrailSegment segment : trail) {
            for (ServerPlayer victim : level.getEntitiesOfClass(ServerPlayer.class, segment.bounds,
                    player -> player.isAlive() && damaged.add(player.getUUID()))) {
                SkyblockPlayerState state = SkyblockPlayerState.get(victim);
                int maximumHealth = state.maximumHealth();
                if (maximumHealth <= 0) continue;
                boolean killed = state.applyTrueDamage(Math.max(0.1F, maximumHealth * 0.001F));
                state.markCombat();
                if (killed) victim.die(level.damageSources().mobAttack(mob));
            }
        }
    }

    public static float applyMobArmorDefense(Mob mob, float damage, DamageSource source) {
        if (!isEligibleMob(mob) || damage <= 0.0F) return damage;
        SkyblockStats stats = applyMobAccessoryStats(mob, ModArmorItems.getSkyblockStats(mob));
        // Mob armor stats are intentionally amplified: unlike players, mobs do
        // not receive the player's level/category/accessory defense progression.
        // A full Necron set (450 Defense) therefore behaves like roughly 13.5k
        // effective Defense, rather than barely changing incoming damage.
        double effectiveDefense = stats.defense() * 30.0D;
        double reduction = Math.min(0.60D,
                effectiveDefense / (effectiveDefense + 30333.3333333333D));
        double adjusted = Math.max(0.0D, damage) * (1.0D - reduction);
        String accessory = itemPath(mob.getOffhandItem());
        if (source.getEntity() instanceof LivingEntity attacker) {
            String attackerType = BuiltInRegistries.ENTITY_TYPE.getKey(attacker.getType()).getPath();
            boolean undead = List.of("zombie", "husk", "drowned", "skeleton", "stray",
                    "wither_skeleton", "zombie_villager", "zombified_piglin", "wither").contains(attackerType);
            boolean arthropod = List.of("spider", "cave_spider", "bee", "silverfish", "endermite").contains(attackerType);
            if (undead && accessory.equals("zombie_artifact")) adjusted *= 0.85D;
            else if (undead && accessory.equals("zombie_ring")) adjusted *= 0.90D;
            if (arthropod && accessory.equals("spider_artifact")) adjusted *= 0.85D;
            else if (arthropod && accessory.equals("spider_ring")) adjusted *= 0.90D;
        }
        return (float) Math.max(0.0D, adjusted);
    }

    public static boolean hasFullArmorSet(LivingEntity entity, String setId) {
        return hasPiece(entity, EquipmentSlot.HEAD, setId + "_helmet")
                && hasPiece(entity, EquipmentSlot.CHEST, setId + "_chestplate")
                && hasPiece(entity, EquipmentSlot.LEGS, setId + "_leggings")
                && hasPiece(entity, EquipmentSlot.FEET, setId + "_boots");
    }

    private static boolean hasPiece(LivingEntity entity, EquipmentSlot slot, String expected) {
        ItemStack stack = entity.getItemBySlot(slot);
        if (stack.isEmpty()) return false;
        String path = itemPath(stack);
        return path.equals(expected) || path.startsWith(expected + "_");
    }

    public static float mobMeleeDamage(Mob attacker) {
        ItemStack held = attacker.getMainHandItem();
        if (held.isEmpty() || VanillaWeaponStats.get(held).damage() <= 0) return 0.0F;
        SkyblockStats stats = VanillaWeaponStats.applyHeldWeapon(
                ModArmorItems.getSkyblockStats(attacker), held);
        stats = applyMobAccessoryStats(attacker, stats);
        double damage = stats.calculateWeaponDamage(false);
        int critChance = Math.min(100, stats.critChance());
        if (critChance > 0 && attacker.getRandom().nextInt(100) < critChance) {
            damage *= stats.criticalMultiplier();
        }
        Bloodlust bloodlust = BLOODLUST.get(attacker.getUUID());
        if (bloodlust != null) {
            if (attacker.level().getGameTime() >= bloodlust.expiresAt) BLOODLUST.remove(attacker.getUUID());
            else damage *= Math.pow(1.05D, bloodlust.stacks);
        }
        if (itemPath(attacker.getOffhandItem()).startsWith("red_claw")) {
            if (attacker.getRandom().nextInt(100) < 15) damage *= 1.5D;
        }
        if (itemPath(attacker.getOffhandItem()).equals("tarantula_talisman")) {
            int hits = TARANTULA_HITS.merge(attacker.getUUID(), 1, Integer::sum);
            if (hits >= 10) {
                TARANTULA_HITS.put(attacker.getUUID(), 0);
                damage *= 1.10D;
            }
        }
        return (float) Math.max(1.0D, Math.min(Float.MAX_VALUE, damage * 0.75D));
    }

    private static String itemPath(Item item) {
        Identifier id = BuiltInRegistries.ITEM.getKey(item);
        return id == null ? "" : id.getPath();
    }

    private static List<Item> vanillaArmor(int slot, boolean ignored) {
        return vanillaArmor(slot);
    }

    private static SkyblockStats applyMobAccessoryStats(Mob mob, SkyblockStats base) {
        String accessory = itemPath(mob.getOffhandItem());
        double health = 1.0D, defense = 1.0D, strength = 1.0D;
        double critChance = 1.0D, critDamage = 1.0D, intelligence = 1.0D;
        if (accessory.equals("admin_ring")) {
            return new SkyblockStats(base.health() * 5, base.defense() * 5, base.strength() * 5,
                    base.armorStrength() * 5, base.weaponStrength() * 5, base.critChance() * 5,
                    base.critDamage() * 5, base.intelligence() * 5, base.manaMaximum() * 5,
                    base.manaRegeneration() * 5, base.weaponDamage() * 5.0D);
        }
        if (accessory.equals("ruby_mask")) health += 0.10D;
        if (accessory.equals("amber_mask")) strength += 0.10D;
        if (accessory.equals("topaz_mask")) critChance += 0.05D;
        if (accessory.equals("sapphire_mask")) intelligence += 0.15D;
        if (accessory.equals("jade_mask")) defense += 0.20D;
        if (accessory.equals("opal_mask")) critDamage += 0.25D;
        if (accessory.equals("jasper_mask")) {
            health += 0.04D; defense += 0.04D; strength += 0.04D;
            critChance += 0.04D; critDamage += 0.04D; intelligence += 0.04D;
        }
        if (accessory.equals("nature_gem")) { health += 0.02D; defense += 0.02D; }
        int redClawCritDamage = accessory.equals("red_claw_artifact") ? 5
                : accessory.equals("red_claw_ring") ? 3 : accessory.equals("red_claw_talisman") ? 1 : 0;
        int reaperStrength = 0;
        if (accessory.equals("reaper_orb")) {
            List<Long> kills = REAPER_KILLS.get(mob.getUUID());
            if (kills != null) {
                long now = mob.level().getGameTime();
                kills.removeIf(tick -> now - tick > 100L);
                reaperStrength = kills.size() * 2;
            }
        }
        return new SkyblockStats(
                (int) Math.round(base.health() * health),
                (int) Math.round(base.defense() * defense),
                (int) Math.round(base.strength() * strength) + reaperStrength,
                base.armorStrength(), base.weaponStrength(),
                (int) Math.round(base.critChance() * critChance),
                (int) Math.round(base.critDamage() * critDamage) + redClawCritDamage,
                (int) Math.round(base.intelligence() * intelligence),
                base.manaMaximum(), base.manaRegeneration(), base.weaponDamage());
    }

    private record Bloodlust(int stacks, long expiresAt) {}
    private record TrailSegment(AABB bounds, long expiresAt) {}

    private static final class Progress {
        private double weapon;
        private int usable;
        private final int[] armor = new int[4];
    }

    private record Averages(double weapon, double[] armor, double usable) {
        private static final Averages EMPTY = new Averages(0.0D, new double[4], 0.0D);
    }
}
