package dev.hypixelcustomrecipe;

import com.mojang.math.Transformation;
import net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerBossEvent;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.BossEvent;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.Display;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.boss.enderdragon.EndCrystal;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.boss.wither.WitherBoss;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.joml.Quaternionf;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import java.util.Set;
import java.util.HashSet;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;

/** Goldor's chase-and-sword-slam encounter. */
public final class GoldorEncounter {
    private static final double MAX_HEALTH = 1_250_000_000.0D;
    private static final double ENTITY_HEALTH = 1_024.0D;
    private static final double REWARD_THRESHOLD = MAX_HEALTH * 0.20D;
    private static final int BREAK_TICKS = 2 * 60 * 20;
    private static final int WARNING_TICKS = 40;
    private static final int SWORD_LIFETIME = 600;
    private static final int FLIGHT_TICKS = 4;
    private static final int ATTACK_INTERVAL = 12;
    private static final double SWORD_RADIUS = 1.5D;

    private static WitherBoss goldor;
    private static ServerLevel encounterLevel;
    private static int attackTimer;
    private static int rainTimer = 300;
    private static int rainLinesRemaining;
    private static int rainLineDelay;
    private static float lastHealth;
    private static BlockPos trialCenter;
    private static UUID altarOwner;
    private static int breakTimer;
    private static boolean normalTrial;
    private static final Map<UUID, Double> PLAYER_DAMAGE = new HashMap<>();
    private static final Set<UUID> PARTICIPANTS = new HashSet<>();
    private static final Set<UUID> DEAD_PARTICIPANTS = new HashSet<>();
    private static final List<PendingSword> PENDING = new ArrayList<>();
    private static final List<FlyingSword> FLYING = new ArrayList<>();
    private static final List<ActiveSword> ACTIVE = new ArrayList<>();
    private static final Map<UUID, ShieldCrystal> SHIELD_CRYSTALS = new HashMap<>();
    // Defer encounter teardown until the next server tick. AFTER_DEATH can run
    // inside an attack loop, so clearing state there invalidates that active tick.
    private static String pendingAbortMessage;
    private static boolean pendingSuccessfulFinish;
    private static final ServerBossEvent BAR = new ServerBossEvent(
            UUID.randomUUID(), Component.literal("Goldor"),
            BossEvent.BossBarColor.YELLOW, BossEvent.BossBarOverlay.PROGRESS);

    private GoldorEncounter() {}

    public static boolean isActive() { return goldor != null && goldor.isAlive(); }

    public static void initialize() {
        ServerLivingEntityEvents.ALLOW_DAMAGE.register((entity, source, amount) -> {
            if (goldor != null && entity == goldor && !SHIELD_CRYSTALS.isEmpty()
                    && !source.is(DamageTypeTags.BYPASSES_INVULNERABILITY)) return false;
            return true;
        });
        ServerLivingEntityEvents.AFTER_DEATH.register((entity, source) -> {
            if (entity instanceof ServerPlayer player && PARTICIPANTS.contains(player.getUUID())) {
                DEAD_PARTICIPANTS.add(player.getUUID());
                if (encounterLevel != null && allFightersDead(player.level().getServer())) {
                    pendingAbortMessage = "All players fighting Goldor have been defeated. The encounter has ended.";
                    return;
                }
            }
            if (goldor != null && entity == goldor) {
                if (source.is(DamageTypeTags.BYPASSES_INVULNERABILITY)) {
                    pendingAbortMessage = "Goldor was removed. The encounter has been reset.";
                } else {
                    pendingSuccessfulFinish = true;
                }
            }
        });
        ServerTickEvents.END_SERVER_TICK.register(GoldorEncounter::tick);
    }

    public static boolean isGoldor(net.minecraft.world.entity.LivingEntity entity) {
        return goldor != null && entity == goldor;
    }

    /** Goldor uses a small backing Wither health pool for its logical trial HP. */
    public static double logicalMaximumHealth() { return MAX_HEALTH; }

    /** Converts logical Goldor damage into the backing Wither health scale. */
    public static double toEntityDamage(double logicalDamage) {
        return logicalDamage * ENTITY_HEALTH / MAX_HEALTH;
    }

