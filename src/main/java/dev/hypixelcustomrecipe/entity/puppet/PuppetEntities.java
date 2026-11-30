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
    public static final EntityType<PuppetEntity> PUPPET = register();
    private PuppetEntities() {}

    private static EntityType<PuppetEntity> register() {
        ResourceKey<EntityType<?>> key = ResourceKey.create(Registries.ENTITY_TYPE,
                Identifier.fromNamespaceAndPath("hypixel", "puppet"));
        return Registry.register(BuiltInRegistries.ENTITY_TYPE, key,
                EntityType.Builder.of(PuppetEntity::new, MobCategory.MONSTER)
                        .sized(0.6F, 2.9F).clientTrackingRange(10).build(key));
    }

    public static void initialize() {
        FabricDefaultAttributeRegistry.register(PUPPET, EnderMan.createAttributes()
                .add(Attributes.MAX_HEALTH, 1024.0D)
                .add(Attributes.MOVEMENT_SPEED, 0.0D)
                .add(Attributes.ATTACK_DAMAGE, 0.0D)
                .add(Attributes.KNOCKBACK_RESISTANCE, 1.0D));
    }
}
