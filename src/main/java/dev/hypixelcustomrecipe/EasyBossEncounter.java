package dev.hypixelcustomrecipe;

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
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.boss.wither.WitherBoss;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;

import java.util.HashMap;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;

public final class EasyBossEncounter {
    private static final int SUMMON_TICKS = 60 * 20;
    private static final int MESSAGE_INTERVAL = 10 * 20;
    private static final int INTERMISSION_TICKS = 60 * 20;
    private static final double TRUE_MAX_HP = 10_000_000_000.0D;
    private static final double ENTITY_MAX_HP = 1_024.0D;
    private static final double HP_PER_ENTITY_HP = TRUE_MAX_HP / ENTITY_MAX_HP;
    private static final String[] COUNTDOWN_MESSAGES = {
            "Good Luck", "Super hard boss incoming!", "This gonna be super hard"
    };

    private record Countdown(ServerLevel level, BlockPos pos, UUID owner, int ticks) {
        Countdown tick() { return new Countdown(level, pos, owner, ticks - 1); }
    }

    private static final Map<BlockPos, Countdown> COUNTDOWNS = new HashMap<>();
    private static WitherBoss boss;
    private static ServerLevel level;
    private static BlockPos center;
    private static int intermissionTicks;
    private static int phase;
    private static float lastHealth;
    private static final ServerBossEvent BAR = new ServerBossEvent(UUID.randomUUID(),
            Component.literal("Easy Boss"), BossEvent.BossBarColor.PURPLE, BossEvent.BossBarOverlay.PROGRESS);

    private EasyBossEncounter() {}

    public static void initialize() {
        ServerTickEvents.END_SERVER_TICK.register(EasyBossEncounter::tick);
        EasyBossPhaseThree.initialize();
        // The Easy Boss can only be damaged while the attacker is holding Soul Blade.
        // Phase 1 counts every accepted Soul Blade hit as exactly one HP.
        // Other weapons, projectiles, pets, and ability damage are rejected.
        ServerLivingEntityEvents.ALLOW_DAMAGE.register((entity, source, amount) -> {
            if (boss == null || entity != boss) return true;
            if (!(source.getEntity() instanceof ServerPlayer attacker)
                    || !attacker.getMainHandItem().is(DatapackItems.SOUL_BLADE)) return false;
            if (phase == 1) {
                boss.setHealth(Math.max(0.0F, boss.getHealth() - 1.0F));
                return false;
            }
            return phase == 3;
        });
        ServerLivingEntityEvents.AFTER_DEATH.register((entity, source) -> {
            if (boss == null || entity != boss) return;
            if (phase == 1) beginTruePhase();
            else if (phase == 3) finish();
        });
    }

    public static void altarPlaced(ServerPlayer player, ServerLevel world, BlockPos pos) {
        if (boss != null || intermissionTicks > 0 || !COUNTDOWNS.isEmpty()) {
            player.sendSystemMessage(Component.literal("An Easy Boss summon is already active.")
                    .withStyle(s -> s.withColor(0xFF5555)));
            world.setBlock(pos, Blocks.AIR.defaultBlockState(), 3);
            if (!player.getAbilities().instabuild) {
                player.getInventory().add(new net.minecraft.world.item.ItemStack(EasyBossAltarBlock.ITEM));
            }
            return;
        }
        BlockPos key = pos.immutable();
        COUNTDOWNS.put(key, new Countdown(world, key, player.getUUID(), SUMMON_TICKS));
        world.getServer().getPlayerList().broadcastSystemMessage(
                Component.literal("The Easy Boss altar has begun summoning... 60 seconds remain.")
                        .withStyle(s -> s.withColor(0xAA00AA).withBold(true)), false);
    }

    private static void tick(MinecraftServer server) {
        if (!COUNTDOWNS.isEmpty()) {
            for (var entry : Map.copyOf(COUNTDOWNS).entrySet()) {
                BlockPos pos = entry.getKey();
                Countdown countdown = entry.getValue();
                if (!countdown.level().getBlockState(pos).is(EasyBossAltarBlock.BLOCK)) {
                    COUNTDOWNS.remove(pos);
                    server.getPlayerList().broadcastSystemMessage(
                            Component.literal("Easy Boss summoning cancelled. The altar was broken.")
                                    .withStyle(s -> s.withColor(0xFF5555)), false);
                    continue;
                }
                Countdown next = countdown.tick();
                if (next.ticks() <= 0) {
                    COUNTDOWNS.remove(pos);
                    summonPhaseOne(server, countdown);
                    continue;
                }
                if (next.ticks() % MESSAGE_INTERVAL == 0) {
                    int index = countdown.level().getRandom().nextInt(COUNTDOWN_MESSAGES.length);
                    server.getPlayerList().broadcastSystemMessage(
                            Component.literal(COUNTDOWN_MESSAGES[index])
                                    .withStyle(s -> s.withColor(0xAA00AA).withBold(true)), false);
                }
                COUNTDOWNS.put(pos, next);
            }
        }

        if (intermissionTicks > 0) {
            intermissionTicks--;
            if (intermissionTicks == 0) summonTruePhase(server);
        }
        if (boss == null || level == null || !boss.isAlive() || boss.isRemoved()) return;

        float health = boss.getHealth();
        if (health > lastHealth) boss.setHealth(lastHealth);
        else lastHealth = health;
        double max = phase == 1 ? 100.0D : ENTITY_MAX_HP;
        double logical = phase == 1 ? Math.max(0, health) : Math.max(0, health * HP_PER_ENTITY_HP);
        BAR.setProgress((float) Math.max(0.0D, Math.min(1.0D, health / max)));
        BAR.setName(Component.literal("Easy Boss: " + String.format(Locale.ROOT, "%,.0f", logical)
                + " / " + (phase == 1 ? "100" : "10,000,000,000") + " HP"));
        for (ServerPlayer player : server.getPlayerList().getPlayers()) {
            if (player.level() == level && player.distanceToSqr(Vec3.atCenterOf(center)) < 120.0D * 120.0D)
                BAR.addPlayer(player);
            else BAR.removePlayer(player);
        }
    }

