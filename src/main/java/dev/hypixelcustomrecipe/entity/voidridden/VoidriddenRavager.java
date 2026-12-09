package dev.hypixelcustomrecipe.entity.voidridden;

import dev.hypixelcustomrecipe.SkyblockAdvancements;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.item.FallingBlockEntity;
import net.minecraft.world.entity.monster.Ravager;
import net.minecraft.world.entity.player.Player;
import net.minecraft.network.chat.Component;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;

public final class VoidriddenRavager extends Ravager {
    private boolean summonedReinforcements;

    public VoidriddenRavager(EntityType<? extends Ravager> type, Level level) {
        super(type, level);
        setHealth(getMaxHealth());
    }

    @Override
    public boolean hurtServer(ServerLevel level, DamageSource source, float amount) {
        boolean hit = source.getEntity() instanceof Player
                || source.getDirectEntity() instanceof Player;
        boolean accepted = super.hurtServer(level, source, amount);

        // The first player hit calls in a pack of 100 ordinary Ravagers.
        if (accepted && source.getEntity() instanceof net.minecraft.server.level.ServerPlayer attacker) {
            SkyblockAdvancements.beginRavagerFight(this, attacker);
        }
        if (accepted && hit && !summonedReinforcements) {
            summonedReinforcements = true;
            for (int i = 0; i < 100; i++) {
                double angle = (Math.PI * 2.0 * i) / 100.0;
                double radius = 4.0 + (i % 3) * 1.5;
                Ravager minion = net.minecraft.world.entity.EntityTypes.RAVAGER.create(level, EntitySpawnReason.MOB_SUMMONED);
                if (minion == null) {
                    continue;
                }
                minion.snapTo(
                        getX() + Math.cos(angle) * radius,
                        getY(),
                        getZ() + Math.sin(angle) * radius,
                        (float) (angle * 180.0 / Math.PI),
                        0.0F
                );
                level.addFreshEntity(minion);
            }
        }
        return accepted;
    }

    @Override
    public void tick() {
        super.tick();
        if (level().isClientSide() || !(level() instanceof ServerLevel serverLevel)) return;

        // The void laser is always active and rotates independently of the Ravager's facing.
        VoidRavagerLaserManager.tick(this, serverLevel);

        if (tickCount % 100 != 0 || !(getTarget() instanceof Player target) || !target.isAlive()) {
            return;
        }

        // Drop a 3x3 formation of damaging iron blocks over the target.
        BlockPos center = target.blockPosition();
        for (int x = -1; x <= 1; x++) {
            for (int z = -1; z <= 1; z++) {
                BlockPos spawnPos = center.offset(x, 8, z);
                FallingBlockEntity ironBlock = FallingBlockEntity.fall(
                        serverLevel, spawnPos, Blocks.IRON_BLOCK.defaultBlockState()
                );
                ironBlock.setHurtsEntities(8.0F, 40);
                ironBlock.setCustomName(Component.literal("hypixel_voidridden_iron_block"));
                ironBlock.setCustomNameVisible(false);
                ironBlock.disableDrop();
            }
        }
    }
}
