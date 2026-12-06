package dev.hypixelcustomrecipe;

import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.damagesource.DamageTypes;
import net.minecraft.world.entity.boss.wither.WitherBoss;
import net.minecraft.world.phys.Vec3;
import java.util.*;

public final class EasyBossPhaseThree {
    private static ServerLevel level;
    private static WitherBoss boss;
    private static int attackTimer;
    private static int attackIndex;
    private static int shockwaveTicks;
    private static double shockwaveRadius;
    private static BlockPos arenaFloor;
    private static int singularityTicks;
    private static int slashTicks;
    private static Vec3 slashStart, slashEnd;
    private static final List<Strike> strikes = new ArrayList<>();
    private static final Map<UUID, Pattern> patterns = new HashMap<>();
    private static final Map<UUID, Integer> hitCooldown = new HashMap<>();

    private enum Direction { LEFT, RIGHT, FORWARD, BACK }
    private record Pattern(Direction direction, int streak, int age) {}
    private record Strike(Vec3 pos, int ticks, double radius, boolean predicted) {
        Strike tick() { return new Strike(pos, ticks - 1, radius, predicted); }
    }

    private EasyBossPhaseThree() {}

    public static void initialize() {
        ServerTickEvents.END_SERVER_TICK.register(server -> tick());
    }

    public static void start(ServerLevel world, WitherBoss entity) {
        level = world;
        boss = entity;
        attackTimer = 60;
        attackIndex = 0;
        shockwaveTicks = singularityTicks = slashTicks = 0;
        arenaFloor = BossArena.getCenter(world, entity.blockPosition().below());
        strikes.clear();
        patterns.clear();
        hitCooldown.clear();
    }

    public static void stop() {
        level = null;
        boss = null;
        strikes.clear();
        patterns.clear();
        hitCooldown.clear();
        shockwaveTicks = singularityTicks = slashTicks = 0;
        arenaFloor = null;
    }

    public static void recordDash(ServerPlayer player, Vec3 movement) {
        if (boss == null || level == null || player.level() != level) return;
        Vec3 radial = player.position().subtract(boss.position());
        Vec3 forwardAxis = new Vec3(radial.x, 0, radial.z).normalize();
        Vec3 right = new Vec3(-forwardAxis.z, 0, forwardAxis.x);
        Vec3 flat = new Vec3(movement.x, 0, movement.z).normalize();
        if (flat.lengthSqr() < 0.01) return;
        double side = flat.dot(right);
        double forward = flat.dot(forwardAxis);
        Direction direction = Math.abs(side) > Math.abs(forward)
                ? (side < 0 ? Direction.LEFT : Direction.RIGHT)
                : (forward < 0 ? Direction.BACK : Direction.FORWARD);
        Pattern old = patterns.get(player.getUUID());
        int streak = old != null && old.direction() == direction && old.age() < 400
                ? old.streak() + 1 : 1;
        patterns.put(player.getUUID(), new Pattern(direction, streak, 0));
        if (streak >= 3) {
            strikes.add(new Strike(player.position().add(flat.scale(4.5)), 24, 4.0, true));
            player.sendSystemMessage(Component.literal("Easy Boss has learned your dash pattern!")
                    .withStyle(style -> style.withColor(0xFF55FF).withBold(true)));
            announce("I can predict your movements.");
            patterns.put(player.getUUID(), new Pattern(direction, 0, 0));
        }
    }

    private static void tick() {
        if (boss == null || level == null || !boss.isAlive() || boss.isRemoved()) {
            if (boss != null) stop();
            return;
        }
        patterns.replaceAll((id, value) -> new Pattern(value.direction(), value.streak(), value.age() + 1));
        patterns.values().removeIf(value -> value.age() > 400);
        hitCooldown.replaceAll((id, ticks) -> ticks - 1);
        hitCooldown.values().removeIf(ticks -> ticks <= 0);

        ServerPlayer target = nearestPlayer();
        if (target != null) {
            boss.setTarget(target);
            Vec3 delta = target.position().subtract(boss.position());
            Vec3 horizontal = new Vec3(delta.x, 0, delta.z);
            if (horizontal.lengthSqr() > 4) {
                Vec3 motion = horizontal.normalize().scale(0.24);
                boss.setDeltaMovement(motion.x, Math.max(-0.12, Math.min(0.12, delta.y * 0.04)), motion.z);
            }
        }

        tickStrikes();
        tickShockwave();
        tickSingularity();
        tickSlash();

        if (--attackTimer <= 0) {
            attackIndex = (attackIndex + 1) % 5;
            switch (attackIndex) {
                case 0 -> divineJudgment(target);
                case 1 -> worldbreaker();
                case 2 -> lightningStorm(target);
                case 3 -> singularity();
                case 4 -> finalCut(target);
            }
            attackTimer = 100;
        }
    }

