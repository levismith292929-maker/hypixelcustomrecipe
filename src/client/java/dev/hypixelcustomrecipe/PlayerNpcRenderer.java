package dev.hypixelcustomrecipe;

import dev.hypixelcustomrecipe.entity.playernpc.PlayerNpcEntities;
import net.minecraft.client.renderer.entity.EntityRenderers;
import net.minecraft.client.renderer.entity.ZombieRenderer;

/** Client renderer registration for the first player-NPC implementation stage. */
public final class PlayerNpcRenderer {
    private PlayerNpcRenderer() {}

    public static void initialize() {
        EntityRenderers.register(PlayerNpcEntities.PLAYER, ZombieRenderer::new);
    }
}
