package dev.hypixelcustomrecipe;

import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.player.Player;


/**
 * Replaces the abrupt local-player disappearance on death with a short,
 * quiet dissolve before vanilla's death screen appears.
 */
public final class PlayerDeathDissolve {
    private static final int DURATION_TICKS = 20;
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
        }

        // Hide the player briefly before the normal death screen.
        // Keep the player's current camera perspective and spawn no particles.
        player.setInvisible(true);

        elapsedTicks++;
        if (elapsedTicks >= DURATION_TICKS) {
            // Keep the player hidden until the normal death/respawn flow replaces them.
            elapsedTicks = DURATION_TICKS;
        }
    }
}