    private static ServerPlayer nearestPlayer() {
        ServerPlayer nearest = null;
        double distance = 120 * 120;
        for (ServerPlayer player : level.getServer().getPlayerList().getPlayers()) {
            if (player.level() != level || !player.isAlive() || player.isSpectator()) continue;
            double candidate = player.distanceToSqr(boss);
            if (candidate < distance) { distance = candidate; nearest = player; }
        }
        return nearest;
    }

    private static void divineJudgment(ServerPlayer target) {
        if (target == null) return;
        strikes.add(new Strike(target.position(), 40, 5.5, false));
        announce("DIVINE JUDGMENT! Escape the marked area!");
        level.playSound(null, target.blockPosition(), SoundEvents.BEACON_ACTIVATE, SoundSource.HOSTILE, 3, 0.5F);
    }

    private static void worldbreaker() {
        arenaFloor = BossArena.getCenter(level, boss.blockPosition().below());
        shockwaveTicks = 36;
        shockwaveRadius = 0.8;
        announce("WORLDBREAKER! Jump over the expanding shockwave!");
        level.playSound(null, boss.blockPosition(), SoundEvents.WITHER_SPAWN, SoundSource.HOSTILE, 4, 0.45F);
    }

    private static void lightningStorm(ServerPlayer target) {
        if (target == null) return;
        Vec3 p = target.position();
        strikes.add(new Strike(p, 32, 4, false));
        strikes.add(new Strike(p.add(6, 0, 4), 42, 4, false));
        strikes.add(new Strike(p.add(-6, 0, -4), 52, 4, false));
        announce("DIVINE LIGHTNING! Keep moving!");
    }

    private static void singularity() {
        singularityTicks = 60;
        announce("SINGULARITY! Escape the pull before it collapses!");
        level.playSound(null, boss.blockPosition(), SoundEvents.END_PORTAL_SPAWN, SoundSource.HOSTILE, 3, 0.6F);
    }

    private static void finalCut(ServerPlayer target) {
        if (target == null) return;
        Vec3 direction = target.position().subtract(boss.position()).normalize();
        slashStart = boss.position().add(0, 1, 0);
        slashEnd = slashStart.add(direction.scale(42));
        slashTicks = 28;
        announce("FINAL CUT! Dash sideways to avoid the blade!");
        level.playSound(null, boss.blockPosition(), SoundEvents.WITHER_SHOOT, SoundSource.HOSTILE, 3, 0.4F);
    }

    private static void tickStrikes() {
        if (strikes.isEmpty()) return;
        List<Strike> pending = new ArrayList<>();
        for (Strike strike : strikes) {
            Strike next = strike.tick();
            if (next.ticks() > 0) {
                pending.add(next);
                level.sendParticles(strike.predicted() ? ParticleTypes.SOUL_FIRE_FLAME : ParticleTypes.END_ROD,
                        strike.pos().x, strike.pos().y + 0.15, strike.pos().z,
                        10, strike.radius() * 0.45, 0.08, strike.radius() * 0.45, 0.01);
                continue;
            }
            level.sendParticles(ParticleTypes.EXPLOSION, strike.pos().x, strike.pos().y + 0.5, strike.pos().z,
                    8, 1, 0.5, 1, 0.1);
            level.sendParticles(ParticleTypes.FLAME, strike.pos().x, strike.pos().y + 0.5, strike.pos().z,
                    90, strike.radius() * 0.5, 1, strike.radius() * 0.5, 0.05);
            for (ServerPlayer player : level.getServer().getPlayerList().getPlayers()) {
                if (player.level() == level && player.isAlive()
                        && player.position().distanceTo(strike.pos()) <= strike.radius())
                    hit(player, strike.predicted() ? 650 : 900, strike.predicted() ? "Predicted dash strike" : "Divine Judgment");
            }
            level.playSound(null, BlockPos.containing(strike.pos()), SoundEvents.LIGHTNING_BOLT_THUNDER,
                    SoundSource.HOSTILE, 5, 0.55F);
        }
        strikes.clear();
        strikes.addAll(pending);
    }