    /** Converts backing Wither damage into the logical trial damage scale. */
    public static double toLogicalDamage(double entityDamage) {
        return entityDamage * MAX_HEALTH / ENTITY_HEALTH;
    }

    public static void recordDirectDamage(net.minecraft.world.entity.LivingEntity target,
                                          ServerPlayer attacker, double entityDamage) {
        if (goldor == null || target != goldor || entityDamage <= 0.0D || !SHIELD_CRYSTALS.isEmpty()) return;
        PARTICIPANTS.add(attacker.getUUID());
        if (normalTrial) PLAYER_DAMAGE.merge(attacker.getUUID(), entityDamage * MAX_HEALTH / ENTITY_HEALTH, Double::sum);
        // The caller has already applied the direct hit to the backing Wither pool.
        // This hook only records the logical contribution, avoiding a second subtraction.
    }

    /** Starts the two-minute intermission before the Normal Trial Goldor phase. */
    public static void beginBreak(ServerLevel level, BlockPos center, UUID owner, Set<UUID> participants) {
        if (goldor != null || encounterLevel != null) return;
        encounterLevel = level;
        trialCenter = BossArena.ensure(level, center);
        altarOwner = owner;
        normalTrial = true;
        breakTimer = BREAK_TICKS;
        PARTICIPANTS.clear();
        PARTICIPANTS.addAll(participants);
        DEAD_PARTICIPANTS.clear();
        PLAYER_DAMAGE.clear();
        clearSwords();
        BAR.removeAllPlayers();
        BAR.setName(Component.literal("Goldor begins in 2:00"));
        BAR.setProgress(1.0F);
        for (ServerPlayer player : level.getServer().getPlayerList().getPlayers())
            if (PARTICIPANTS.contains(player.getUUID())) BAR.addPlayer(player);
    }

    private static boolean summonTrialGoldor() {
        WitherBoss boss = EntityTypes.WITHER.create(encounterLevel, EntitySpawnReason.MOB_SUMMONED);
        if (boss == null) { abortTrial("Goldor could not be summoned."); return false; }
        boss.setPos(trialCenter.getX() + 0.5D, trialCenter.getY() + 1.0D, trialCenter.getZ() + 0.5D);
        boss.setCustomName(Component.literal("Goldor").withStyle(s -> s.withColor(0xFFAA00).withBold(true)));
        boss.setCustomNameVisible(true);
        boss.setPersistenceRequired();
        boss.setNoAi(true);
        boss.setNoGravity(true);
        var health = boss.getAttribute(Attributes.MAX_HEALTH);
        if (health != null) health.setBaseValue(ENTITY_HEALTH);
        boss.setHealth((float) ENTITY_HEALTH);
        ServerPlayer target = nearestTrialPlayer();
        if (target != null) boss.setTarget(target);
        if (!encounterLevel.addFreshEntity(boss)) { abortTrial("Goldor could not be spawned."); return false; }
        goldor = boss;
        attackTimer = ATTACK_INTERVAL;
        rainTimer = 60; rainLinesRemaining = 0; rainLineDelay = 0;
        spawnGoldorShields();
        lastHealth = (float) ENTITY_HEALTH;
        BAR.setName(Component.literal("Goldor: 1,250,000,000 / 1,250,000,000 HP"));
        BAR.setProgress(1.0F);
        encounterLevel.playSound(null, boss.blockPosition(), SoundEvents.WITHER_SPAWN, SoundSource.HOSTILE, 2.0F, 0.55F);
        if (normalTrial) BossMusicManager.start(encounterLevel, BossMusicManager.GOLDOR, boss.blockPosition());
        encounterLevel.getServer().getPlayerList().broadcastSystemMessage(
                Component.literal("GOLDOR HAS AWAKENED!").withStyle(s -> s.withColor(0xFFAA00).withBold(true)), false);
        return true;
    }

    private static ServerPlayer nearestTrialPlayer() {
        ServerPlayer nearest = null;
        double best = Double.MAX_VALUE;
        for (ServerPlayer player : encounterLevel.getServer().getPlayerList().getPlayers()) {
            if (player.level() != encounterLevel || !player.isAlive()) continue;
            double distance = player.distanceToSqr(Vec3.atCenterOf(trialCenter));
            if (distance < best) { best = distance; nearest = player; }
        }
        return nearest;
    }

