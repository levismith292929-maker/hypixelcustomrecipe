package dev.hypixelcustomrecipe;

import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerBossEvent;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.BossEvent;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.monster.illager.Illusioner;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import java.util.UUID;

/**
 * Livid's music-choreographed test encounter. It deliberately reuses the same
 * shared 100x100 arena used by the Wither Trial bosses.
 *
 * Attack timings repeat on a 155-second (3,100-tick) song clock. The offsets
 * are initial choreography placeholders and can be tuned against the supplied
 * audio's exact section boundaries.
 */
public final class LividEncounter {
    private static final int SONG_LOOP_TICKS = 3_100;
    private static final int ARENA_RADIUS = 47;
    private static final double BOSS_HEALTH = 1_024.0D;

    private static Illusioner livid;
    private static ServerLevel level;
    private static BlockPos center;
    private static int songTick;
    private static int attackTicks;
    private static Attack activeAttack = Attack.NONE;
    private static final List<CatMover> cats = new ArrayList<>();
    private static final ServerBossEvent BAR = new ServerBossEvent(
            UUID.randomUUID(), Component.literal("Livid"),
            BossEvent.BossBarColor.PURPLE, BossEvent.BossBarOverlay.PROGRESS);

    private enum Attack { NONE, PARADE, RADIAL, POUNCE, SWARM }

    private LividEncounter() {}

    public static boolean isActive() {
        return livid != null && livid.isAlive() && !livid.isRemoved();
    }

    public static void initialize() {
        ServerTickEvents.END_SERVER_TICK.register(server -> tick());
    }

    public static boolean summonForTesting(ServerPlayer starter) {
        if (isActive() || MaxorEncounter.isActive() || StormEncounter.isActive() || GoldorEncounter.isActive() || NecronEncounter.isActive()) {
            return false;
        }
        ServerLevel world = (ServerLevel) starter.level();
        Illusioner boss = EntityTypes.ILLUSIONER.create(world, EntitySpawnReason.MOB_SUMMONED);
        if (boss == null) return false;

        BlockPos spawn = starter.blockPosition().relative(starter.getDirection(), 5);
        center = BossArena.ensure(world, spawn.below());
        level = world;
        boss.setPos(center.getX() + 0.5D, center.getY() + 1.0D, center.getZ() + 0.5D);
        boss.setCustomName(Component.literal("Livid").withStyle(s -> s.withColor(0xAA00AA).withBold(true)));
        boss.setCustomNameVisible(true);
        boss.setPersistenceRequired();
        var health = boss.getAttribute(Attributes.MAX_HEALTH);
        if (health != null) health.setBaseValue(BOSS_HEALTH);
        boss.setHealth((float) BOSS_HEALTH);
        boss.setTarget(starter);
        if (!world.addFreshEntity(boss)) {
            BossArena.restore();
            clear();
            return false;
        }

        livid = boss;
        songTick = 0;
        attackTicks = 0;
        activeAttack = Attack.NONE;
        cats.clear();
        BAR.setProgress(1.0F);
        BAR.setName(Component.literal("Livid"));
        BAR.addPlayer(starter);
        world.playSound(null, center, SoundEvents.ILLUSIONER_PREPARE_BLINDNESS,
                SoundSource.HOSTILE, 2.0F, 0.8F);
        world.getServer().getPlayerList().broadcastSystemMessage(
                Component.literal("LIVID HAS AWAKENED!").withStyle(s -> s.withColor(0xAA00AA).withBold(true)), false);
        return true;
    }