    private static void summonPhaseOne(MinecraftServer server, Countdown countdown) {
        level = countdown.level();
        center = countdown.pos().immutable();
        BossArena.ensure(level, center.below());
        level.setBlock(center, Blocks.AIR.defaultBlockState(), 3);
        spawnBoss(1, 100.0D);
        if (boss == null) {
            BossArena.restore();
            server.getPlayerList().broadcastSystemMessage(Component.literal("Easy Boss could not be summoned."), false);
            clear();
            return;
        }
        server.getPlayerList().broadcastSystemMessage(
                Component.literal("EASY BOSS HAS ARRIVED!").withStyle(s -> s.withColor(0xAA00AA).withBold(true)), false);
        level.playSound(null, center, SoundEvents.WITHER_SPAWN, SoundSource.HOSTILE, 3.0F, 0.6F);
    }

    private static void beginTruePhase() {
        if (level == null || center == null) return;
        boss = null;
        BAR.removeAllPlayers();
        level.getServer().getPlayerList().broadcastSystemMessage(
                Component.literal("Oh noes I am deads").withStyle(s -> s.withColor(0xAA00AA).withBold(true)), false);
        BossArena.restore();
        phase = 2;
        intermissionTicks = INTERMISSION_TICKS;
        level.getServer().getPlayerList().broadcastSystemMessage(
                Component.literal("The arena has vanished...").withStyle(s -> s.withColor(0x555555)), false);
    }

    private static void summonTruePhase(MinecraftServer server) {
        if (level == null || center == null) return;
        BossArena.ensure(level, center.below());
        spawnBoss(3, ENTITY_MAX_HP);
        if (boss == null) {
            BossArena.restore();
            server.getPlayerList().broadcastSystemMessage(Component.literal("Easy Boss failed to return."), false);
            clear();
            return;
        }
        server.getPlayerList().broadcastSystemMessage(
                Component.literal("EASY BOSS — TRUE FORM! 10,000,000,000 HP!")
                        .withStyle(s -> s.withColor(0xAA00AA).withBold(true)), false);
        level.playSound(null, center, SoundEvents.WITHER_SPAWN, SoundSource.HOSTILE, 5.0F, 0.35F);
    }

    private static void spawnBoss(int newPhase, double health) {
        WitherBoss created = EntityTypes.WITHER.create(level, EntitySpawnReason.MOB_SUMMONED);
        if (created == null) return;
        created.setPos(center.getX() + 0.5D, center.getY() + 3.0D, center.getZ() + 0.5D);
        created.setCustomName(Component.literal("Easy Boss").withStyle(s -> s.withColor(0xAA00AA).withBold(true)));
        created.setCustomNameVisible(true);
        created.setPersistenceRequired();
        created.setNoGravity(true);
        created.setNoAi(newPhase == 1);
        var maxHealth = created.getAttribute(Attributes.MAX_HEALTH);
        if (maxHealth != null) maxHealth.setBaseValue(health);
        if (newPhase == 3) {
            var attack = created.getAttribute(Attributes.ATTACK_DAMAGE);
            if (attack != null) attack.setBaseValue(1000.0D);
        }
        created.setHealth((float) health);
        if (!level.addFreshEntity(created)) return;
        boss = created;
        phase = newPhase;
        lastHealth = (float) health;
        if (newPhase == 3) EasyBossPhaseThree.start(level, created);
        BAR.removeAllPlayers();
        BAR.setProgress(1.0F);
        BAR.setName(Component.literal(newPhase == 1 ? "Easy Boss: 100 / 100 HP"
                : "Easy Boss: 10,000,000,000 / 10,000,000,000 HP"));
    }

    private static void finish() {
        EasyBossPhaseThree.stop();
        if (level != null) {
            level.getServer().getPlayerList().broadcastSystemMessage(
                    Component.literal("Easy Boss has been defeated!").withStyle(s -> s.withColor(0x55FF55)), false);
            BossArena.restore();
        }
        BAR.removeAllPlayers();
        clear();
    }

    private static void clear() {
        EasyBossPhaseThree.stop();
        boss = null;
        level = null;
        center = null;
        phase = 0;
        intermissionTicks = 0;
        lastHealth = 0.0F;
    }
}