    private static void abortTrial(String message) {
        if (encounterLevel == null) return;
        MinecraftServer server = encounterLevel.getServer();
        if (goldor != null) goldor.discard();
        clearSwords();
        ServerPlayer owner = altarOwner == null ? null : server.getPlayerList().getPlayer(altarOwner);
        if (owner != null) {
            ItemStack altar = new ItemStack(ModItems.WITHER_ALTAR);
            if (!owner.getInventory().add(altar)) owner.drop(altar, false);
            owner.sendSystemMessage(Component.literal("The encounter failed. Your Wither Altar has been returned.")
                    .withStyle(s -> s.withColor(0xFF5555)));
        }
        server.getPlayerList().broadcastSystemMessage(Component.literal(message), false);
        BAR.removeAllPlayers();
        BossArena.restore();
        clear();
    }

    public static boolean summonForTesting(ServerPlayer player) {
        if (encounterLevel != null || (goldor != null && goldor.isAlive())) return false;
        ServerLevel level = (ServerLevel) player.level();
        WitherBoss boss = EntityTypes.WITHER.create(level, EntitySpawnReason.MOB_SUMMONED);
        if (boss == null) return false;
        BlockPos spawn = player.blockPosition().relative(player.getDirection(), 5);
        boss.setPos(spawn.getX() + 0.5D, spawn.getY(), spawn.getZ() + 0.5D);
        boss.setCustomName(Component.literal("Goldor").withStyle(s -> s.withColor(0xFFAA00).withBold(true)));
        boss.setCustomNameVisible(true);
        boss.setPersistenceRequired();
        var health = boss.getAttribute(Attributes.MAX_HEALTH);
        if (health != null) health.setBaseValue(ENTITY_HEALTH);
        boss.setHealth((float) ENTITY_HEALTH);
        boss.setTarget(player);
        if (!level.addFreshEntity(boss)) return false;

        goldor = boss;
        encounterLevel = level;
        trialCenter = BossArena.ensure(level, spawn.below());
        spawnGoldorShields();
        attackTimer = ATTACK_INTERVAL;
        rainTimer = 300; rainLinesRemaining = 0; rainLineDelay = 0;
        lastHealth = (float) ENTITY_HEALTH;
        clearSwords();
        PARTICIPANTS.clear();
        DEAD_PARTICIPANTS.clear();
        BAR.setName(Component.literal("Goldor: 1,250,000,000 / 1,250,000,000 HP"));
        BAR.setProgress(1.0F);
        BAR.addPlayer(player);
        level.playSound(null, boss.blockPosition(), SoundEvents.WITHER_SPAWN, SoundSource.HOSTILE, 2.0F, 0.55F);
        player.sendSystemMessage(Component.literal("GOLDOR TEST SUMMONED!")
                .withStyle(s -> s.withColor(0xFFAA00).withBold(true)));
        return true;
    }

