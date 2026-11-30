package dev.hypixelcustomrecipe.entity.puppet;

import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.monster.EnderMan;
import net.minecraft.world.level.Level;

/** The Puppet boss entity. Its encounter AI is driven by PuppetEncounter. */
public final class PuppetEntity extends EnderMan {
    private static final EntityDataAccessor<Integer> DATA_PUPPET_ANIMATION =
            SynchedEntityData.defineId(PuppetEntity.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Integer> DATA_PUPPET_ANIMATION_START =
            SynchedEntityData.defineId(PuppetEntity.class, EntityDataSerializers.INT);

    public PuppetEntity(EntityType<? extends EnderMan> type, Level level) {
        super(type, level);
        setNoAi(true);
        setPersistenceRequired();
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        super.defineSynchedData(builder);
        builder.define(DATA_PUPPET_ANIMATION, 0);
        builder.define(DATA_PUPPET_ANIMATION_START, 0);
    }

    public void setPuppetAnimation(int animation) {
        entityData.set(DATA_PUPPET_ANIMATION, animation);
        entityData.set(DATA_PUPPET_ANIMATION_START, tickCount);
    }

    public int getPuppetAnimation() {
        return entityData.get(DATA_PUPPET_ANIMATION);
    }

    public float getPuppetAnimationTime(float partialTick) {
        return Math.max(0.0F, (tickCount + partialTick
                - entityData.get(DATA_PUPPET_ANIMATION_START)) / 20.0F);
    }
}