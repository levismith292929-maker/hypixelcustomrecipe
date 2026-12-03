package dev.hypixelcustomrecipe;

import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.world.entity.player.Player;

import java.util.Random;

/**
 * Replaces the abrupt local-player disappearance on death with a short,
 * monochrome ash/dust dissolve before vanilla's death screen appears.
 */
public final class PlayerDeathDissolve {
    private static final int DURATION_TICKS = 20;
    private static final int PARTICLES_PER_TICK = 12;
    private static final Random RANDOM = new Random();

    private static int elapsedTicks = -1;
    private static Player dissolvingPlayer;

    private PlayerDeathDissolve() {
    }

    public static void initialize() {
        ClientTickEvents.END_CLIENT_TICK.register(PlayerDeathDissolve::tick);
    }

    private static void tick(Minecraft client) {
        Player player = client.player;
        if (player == null || client.level == null) {
            elapsedTicks = -1;
            dissolvingPlayer = null;
            return;
        }

        if (player.getHealth() > 0.0F) {
            if (dissolvingPlayer == player) {
                player.setInvisible(false);
            }
            elapsedTicks = -1;
            dissolvingPlayer = null;
            return;
        }

        if (elapsedTicks < 0 || dissolvingPlayer != player) {
            elapsedTicks = 0;
            dissolvingPlayer = player;
            client.options.setCameraType(CameraType.THIRD_PERSON_FRONT);
        }

        // Hide the model while ordinary ash particles carry the dissolve effect.
        player.setInvisible(true);

        double centerX = player.getX();
        double centerY = player.getY() + player.getBbHeight() * 0.48;
        double centerZ = player.getZ();

        for (int i = 0; i < PARTICLES_PER_TICK; i++) {
            double angle = RANDOM.nextDouble() * Math.PI * 2.0;
            double radius = 0.08 + RANDOM.nextDouble() * 0.38;
            double x = centerX + Math.cos(angle) * radius;
            double y = centerY + (RANDOM.nextDouble() - 0.5) * player.getBbHeight();
            double z = centerZ + Math.sin(angle) * radius;

            double vx = Math.cos(angle) * (0.015 + RANDOM.nextDouble() * 0.035);
            double vy = 0.015 + RANDOM.nextDouble() * 0.045;
            double vz = Math.sin(angle) * (0.015 + RANDOM.nextDouble() * 0.035);

            client.level.addParticle(ParticleTypes.ASH, x, y, z, vx, vy, vz);
        }

        elapsedTicks++;
        if (elapsedTicks >= DURATION_TICKS) {
            // Keep the player hidden until the normal death/respawn flow replaces them.
            elapsedTicks = DURATION_TICKS;
        }
    }
}