    private static void tick(MinecraftServer server) {
        if (encounterLevel == null) return;
        if (pendingAbortMessage != null) {
            String message = pendingAbortMessage;
            pendingAbortMessage = null;
            if (normalTrial) abortTrial(message);
            else {
                BAR.removeAllPlayers();
                clearSwords();
                server.getPlayerList().broadcastSystemMessage(Component.literal(message), false);
                BossArena.restore();
                clear();
            }
            return;
        }
        if (pendingSuccessfulFinish) {
            pendingSuccessfulFinish = false;
            finish();
            return;
        }
        if (goldor == null) {
            if (!normalTrial) return;
            if (allFightersDead(server)) {
                pendingAbortMessage = "All players fighting Goldor have been defeated. The encounter has ended.";
                return;
            }
            if (--breakTimer <= 0) summonTrialGoldor();
            else {
                int seconds = (breakTimer + 19) / 20;
                BAR.setName(Component.literal(String.format(java.util.Locale.ROOT, "Goldor begins in %d:%02d", seconds / 60, seconds % 60)));
                BAR.setProgress(breakTimer / (float) BREAK_TICKS);
            }
            return;
        }
        if (!goldor.isAlive() || goldor.isRemoved()) return;
        if (allFightersDead(server)) {
            pendingAbortMessage = "All players fighting Goldor have been defeated. The encounter has ended.";
            return;
        }

        float current = goldor.getHealth();
        if (current > lastHealth) goldor.setHealth(lastHealth);
        else lastHealth = current;

        ServerPlayer target = nearestPlayer();
        // Goldor remains anchored at the center of the arena throughout the phase.
        goldor.setPos(trialCenter.getX() + 0.5D, trialCenter.getY() + 1.0D, trialCenter.getZ() + 0.5D);
        goldor.setDeltaMovement(Vec3.ZERO);
        if (target != null) goldor.setTarget(target);
        tickGoldorShields();

        if (rainLinesRemaining > 0) {
            if (--rainLineDelay <= 0 && target != null) {
                createSwordRainLine(target.position());
                rainLinesRemaining--;
                rainLineDelay = 8;
            }
        } else if (--rainTimer <= 0 && target != null) {
            rainLinesRemaining = 5;
            rainLineDelay = 0;
            rainTimer = 100;
        }

        if (--attackTimer <= 0 && target != null) {
            Vec3 lockedPosition = target.position();
            List<BlockPos> randomTargets = new ArrayList<>(4);
            for (int i = 0; i < 4; i++) {
                double angle = ThreadLocalRandom.current().nextDouble(0.0D, Math.PI * 2.0D);
                double radius = Math.sqrt(ThreadLocalRandom.current().nextDouble()) * 4.0D;
                double offsetX = Math.cos(angle) * radius;
                double offsetZ = Math.sin(angle) * radius;
                randomTargets.add(BlockPos.containing(lockedPosition.x + offsetX,
                        lockedPosition.y, lockedPosition.z + offsetZ));
            }
            PENDING.add(new PendingSword(randomTargets, WARNING_TICKS, createWarningDisplays(randomTargets)));
            attackTimer = ATTACK_INTERVAL;
            target.sendSystemMessage(Component.literal("GOLDOR IS TARGETING YOU!")
                    .withStyle(s -> s.withColor(0xFF5555).withBold(true)));
        }

        Iterator<PendingSword> pending = PENDING.iterator();
        while (pending.hasNext()) {
            PendingSword sword = pending.next();
            if (--sword.ticks <= 0) {
                for (Display.BlockDisplay warning : sword.warnings) warning.discard();
                for (BlockPos destination : sword.positions) FLYING.add(createFlyingSword(destination));
                pending.remove();
            }
        }

        Iterator<FlyingSword> flying = FLYING.iterator();
        while (flying.hasNext()) {
            FlyingSword sword = flying.next();
            sword.ticks++;
            double progress = Math.min(1.0D, sword.ticks / (double) FLIGHT_TICKS);
            Vec3 position = sword.start.lerp(sword.destination, progress);
            sword.display.setPos(position.x, position.y, position.z);
            pointSwordToward(sword.display, sword.destination.subtract(position));
            if (progress >= 1.0D) {
                slam(sword.pos, sword.display);
                flying.remove();
            }
        }

        Iterator<ActiveSword> active = ACTIVE.iterator();
        while (active.hasNext()) {
            ActiveSword sword = active.next();
            if (--sword.ticks <= 0 || sword.display.isRemoved()) {
                sword.display.discard();
                active.remove();
                continue;
            }
            AABB hitbox = new AABB(sword.pos.getX() + 0.5D - SWORD_RADIUS, sword.pos.getY(),
                    sword.pos.getZ() + 0.5D - SWORD_RADIUS,
                    sword.pos.getX() + 0.5D + SWORD_RADIUS, sword.pos.getY() + 4.0D,
                    sword.pos.getZ() + 0.5D + SWORD_RADIUS);
            for (ServerPlayer player : encounterLevel.getEntitiesOfClass(ServerPlayer.class, hitbox)) {
                player.setHealth(0.0F);
                player.die(encounterLevel.damageSources().generic());
            }
        }

        float progress = Math.max(0.0F, Math.min(1.0F, goldor.getHealth() / (float) ENTITY_HEALTH));
        BAR.setProgress(progress);
        long hp = Math.max(0L, Math.round(progress * MAX_HEALTH));
        BAR.setName(Component.literal("Goldor: " + String.format(java.util.Locale.ROOT, "%,d", hp)
                + " / 1,250,000,000 HP"));
        for (ServerPlayer player : server.getPlayerList().getPlayers()) {
            if (player.level() == encounterLevel && player.distanceToSqr(goldor) <= 96.0D * 96.0D)
                BAR.addPlayer(player);
            else BAR.removePlayer(player);
        }
    }