    private static void tick() {
        if (livid != null && (!livid.isAlive() || livid.isRemoved())) {
            clear();
            BossArena.restore();
            return;
        }
        if (!isActive() || level == null || center == null) return;
        songTick++;
        if (songTick >= SONG_LOOP_TICKS) {
            // The music clock and the complete attack choreography restart together.
            songTick = 0;
        }

        float progress = Math.max(0.0F, livid.getHealth() / (float) BOSS_HEALTH);
        BAR.setProgress(progress);
        BAR.setName(Component.literal("Livid: " + Math.max(0, (int) livid.getHealth())
                + " / " + (int) BOSS_HEALTH + " HP"));
        for (ServerPlayer player : level.players()) {
            if (player.isAlive() && player.distanceToSqr(livid) < 96.0D * 96.0D) BAR.addPlayer(player);
            else BAR.removePlayer(player);
        }

        ServerPlayer target = nearestPlayer();
        if (target != null) livid.setTarget(target);

        tickCats();
        if (attackTicks > 0) {
            attackTicks--;
            if (attackTicks == 0) finishAttack();
        }

        // Initial music map: quieter opening, then escalating attacks through each drop.
        if (activeAttack == Attack.NONE) {
            if (songTick == 360 || songTick == 1_080 || songTick == 1_680 || songTick == 2_280) {
                beginAttack(songTick == 360 ? Attack.PARADE
                        : songTick == 1_080 ? Attack.RADIAL
                        : songTick == 1_680 ? Attack.POUNCE : Attack.SWARM);
            }
        }
    }

    private static void beginAttack(Attack attack) {
        activeAttack = attack;
        switch (attack) {
            case PARADE -> beginParade();
            case RADIAL -> beginRadial();
            case POUNCE -> beginPounce();
            case SWARM -> beginSwarm();
            default -> { }
        }
    }

    /** A full-width advancing line. Any player touched by a parade cat is instantly killed. */
    private static void beginParade() {
        int count = 35;
        for (int i = 0; i < count; i++) {
            double x = center.getX() - 17.0D + i;
            spawnMover(x, center.getY() + 1.0D, center.getZ() - ARENA_RADIUS + 2.0D,
                    new Vec3(0.0D, 0.0D, 0.62D), 200, Attack.PARADE);
        }
        announce("CAT PARADE! Do not let the line reach you!");
        attackTicks = 200;
    }

    /** One cat every 15 degrees, clockwise from north, radiating outward from Livid. */
    private static void beginRadial() {
        for (int degrees = 0; degrees < 360; degrees += 15) {
            double radians = Math.toRadians(degrees);
            Vec3 direction = new Vec3(Math.sin(radians), 0.0D, -Math.cos(radians));
            spawnMover(center.getX() + 0.5D, center.getY() + 1.0D, center.getZ() + 0.5D,
                    direction.scale(0.48D), 95, Attack.RADIAL);
        }
        announce("CAT-ASTROPHE! Cats are scattering in every direction!");
        attackTicks = 95;
    }

    /** Cats crouch briefly, then leap toward player positions in successive beats. */
    private static void beginPounce() {
        List<ServerPlayer> players = level.players().stream().filter(ServerPlayer::isAlive).toList();
        if (players.isEmpty()) return;
        for (int wave = 0; wave < 3; wave++) {
            for (ServerPlayer player : players) {
                double angle = level.getRandom().nextDouble() * Math.PI * 2.0D;
                double x = player.getX() + Math.cos(angle) * (7.0D + wave * 2.0D);
                double z = player.getZ() + Math.sin(angle) * (7.0D + wave * 2.0D);
                Vec3 launch = new Vec3(player.getX() - x, 0.22D, player.getZ() - z).normalize()
                        .scale(0.82D + wave * 0.12D);
                spawnMover(x, center.getY() + 1.0D, z, launch, 28 + wave * 8, Attack.POUNCE);
            }
        }
        announce("POUNCE PARTY! Watch the cats and dodge their leaps!");
        attackTicks = 55;
    }

    /** A tall, advancing wall of cats; jumping above its top is the safe response. */
    private static void beginSwarm() {
        // Three vertically staggered rows make the moving swarm a genuine jump-over obstacle.
        for (int row = 0; row < 3; row++) {
            double y = center.getY() + 1.0D + row * 0.82D;
            for (int i = -20; i <= 20; i++) {
                spawnMover(center.getX() + i, y, center.getZ() - ARENA_RADIUS + 1.0D,
                        new Vec3(0.0D, 0.0D, 0.34D), 260, Attack.SWARM);
            }
        }
        announce("THE CAT'S OUT OF THE BAG! JUMP OVER THE SWARM!");
        attackTicks = 260;
    }