    private static void tickShockwave() {
        if (shockwaveTicks <= 0 || arenaFloor == null) return;
        // arenaFloor is the bedrock platform block; render one block above its surface.
        double floorY = arenaFloor.getY() + 1.04D;
        double centerX = arenaFloor.getX() + 0.5D;
        double centerZ = arenaFloor.getZ() + 0.5D;
        shockwaveRadius = Math.min(50.0D, shockwaveRadius + 1.42D);
        for (int i = 0; i < 144; i++) {
            double angle = Math.PI * 2.0D * i / 144.0D;
            double x = centerX + Math.cos(angle) * shockwaveRadius;
            double z = centerZ + Math.sin(angle) * shockwaveRadius;
            level.sendParticles(ParticleTypes.SONIC_BOOM, x, floorY + 0.15D, z, 1, 0, 0, 0, 0);
            level.sendParticles(ParticleTypes.FLAME, x, floorY, z, 2, 0.08D, 0.03D, 0.08D, 0.005D);
            level.sendParticles(ParticleTypes.CLOUD, x, floorY + 0.05D, z, 1, 0.12D, 0.02D, 0.12D, 0.01D);
        }
        for (ServerPlayer player : level.getServer().getPlayerList().getPlayers()) {
            if (player.level() != level || !player.isAlive() || !player.onGround()) continue;
            if (player.getY() > floorY + 1.35D) continue;
            double dx = player.getX() - centerX;
            double dz = player.getZ() - centerZ;
            double distance = Math.sqrt(dx * dx + dz * dz);
            if (Math.abs(distance - shockwaveRadius) < 1.65D) hit(player, 1, "Worldbreaker");
        }
        if (--shockwaveTicks <= 0) {
            shockwaveRadius = 0;
            arenaFloor = null;
        }
    }

    private static void tickSingularity() {
        if (singularityTicks <= 0) return;
        for (ServerPlayer player : level.getServer().getPlayerList().getPlayers()) {
            if (player.level() != level || !player.isAlive()) continue;
            Vec3 delta = boss.position().subtract(player.position());
            double distance = delta.length();
            if (distance > 2 && distance < 34) {
                player.setDeltaMovement(player.getDeltaMovement().add(delta.normalize().scale(0.22)));
                player.connection.send(new net.minecraft.network.protocol.game.ClientboundSetEntityMotionPacket(player));
                level.sendParticles(ParticleTypes.PORTAL, player.getX(), player.getY() + 0.8, player.getZ(),
                        5, 0.3, 0.5, 0.3, 0.2);
            }
        }
        if (--singularityTicks == 0) {
            level.sendParticles(ParticleTypes.EXPLOSION_EMITTER, boss.getX(), boss.getY(), boss.getZ(), 1, 0, 0, 0, 0);
            for (ServerPlayer player : level.getServer().getPlayerList().getPlayers())
                if (player.level() == level && player.isAlive() && player.distanceTo(boss) < 12)
                    hit(player, 1000, "Singularity collapse");
        }
    }

    private static void tickSlash() {
        if (slashTicks <= 0 || slashStart == null || slashEnd == null) return;
        Vec3 line = slashEnd.subtract(slashStart);
        double lengthSquared = line.lengthSqr();
        for (int i = 0; i <= 50; i++) {
            Vec3 point = slashStart.add(line.scale(i / 50.0));
            level.sendParticles(ParticleTypes.CRIT, point.x, point.y, point.z, 2, 0.15, 0.15, 0.15, 0.02);
        }
        if (--slashTicks == 0) {
            for (ServerPlayer player : level.getServer().getPlayerList().getPlayers()) {
                if (player.level() != level || !player.isAlive()) continue;
                Vec3 point = player.position().add(0, 0.9, 0);
                double t = Math.max(0, Math.min(1, point.subtract(slashStart).dot(line) / lengthSquared));
                if (point.distanceTo(slashStart.add(line.scale(t))) < 2.2) hit(player, 1000, "Final Cut");
            }
            slashStart = slashEnd = null;
        }
    }

    private static void hit(ServerPlayer player, float damage, String reason) {
        if (hitCooldown.containsKey(player.getUUID())) return;
        hitCooldown.put(player.getUUID(), 12);
        // Phase 3 attacks are one-hit kills, ignoring armor, Defense, Resistance, and max Health.
        player.hurtServer(level, level.damageSources().genericKill(), 1_000_000_000.0F);
        player.sendSystemMessage(Component.literal(reason + "!").withStyle(style -> style.withColor(0xFF5555)));
    }

    private static void announce(String message) {
        level.getServer().getPlayerList().broadcastSystemMessage(
                Component.literal("EASY BOSS: " + message)
                        .withStyle(style -> style.withColor(0xAA00AA).withBold(true)), false);
    }
}