    private static ServerPlayer nearestPlayer() {
        ServerPlayer nearest = null;
        double best = 64.0D * 64.0D;
        for (ServerPlayer player : encounterLevel.getServer().getPlayerList().getPlayers()) {
            if (player.level() != encounterLevel || !player.isAlive()) continue;
            double distance = player.distanceToSqr(goldor);
            if (distance < best) { best = distance; nearest = player; }
        }
        return nearest;
    }

    private static void createSwordRainLine(Vec3 lockedPosition) {
        // Keep the line centered on Goldor and rotate it toward the player's
        // locked position instead of always laying it along the world X axis.
        if (encounterLevel == null || trialCenter == null || goldor == null || !goldor.isAlive()) return;
        List<BlockPos> positions = new ArrayList<>();
        Vec3 goldorCenter = goldor.position();
        Vec3 towardPlayer = new Vec3(lockedPosition.x - goldorCenter.x, 0.0D,
                lockedPosition.z - goldorCenter.z);
        if (towardPlayer.lengthSqr() < 1.0E-8D) towardPlayer = new Vec3(1.0D, 0.0D, 0.0D);
        else towardPlayer = towardPlayer.normalize();

        int y = Math.max(trialCenter.getY() + 1, (int) Math.floor(lockedPosition.y));
        for (int step = -16; step <= 16; step++) {
            double offset = step * 3.0D;
            int x = (int) Math.floor(goldorCenter.x + towardPlayer.x * offset);
            int z = (int) Math.floor(goldorCenter.z + towardPlayer.z * offset);
            x = Math.max(trialCenter.getX() - 48, Math.min(trialCenter.getX() + 47, x));
            z = Math.max(trialCenter.getZ() - 48, Math.min(trialCenter.getZ() + 47, z));
            positions.add(new BlockPos(x, y, z));
        }
        PENDING.add(new PendingSword(positions, 60, createWarningDisplays(positions)));
        encounterLevel.getServer().getPlayerList().broadcastSystemMessage(
                Component.literal("GOLDOR: SWORD RAIN INCOMING!")
                        .withStyle(s -> s.withColor(0xFF5555).withBold(true)), false);
    }

    private static List<Display.BlockDisplay> createWarningDisplays(List<BlockPos> positions) {
        List<Display.BlockDisplay> displays = new ArrayList<>();
        for (BlockPos pos : positions) {
            Display.BlockDisplay display = EntityTypes.BLOCK_DISPLAY.create(encounterLevel, EntitySpawnReason.COMMAND);
            if (display == null) continue;
            display.setBlockState(net.minecraft.core.registries.BuiltInRegistries.BLOCK.getValue(net.minecraft.resources.Identifier.withDefaultNamespace("orange_concrete")).defaultBlockState());
            display.setTransformation(new Transformation(new Vector3f(), new Quaternionf(),
                    new Vector3f(1.5F, 0.08F, 1.5F), new Quaternionf()));
            display.setNoGravity(true);
            display.setPos(pos.getX() + 0.5D, pos.getY() + 0.08D, pos.getZ() + 0.5D);
            if (encounterLevel.addFreshEntity(display)) displays.add(display);
        }
        return displays;
    }