    private static void spawnMover(double x, double y, double z, Vec3 velocity, int lifetime, Attack kind) {
        Mob cat = EntityTypes.CAT.create(level, EntitySpawnReason.MOB_SUMMONED);
        if (cat == null) return;
        cat.setNoAi(true);
        cat.setNoGravity(true);
        cat.setInvulnerable(true);
        cat.setPersistenceRequired();
        cat.setPos(x, y, z);
        if (!level.addFreshEntity(cat)) return;
        cats.add(new CatMover(cat.getUUID(), velocity, lifetime, kind));
    }

    private static void tickCats() {
        Iterator<CatMover> iterator = cats.iterator();
        while (iterator.hasNext()) {
            CatMover mover = iterator.next();
            Entity entity = level.getEntity(mover.id);
            if (!(entity instanceof Mob cat) || cat.isRemoved() || mover.life-- <= 0) {
                if (entity != null) entity.discard();
                iterator.remove();
                continue;
            }
            Vec3 next = cat.position().add(mover.velocity);
            cat.setPos(next.x, next.y, next.z);
            AABB hitbox = cat.getBoundingBox().inflate(mover.kind == Attack.SWARM ? 0.9D : 0.35D);
            for (ServerPlayer player : level.getEntitiesOfClass(ServerPlayer.class, hitbox)) {
                if (!player.isAlive() || player.isCreative() || player.isSpectator()) continue;
                if (mover.kind == Attack.PARADE || mover.kind == Attack.SWARM) {
                    // The swarm is safe only if the player's feet clear the top of its 2.6-block height.
                    if (mover.kind == Attack.SWARM && player.getY() > center.getY() + 3.65D) continue;
                    kill(player, mover.kind == Attack.PARADE ? "Cat Parade" : "Cat Swarm");
                } else if (mover.kind == Attack.POUNCE || mover.kind == Attack.RADIAL) {
                    player.hurtServer(level, level.damageSources().mobAttack(cat), 8.0F);
                }
            }
            if (Math.abs(next.x - center.getX()) > ARENA_RADIUS + 3
                    || Math.abs(next.z - center.getZ()) > ARENA_RADIUS + 3) {
                cat.discard();
                iterator.remove();
            }
        }
    }

    private static void finishAttack() {
        for (CatMover mover : cats) {
            Entity entity = level.getEntity(mover.id);
            if (entity != null) entity.discard();
        }
        cats.clear();
        activeAttack = Attack.NONE;
    }

    private static ServerPlayer nearestPlayer() {
        return level.players().stream().filter(ServerPlayer::isAlive)
                .min((a,b) -> Double.compare(a.distanceToSqr(livid), b.distanceToSqr(livid)))
                .orElse(null);
    }

    private static void kill(ServerPlayer player, String cause) {
        if (!player.isAlive()) return;
        player.setHealth(0.0F);
        player.die(level.damageSources().magic());
        player.sendSystemMessage(Component.literal("You were killed by " + cause + ".")
                .withStyle(s -> s.withColor(0xFF5555)));
    }

    private static void announce(String message) {
        level.getServer().getPlayerList().broadcastSystemMessage(
                Component.literal(message).withStyle(s -> s.withColor(0xFF55FF).withBold(true)), false);
        level.playSound(null, center, SoundEvents.NOTE_BLOCK_PLING.value(), SoundSource.HOSTILE, 2.0F, 0.8F);
    }

    private static final class CatMover {
        private final UUID id;
        private final Vec3 velocity;
        private int life;
        private final Attack kind;

        private CatMover(UUID id, Vec3 velocity, int life, Attack kind) {
            this.id = id;
            this.velocity = velocity;
            this.life = life;
            this.kind = kind;
        }
    }

    private static void clear() {
        if (level != null) {
            finishAttack();
            BAR.removeAllPlayers();
        }
        livid = null;
        level = null;
        center = null;
        songTick = 0;
        attackTicks = 0;
        activeAttack = Attack.NONE;
        cats.clear();
    }
}
