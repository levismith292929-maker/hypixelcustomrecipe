package dev.hypixelcustomrecipe.entity.voidridden;

import dev.hypixelcustomrecipe.SkyblockPlayerState;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/** Permanent rotating kill-beam emitted by every living Voidridden Ravager. */
public final class VoidRavagerLaserManager {
    private static final double LASER_LENGTH = 40.0D;
    private static final double LASER_RADIUS = 0.38D;
    private static final double PARTICLE_SPACING = 0.65D;
    private static final double ROTATION_PER_TICK = 0.04D;

    private VoidRavagerLaserManager() {}

    public static void tick(VoidriddenRavager ravager, ServerLevel level) {
        if (!ravager.isAlive()) return;

        // This angle is based on world age/entity ID, never the Ravager's body yaw.
        double angle = level.getGameTime() * ROTATION_PER_TICK + ravager.getId() * 0.731D;
        Vec3 start = new Vec3(ravager.getX(), ravager.getY() + 0.55D, ravager.getZ());
        Vec3 direction = new Vec3(Math.cos(angle), 0.0D, Math.sin(angle));
        Vec3 end = start.add(direction.scale(LASER_LENGTH));

        if ((level.getGameTime() & 1L) == 0L) {
            emitLaser(level, start, direction);
        }
        killPlayersTouchingLaser(level, start, direction, end);
    }

    private static void emitLaser(ServerLevel level, Vec3 start, Vec3 direction) {
        int samples = (int) Math.ceil(LASER_LENGTH / PARTICLE_SPACING);
        for (int i = 0; i <= samples; i++) {
            Vec3 point = start.add(direction.scale(Math.min(LASER_LENGTH, i * PARTICLE_SPACING)));
            level.sendParticles(ParticleTypes.REVERSE_PORTAL,
                    point.x, point.y, point.z, 2, 0.035D, 0.035D, 0.035D, 0.0D);
            level.sendParticles(ParticleTypes.SOUL_FIRE_FLAME,
                    point.x, point.y, point.z, 1, 0.025D, 0.025D, 0.025D, 0.0D);
        }
    }

    private static void killPlayersTouchingLaser(ServerLevel level, Vec3 start, Vec3 direction, Vec3 end) {
        AABB search = new AABB(
                Math.min(start.x, end.x), start.y - 1.0D, Math.min(start.z, end.z),
                Math.max(start.x, end.x), start.y + 2.0D, Math.max(start.z, end.z)
        ).inflate(1.0D);

        int samples = (int) Math.ceil(LASER_LENGTH / 0.35D);
        for (ServerPlayer player : level.getEntitiesOfClass(ServerPlayer.class, search)) {
            if (!player.isAlive() || player.getY() > start.y + LASER_RADIUS) continue;
            AABB bounds = player.getBoundingBox();
            boolean touching = false;
            for (int i = 0; i <= samples; i++) {
                Vec3 point = start.add(direction.scale(Math.min(LASER_LENGTH, i * 0.35D)));
                AABB beamSection = new AABB(
                        point.x - LASER_RADIUS, point.y - LASER_RADIUS, point.z - LASER_RADIUS,
                        point.x + LASER_RADIUS, point.y + LASER_RADIUS, point.z + LASER_RADIUS
                );
                if (bounds.intersects(beamSection)) {
                    touching = true;
                    break;
                }
            }
            if (touching) {
                // Bypass Defense, armor, and the normal per-hit cap: contact is lethal.
                SkyblockPlayerState state = SkyblockPlayerState.get(player);
                boolean defeated = state.applyTrueDamage(state.maximumHealth() / 10.0F + 1.0F);
                if (defeated) {
                    player.setHealth(0.0F);
                    player.die(level.damageSources().fellOutOfWorld());
                }
            }
        }
    }
}