    private static FlyingSword createFlyingSword(BlockPos pos) {
        Display.ItemDisplay display = EntityTypes.ITEM_DISPLAY.create(encounterLevel, EntitySpawnReason.COMMAND);
        if (display == null) throw new IllegalStateException("Could not create Goldor's sword display");
        display.setItemStack(new ItemStack(Items.NETHERITE_SWORD));
        display.setItemTransform(ItemDisplayContext.FIXED);
        display.setTransformation(new Transformation(new Vector3f(0.0F, 0.0F, 0.0F),
                new Quaternionf(), new Vector3f(4.0F, 4.0F, 4.0F), new Quaternionf()));
        Vec3 start = goldor.position().add(0.0D, 2.0D, 0.0D);
        Vec3 destination = new Vec3(pos.getX() + 0.5D, pos.getY(), pos.getZ() + 0.5D);
        display.setPos(start.x, start.y, start.z);
        pointSwordToward(display, destination.subtract(start));
        if (!encounterLevel.addFreshEntity(display)) throw new IllegalStateException("Could not spawn Goldor's sword");
        encounterLevel.playSound(null, goldor.blockPosition(), SoundEvents.TRIDENT_THROW.value(), SoundSource.HOSTILE, 2.0F, 0.6F);
        return new FlyingSword(pos, display, start, destination);
    }

    private static void pointSwordToward(Display.ItemDisplay display, Vec3 direction) {
        if (direction.lengthSqr() < 1.0E-8D) return;
        Vec3 normalized = direction.normalize();
        // A sword's blade runs along the item's local +Y axis. Rotate the item itself
        // so the blade tip, rather than only the display entity, faces the destination.
        Quaternionf bladeRotation = new Quaternionf().rotationTo(
                new Vector3f(0.0F, 1.0F, 0.0F),
                new Vector3f((float) normalized.x, (float) normalized.y, (float) normalized.z));
        display.setTransformation(new Transformation(new Vector3f(0.0F, 0.0F, 0.0F),
                bladeRotation, new Vector3f(4.0F, 4.0F, 4.0F), new Quaternionf()));
    }

    private static void slam(BlockPos pos, Display.ItemDisplay display) {
        // The impact footprint is a 3-block diameter (1.5-block radius).
        // Each column loses the first two layers; its third layer is untouched.
        for (int dx = -1; dx <= 1; dx++) {
            for (int dz = -1; dz <= 1; dz++) {
                if (dx * dx + dz * dz > SWORD_RADIUS * SWORD_RADIUS) continue;
                for (int depth = 1; depth <= 2; depth++) {
                    BlockPos block = pos.offset(dx, -depth, dz);
                    if (encounterLevel.getBlockState(block).is(Blocks.BEDROCK)) break;
                    if (!encounterLevel.getBlockState(block).isAir()) encounterLevel.destroyBlock(block, false);
                }
            }
        }
        ACTIVE.add(new ActiveSword(pos, display, SWORD_LIFETIME));
        encounterLevel.playSound(null, pos, SoundEvents.ANVIL_LAND, SoundSource.HOSTILE, 2.0F, 0.65F);
    }

    /** Four linked crystals power the four shields surrounding Goldor. */
    private static void spawnGoldorShields() {
        clearGoldorShields();
        if (encounterLevel == null || goldor == null) return;
        for (int i = 0; i < 4; i++) {
            EndCrystal crystal = EntityTypes.END_CRYSTAL.create(encounterLevel, EntitySpawnReason.COMMAND);
            if (crystal == null) continue;
            double x = trialCenter.getX() + 0.5D + encounterLevel.getRandom().nextInt(-40, 41);
            double z = trialCenter.getZ() + 0.5D + encounterLevel.getRandom().nextInt(-40, 41);
            crystal.setPos(x, trialCenter.getY() + 1.0D, z);
            crystal.setInvulnerable(true);
            Display.BlockDisplay shield = EntityTypes.BLOCK_DISPLAY.create(encounterLevel, EntitySpawnReason.COMMAND);
            if (shield == null) continue;
            shield.setBlockState(net.minecraft.core.registries.BuiltInRegistries.BLOCK.getValue(net.minecraft.resources.Identifier.withDefaultNamespace("blue_stained_glass")).defaultBlockState());
            shield.setTransformation(new Transformation(new Vector3f(), new Quaternionf(),
                    new Vector3f(0.18F, 5.0F, 2.5F), new Quaternionf().rotationY((float) (i * Math.PI / 2.0D))));
            shield.setNoGravity(true);
            double angle = i * Math.PI / 2.0D;
            shield.setPos(goldor.getX() + Math.cos(angle) * 3.0D - 1.25D,
                    goldor.getY(), goldor.getZ() + Math.sin(angle) * 3.0D - 1.25D);
            if (encounterLevel.addFreshEntity(crystal) && encounterLevel.addFreshEntity(shield)) {
                SHIELD_CRYSTALS.put(crystal.getUUID(), new ShieldCrystal(crystal, shield));
            } else {
                crystal.discard();
                shield.discard();
            }
        }
        encounterLevel.getServer().getPlayerList().broadcastSystemMessage(
                Component.literal("GOLDOR'S FOUR SHIELDS ARE POWERED BY END CRYSTALS! Soul Blade or Death Beam only — 1,000,000 damage per crystal.")
                        .withStyle(s -> s.withColor(0x55FFFF).withBold(true)), false);
    }

