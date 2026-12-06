package dev.hypixelcustomrecipe.entity.voidridden;

import net.minecraft.server.level.ServerLevel;
import dev.hypixelcustomrecipe.NecronEncounter;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.particles.PowerParticleOption;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.AreaEffectCloud;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.projectile.hurtingprojectile.DragonFireball;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.HitResult;

public final class VoidballEntity extends DragonFireball {
    public VoidballEntity(EntityType<? extends DragonFireball> type, Level level) {
        super(type, level);
    }

    @Override
    protected void onHit(HitResult hitResult) {
        if (level() instanceof ServerLevel serverLevel) {
            if (hitResult instanceof EntityHitResult entityHit
                    && entityHit.getEntity() instanceof LivingEntity target) {
                if (getOwner() instanceof LivingEntity owner) {
                    target.hurtServer(serverLevel, serverLevel.damageSources().mobAttack(owner), 500.0F);
                } else {
                    target.hurtServer(serverLevel, serverLevel.damageSources().generic(), 500.0F);
                }
                // Necron's Voidridden wave should still deal its hit damage, but not
                // apply the long-lasting Void status effect during the boss encounter.
                if (!NecronEncounter.isActive()) {
                    VoidriddenEffects.applyVoid(target, 10);
                }
            }

            // Leave a tiny dragon-breath cloud. Its radius is consumed by one
            // bottle interaction, so each fireball yields at most one bottle.
            AreaEffectCloud cloud = new AreaEffectCloud(serverLevel, hitResult.getLocation().x, hitResult.getLocation().y, hitResult.getLocation().z);
            cloud.setOwner(getOwner() instanceof LivingEntity owner ? owner : null);
            cloud.setCustomName(Component.literal("hypixel_voidridden_dragon_breath"));
            cloud.setCustomParticle(PowerParticleOption.create(ParticleTypes.DRAGON_BREATH, 1.0F));
            cloud.setRadius(0.5F);
            cloud.setRadiusOnUse(-0.5F);
            cloud.setDuration(600);
            cloud.setWaitTime(0);
            serverLevel.addFreshEntity(cloud);
        }

        // This projectile uses the dragon-fireball appearance, but deliberately
        // has no vanilla explosion so it cannot damage terrain.
        if (!level().isClientSide()) {
            discard();
        }
    }
}
