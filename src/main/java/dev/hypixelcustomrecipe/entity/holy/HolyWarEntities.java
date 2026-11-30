package dev.hypixelcustomrecipe.entity.holy;

import dev.hypixelcustomrecipe.HypixelCustomRecipe;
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
import net.minecraft.world.entity.monster.zombie.Zombie;
import net.minecraft.world.level.Level;

public final class HolyWarEntities {
    public static final EntityType<HolyCrusader> HOLY_CRUSADER = register(
            "holy_crusader", EntityType.Builder.of(HolyCrusader::new, MobCategory.MONSTER).sized(0.6F, 1.95F));
    public static final EntityType<HolyTribute> HOLY_TRIBUTE = register(
            "holy_tribute", EntityType.Builder.of(HolyTribute::new, MobCategory.MONSTER).sized(0.6F, 1.95F));

    private HolyWarEntities() {}

    private static <T extends Entity> EntityType<T> register(String name, EntityType.Builder<T> builder) {
        ResourceKey<EntityType<?>> key = ResourceKey.create(Registries.ENTITY_TYPE,
                Identifier.fromNamespaceAndPath(HypixelCustomRecipe.MOD_ID, name));
        return Registry.register(BuiltInRegistries.ENTITY_TYPE, key, builder.build(key));
    }

    public static void initialize() {
        FabricDefaultAttributeRegistry.register(HOLY_CRUSADER, Zombie.createAttributes()
                .add(Attributes.MAX_HEALTH, 1600.0D)
                .add(Attributes.MOVEMENT_SPEED, 0.345D)
                .add(Attributes.ATTACK_DAMAGE, 20.0D));
        FabricDefaultAttributeRegistry.register(HOLY_TRIBUTE, Zombie.createAttributes()
                .add(Attributes.MAX_HEALTH, 32000.0D)
                .add(Attributes.MOVEMENT_SPEED, 0.345D)
                .add(Attributes.ATTACK_DAMAGE, 20.0D)
                .add(Attributes.SCALE, 3.0D));
    }

    public static final class HolyCrusader extends Zombie {
        public HolyCrusader(EntityType<? extends Zombie> type, Level level) { super(type, level); }
    }

    public static final class HolyTribute extends Zombie {
        public HolyTribute(EntityType<? extends Zombie> type, Level level) { super(type, level); }
    }
}
