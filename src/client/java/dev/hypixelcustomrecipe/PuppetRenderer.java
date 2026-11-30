package dev.hypixelcustomrecipe;

import dev.hypixelcustomrecipe.entity.puppet.PuppetEntities;
import net.minecraft.client.renderer.entity.EndermanRenderer;
import net.minecraft.client.renderer.entity.EntityRenderers;
import net.minecraft.client.renderer.entity.state.EndermanRenderState;
import net.minecraft.resources.Identifier;

public final class PuppetRenderer {
    private PuppetRenderer() {}
    public static void initialize() {
        EntityRenderers.register(PuppetEntities.PUPPET, context -> new EndermanRenderer(context) {
            @Override
            public Identifier getTextureLocation(EndermanRenderState state) {
                return Identifier.fromNamespaceAndPath("hypixel",
                        "textures/entity/puppet/puppet_enderman_boss.png");
            }
        });
    }
}
