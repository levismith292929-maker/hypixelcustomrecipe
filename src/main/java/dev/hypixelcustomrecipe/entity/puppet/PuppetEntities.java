package dev.hypixelcustomrecipe.entity.puppet;

import net.fabricmc.fabric.api.object.builder.v1.entity.FabricDefaultAttributeRegistry;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.monster.EnderMan;

public final class PuppetEntities {
    public static final EntityType<PuppetEntity> PUPPET = register("puppet", 0.6F, 2.9F);
    public static final EntityType<PuppetEntity> PUPPET_HAND = register("puppet_hand", 0.8F, 1.2F);
    private PuppetEntities() {}

    private static EntityType<PuppetEntity> register(String name, float width, float height) {
        ResourceKey<EntityType<?>> key = ResourceKey.create(Registries.ENTITY_TYPE,
                Identifier.fromNamespaceAndPath("hypixel", name));
        return Registry.register(BuiltInRegistries.ENTITY_TYPE, key,
                EntityType.Builder.of(PuppetEntity::new, MobCategory.MISC)
                        .sized(width, height).clientTrackingRange(10).build(key));
    }

    public static void initialize() {
        var attributes = EnderMan.createAttributes()
                .add(Attributes.MAX_HEALTH, 1024.0D)
                .add(Attributes.MOVEMENT_SPEED, 0.0D)
                .add(Attributes.ATTACK_DAMAGE, 0.0D)
                .add(Attributes.KNOCKBACK_RESISTANCE, 1.0D);
        FabricDefaultAttributeRegistry.register(PUPPET, attributes);
        FabricDefaultAttributeRegistry.register(PUPPET_HAND, attributes);
    }
}
