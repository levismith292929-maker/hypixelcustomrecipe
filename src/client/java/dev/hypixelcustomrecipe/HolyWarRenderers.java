package dev.hypixelcustomrecipe;

import dev.hypixelcustomrecipe.entity.holy.HolyWarEntities;
import net.minecraft.client.renderer.entity.EntityRenderers;
import net.minecraft.client.renderer.entity.ZombieRenderer;

/**
 * Registers the vanilla zombie renderer for the custom Holy War zombie entity types.
 * Custom entity types do not inherit the renderer registration of their vanilla parent.
 */
public final class HolyWarRenderers {
    private HolyWarRenderers() {
    }

    public static void initialize() {
        EntityRenderers.register(HolyWarEntities.HOLY_CRUSADER, ZombieRenderer::new);
        EntityRenderers.register(HolyWarEntities.HOLY_TRIBUTE, ZombieRenderer::new);
    }
}
