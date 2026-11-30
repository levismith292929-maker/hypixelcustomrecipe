package dev.hypixelcustomrecipe.entity.puppet;

import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.monster.EnderMan;
import net.minecraft.world.level.Level;

/** The Puppet boss entity. Its encounter AI is driven by PuppetEncounter. */
public final class PuppetEntity extends EnderMan {
    public PuppetEntity(EntityType<? extends EnderMan> type, Level level) {
        super(type, level);
        setNoAi(true);
        setPersistenceRequired();
    }
}