    /** A shield crystal accepts at most 50,000 custom damage per successful hit. */
    public static boolean isShieldCrystal(Entity entity) {
        return entity != null && SHIELD_CRYSTALS.containsKey(entity.getUUID());
    }

    public static void damageShieldCrystal(Entity entity, double requestedDamage, ServerPlayer attacker) {
        if (entity == null || attacker == null) return;
        ShieldCrystal crystal = SHIELD_CRYSTALS.get(entity.getUUID());
        if (crystal == null) return;
        double dealt = Math.min(50_000.0D, Math.max(0.0D, requestedDamage));
        if (dealt <= 0.0D) return;
        crystal.damage += dealt;
        attacker.sendSystemMessage(Component.literal("Goldor Shield Crystal: "
                + String.format(java.util.Locale.ROOT, "%,d", (long) Math.min(1_000_000.0D, crystal.damage))
                + " / 1,000,000 damage").withStyle(s -> s.withColor(0x55FFFF)));
        if (crystal.damage >= 1_000_000.0D) {
            crystal.entity.discard();
            crystal.shield.discard();
            SHIELD_CRYSTALS.remove(entity.getUUID());
            encounterLevel.playSound(null, crystal.entity.blockPosition(), SoundEvents.BEACON_DEACTIVATE,
                    SoundSource.HOSTILE, 1.5F, 1.0F);
            encounterLevel.getServer().getPlayerList().broadcastSystemMessage(
                    Component.literal("A Goldor shield has shattered! " + SHIELD_CRYSTALS.size() + " remain.")
                            .withStyle(s -> s.withColor(0x55FF55)), false);
            if (SHIELD_CRYSTALS.isEmpty()) {
                encounterLevel.getServer().getPlayerList().broadcastSystemMessage(
                        Component.literal("ALL FOUR SHIELDS DESTROYED! Goldor is vulnerable to Soul Blade!")
                                .withStyle(s -> s.withColor(0xFFAA00).withBold(true)), false);
            }
        }
    }

    private static void tickGoldorShields() {
        for (ShieldCrystal crystal : SHIELD_CRYSTALS.values()) {
            if (!crystal.entity.isRemoved()) crystal.entity.setInvulnerable(true);
        }
    }

    private static void clearGoldorShields() {
        for (ShieldCrystal crystal : SHIELD_CRYSTALS.values()) {
            crystal.entity.discard();
            crystal.shield.discard();
        }
        SHIELD_CRYSTALS.clear();
    }

    private static final class ShieldCrystal {
        final EndCrystal entity;
        final Display.BlockDisplay shield;
        double damage;
        ShieldCrystal(EndCrystal entity, Display.BlockDisplay shield) {
            this.entity = entity;
            this.shield = shield;
        }
    }

    private static void finish() {
        if (encounterLevel == null) return;
        MinecraftServer server = encounterLevel.getServer();
        int rewarded = 0;
        if (normalTrial) {
            for (Map.Entry<UUID, Double> entry : PLAYER_DAMAGE.entrySet()) {
                if (entry.getValue() < REWARD_THRESHOLD) continue;
                ServerPlayer player = server.getPlayerList().getPlayer(entry.getKey());
                if (player == null) continue;
                SkyblockPlayerState.get(player).addLevelExperience(player, 5_000);
                ItemStack goldorPet = new ItemStack(DatapackItems.GOLDOR_PET);
                if (!player.getInventory().add(goldorPet)) player.drop(goldorPet, false);
                player.sendSystemMessage(Component.literal("Goldor defeated! +100 Player Levels + Goldor Pet")
                        .withStyle(s -> s.withColor(0x55FF55).withBold(true)));
                rewarded++;
            }
        }
        BAR.removeAllPlayers();
        clearSwords();
        clearGoldorShields();
        server.getPlayerList().broadcastSystemMessage(Component.literal(normalTrial
                ? "Goldor has been defeated! " + rewarded + " player(s) earned +100 Player Levels. Necron begins in 2 minutes!"
                : "Goldor has been defeated!"), false);
        if (normalTrial) {
            NecronEncounter.beginBreak(encounterLevel, BossArena.getCenter(encounterLevel, trialCenter),
                    altarOwner, Set.copyOf(PARTICIPANTS));
        } else {
            BossArena.restore();
        }
        clear();
    }

