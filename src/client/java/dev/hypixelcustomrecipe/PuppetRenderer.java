package dev.hypixelcustomrecipe;

import dev.hypixelcustomrecipe.entity.puppet.PuppetEntities;
import dev.hypixelcustomrecipe.entity.puppet.PuppetEntity;
import net.minecraft.client.renderer.entity.EndermanRenderer;
import net.minecraft.client.renderer.entity.EntityRenderers;
import net.minecraft.client.renderer.entity.state.EndermanRenderState;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.monster.EnderMan;

public final class PuppetRenderer {
    private PuppetRenderer() {}

    public static void initialize() {
        EntityRenderers.register(PuppetEntities.PUPPET, context -> new EndermanRenderer(context) {
            {
                this.model = new PuppetModel();
            }

            @Override
            public EndermanRenderState createRenderState() {
                return new PuppetRenderState();
            }

            @Override
            public void extractRenderState(EnderMan entity, EndermanRenderState state, float partialTick) {
                super.extractRenderState(entity, state, partialTick);
                if (entity instanceof PuppetEntity puppet && state instanceof PuppetRenderState puppetState) {
                    puppetState.animation = puppet.getPuppetAnimation();
                    puppetState.animationTime = puppet.getPuppetAnimationTime(partialTick);
                }
            }

            @Override
            public Identifier getTextureLocation(EndermanRenderState state) {
                return Identifier.fromNamespaceAndPath("hypixel",
                        "textures/entity/puppet/puppet_enderman_boss.png");
            }
        });

        EntityRenderers.register(PuppetEntities.PUPPET_HAND, context -> new EndermanRenderer(context) {
            {
                this.model = new PuppetHandModel();
            }

            @Override
            public Identifier getTextureLocation(EndermanRenderState state) {
                return Identifier.fromNamespaceAndPath("hypixel",
                        "textures/entity/puppet/snatch_hand.png");
            }
        });
    }
}