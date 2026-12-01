package dev.hypixelcustomrecipe;

import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.phys.Vec3;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/** Cosmetic movement afterimages for players wearing the complete Roaring set. */
public final class RoaringArmorHandler {
    private static final Map<UUID, Vec3> LAST_POSITIONS = new HashMap<>();

    private RoaringArmorHandler() {}

    public static void initialize() {
        ServerTickEvents.END_SERVER_TICK.register(server -> {
            for (ServerLevel level : server.getAllLevels()) {
                for (ServerPlayer player : level.players()) {
                    UUID id = player.getUUID();
                    if (!ModArmorItems.isWearingFullRoaringSet(player) || !player.isAlive()) {
                        LAST_POSITIONS.remove(id);
                        continue;
                    }

                    Vec3 current = player.position();
                    Vec3 previous = LAST_POSITIONS.put(id, current);
                    if (previous == null) continue;

                    Vec3 movement = current.subtract(previous);
                    double horizontalLength = Math.sqrt(movement.x * movement.x + movement.z * movement.z);
                    if (horizontalLength < 0.035D) continue;

                    // Three offset echoes make the trail look like the layered streaks in the reference.
                    double perpendicularX = -movement.z / horizontalLength;
                    double perpendicularZ = movement.x / horizontalLength;
                    int samples = Math.min(8, Math.max(2, (int) Math.ceil(movement.length() / 0.20D)));
                    for (int sample = 0; sample <= samples; sample++) {
                        double t = sample / (double) samples;
                        double x = previous.x + movement.x * t;
                        double y = previous.y + movement.y * t;
                        double z = previous.z + movement.z * t;
                        for (int echo = -1; echo <= 1; echo++) {
                            double offset = echo * 0.19D;
                            double px = x + perpendicularX * offset;
                            double pz = z + perpendicularZ * offset;
                            level.sendParticles(ParticleTypes.END_ROD, px, y + 0.85D, pz,
                                    1, 0.015D, 0.16D, 0.015D, 0.0D);
                            if ((sample + echo) % 2 == 0) {
                                level.sendParticles(ParticleTypes.PORTAL, px, y + 1.35D, pz,
                                        1, 0.035D, 0.20D, 0.035D, 0.01D);
                            }
                        }
                    }
                }
            }
        });
    }
}