    private static void abortAfterBossRemoval() {
        if (encounterLevel == null) return;
        if (normalTrial) { abortTrial("Goldor was removed. The encounter has been reset."); return; }
        BAR.removeAllPlayers();
        clearSwords();
        encounterLevel.getServer().getPlayerList().broadcastSystemMessage(
                Component.literal("Goldor was removed. The encounter has been reset."), false);
        BossArena.restore();
        clear();
    }

    private static boolean allFightersDead(MinecraftServer server) {
        if (PARTICIPANTS.isEmpty()) return false;
        for (UUID id : PARTICIPANTS) {
            ServerPlayer fighter = server.getPlayerList().getPlayer(id);
            if (!DEAD_PARTICIPANTS.contains(id) && fighter != null && fighter.isAlive()) return false;
        }
        return true;
    }

    private static void abortBecauseAllFightersDied() {
        if (encounterLevel == null) return;
        if (normalTrial) { abortTrial("All players fighting Goldor have been defeated. The encounter has ended."); return; }
        if (goldor != null) goldor.discard();
        BAR.removeAllPlayers();
        clearSwords();
        encounterLevel.getServer().getPlayerList().broadcastSystemMessage(
                Component.literal("All players fighting Goldor have been defeated. The encounter has ended."), false);
        BossArena.restore();
        clear();
    }

    private static void clearSwords() {
        if (encounterLevel != null) {
            for (PendingSword sword : PENDING) for (Display.BlockDisplay warning : sword.warnings) warning.discard();
            for (FlyingSword sword : FLYING) sword.display.discard();
            for (ActiveSword sword : ACTIVE) sword.display.discard();
        }
        PENDING.clear();
        FLYING.clear();
        ACTIVE.clear();
    }

    private static void clear() {
        if (encounterLevel != null) BossMusicManager.stop(encounterLevel.getServer(), BossMusicManager.GOLDOR);
        clearGoldorShields();
        goldor = null;
        encounterLevel = null;
        trialCenter = null;
        altarOwner = null;
        breakTimer = 0;
        normalTrial = false;
        pendingAbortMessage = null;
        pendingSuccessfulFinish = false;
        PLAYER_DAMAGE.clear();
        DEAD_PARTICIPANTS.clear();
        attackTimer = 0;
        rainTimer = 300; rainLinesRemaining = 0; rainLineDelay = 0;
        lastHealth = 0.0F;
        PENDING.clear();
        FLYING.clear();
        ACTIVE.clear();
        PARTICIPANTS.clear();
    }

    private static final class PendingSword {
        private final List<BlockPos> positions;
        private final List<Display.BlockDisplay> warnings;
        private int ticks;
        private PendingSword(List<BlockPos> positions, int ticks, List<Display.BlockDisplay> warnings) {
            this.positions = positions;
            this.ticks = ticks;
            this.warnings = warnings;
        }
    }

    private static final class FlyingSword {
        private final BlockPos pos;
        private final Display.ItemDisplay display;
        private final Vec3 start;
        private final Vec3 destination;
        private int ticks;
        private FlyingSword(BlockPos pos, Display.ItemDisplay display, Vec3 start, Vec3 destination) {
            this.pos = pos; this.display = display; this.start = start; this.destination = destination;
        }
    }

    private static final class ActiveSword {
        private final BlockPos pos;
        private final Display.ItemDisplay display;
        private int ticks;
        private ActiveSword(BlockPos pos, Display.ItemDisplay display, int ticks) {
            this.pos = pos; this.display = display; this.ticks = ticks;
        }
    }
}
