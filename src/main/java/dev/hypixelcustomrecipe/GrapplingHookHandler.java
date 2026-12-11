package dev.hypixelcustomrecipe;

import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/** Server-authoritative block grappling for the custom Grappling Hook. */
public final class GrapplingHookHandler {
    private static final double RANGE = 32.0D;
    private static final int COOLDOWN_TICKS = 15;
    private static final int MAX_PULL_TICKS = 60;
    private static final Map<UUID, GrappleState> ACTIVE = new ConcurrentHashMap<>();
    private static final Map<UUID, Integer> COOLDOWNS = new ConcurrentHashMap<>();

    private GrapplingHookHandler() {}

    public static void initialize() {
        ServerTickEvents.END_SERVER_TICK.register(server -> {
            for (ServerPlayer player : server.getPlayerList().getPlayers()) {
                UUID id = player.getUUID();
                int cooldown = COOLDOWNS.getOrDefault(id, 0);
                if (cooldown > 1) COOLDOWNS.put(id, cooldown - 1);
                else if (cooldown == 1) COOLDOWNS.remove(id);

                GrappleState state = ACTIVE.get(id);
                if (state != null) tickPull(player, state);
            }
            ACTIVE.keySet().removeIf(id -> server.getPlayerList().getPlayer(id) == null);
            COOLDOWNS.keySet().removeIf(id -> server.getPlayerList().getPlayer(id) == null);
        });
        ServerLifecycleEvents.SERVER_STOPPING.register(server -> {
            ACTIVE.clear();
            COOLDOWNS.clear();
        });
    }

    public static void use(ServerPlayer player) {
        UUID id = player.getUUID();
        if (COOLDOWNS.getOrDefault(id, 0) > 0) return;

        ServerLevel level = (ServerLevel) player.level();
        Vec3 start = player.getEyePosition();
        Vec3 end = start.add(player.getLookAngle().normalize().scale(RANGE));
        BlockHitResult hit = level.clip(new ClipContext(start, end,
                ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, player));
        if (hit.getType() != HitResult.Type.BLOCK) return;

        Vec3 target = hit.getLocation();
        if (target.distanceToSqr(player.position()) < 4.0D) return;

        ACTIVE.put(id, new GrappleState(level, hit.getBlockPos(), target));
        COOLDOWNS.put(id, COOLDOWN_TICKS);
        level.playSound(null, player.blockPosition(), SoundEvents.FISHING_BOBBER_THROW,
                SoundSource.PLAYERS, 0.9F, 1.15F);
    }

    private static void tickPull(ServerPlayer player, GrappleState grapple) {
        if (!player.isAlive() || player.level() != grapple.level
                || grapple.level.getBlockState(grapple.blockPos)
                .getCollisionShape(grapple.level, grapple.blockPos).isEmpty()
                || grapple.remainingTicks-- <= 0) {
            ACTIVE.remove(player.getUUID());
            return;
        }

        Vec3 pullFrom = player.position().add(0.0D, player.getBbHeight() * 0.5D, 0.0D);
        Vec3 offset = grapple.target.subtract(pullFrom);
        double distance = offset.length();
        if (distance <= 1.6D) {
            ACTIVE.remove(player.getUUID());
            grapple.level.playSound(null, player.blockPosition(), SoundEvents.FISHING_BOBBER_RETRIEVE,
                    SoundSource.PLAYERS, 0.55F, 1.25F);
            return;
        }

        Vec3 direction = offset.scale(1.0D / distance);
        double strength = Math.min(1.35D, 0.28D + distance * 0.055D);
        Vec3 velocity = player.getDeltaMovement().scale(0.42D).add(direction.scale(strength));
        player.setDeltaMovement(velocity);
        player.connection.send(new net.minecraft.network.protocol.game.ClientboundSetEntityMotionPacket(player));
        player.fallDistance = 0.0F;

        // A few small hook sparks make the tether's endpoint easy to track without
        // creating a dense particle beam.
        if ((grapple.remainingTicks & 1) == 0) {
            grapple.level.sendParticles(ParticleTypes.CRIT,
                    grapple.target.x, grapple.target.y, grapple.target.z,
                    1, 0.03D, 0.03D, 0.03D, 0.0D);
        }
    }

    private static final class GrappleState {
        private final ServerLevel level;
        private final BlockPos blockPos;
        private final Vec3 target;
        private int remainingTicks = MAX_PULL_TICKS;

        private GrappleState(ServerLevel level, BlockPos blockPos, Vec3 target) {
            this.level = level;
            this.blockPos = blockPos.immutable();
            this.target = target;
        }
    }
}
