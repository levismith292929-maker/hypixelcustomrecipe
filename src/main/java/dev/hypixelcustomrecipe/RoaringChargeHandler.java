package dev.hypixelcustomrecipe;

import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.player.PlayerBlockBreakEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.boss.enderdragon.EndCrystal;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.level.block.Blocks;

import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/** Server-authoritative mana drain and beam for the DARK Roaring armor set. */
public final class RoaringChargeHandler {
    private static final int MANA_PER_TICK = 20;
    private static final double BEAM_RANGE = 64.0D;
    private static final double BEAM_RADIUS = 0.8D;
    private static final Map<UUID, ChargeState> CHARGING = new ConcurrentHashMap<>();

    private RoaringChargeHandler() {}

    public static void initialize() {
        PayloadTypeRegistry.serverboundPlay().register(RoaringChargePayload.TYPE, RoaringChargePayload.CODEC);
        ServerPlayNetworking.registerGlobalReceiver(RoaringChargePayload.TYPE,
                (payload, context) -> handleInput(context.player(), payload.charging()));

        // Death markers are skeleton skull blocks. Survival players cannot mine
        // them; creative players retain normal block-breaking permissions.
        PlayerBlockBreakEvents.BEFORE.register((world, player, pos, state, blockEntity) ->
                !state.is(Blocks.SKELETON_SKULL) || player.getAbilities().instabuild);

        ServerTickEvents.END_SERVER_TICK.register(server -> {
            for (ServerPlayer player : server.getPlayerList().getPlayers()) {
                ChargeState state = CHARGING.get(player.getUUID());
                if (state == null) continue;
                if (!player.isAlive() || !ModArmorItems.isWearingFullDarkRoaringSet(player)) {
                    CHARGING.remove(player.getUUID());
                    continue;
                }
                if (!state.fullyCharged) {
                    int amount = Math.min(MANA_PER_TICK, SkyblockPlayerState.get(player).mana().currentMana());
                    SkyblockPlayerState.get(player).mana().spend(amount);
                    SkyblockPlayerState.get(player).mana().setRegenerationDelay(40);
                    if (SkyblockPlayerState.get(player).mana().currentMana() <= 0) {
                        state.fullyCharged = true;
                        player.sendSystemMessage(Component.literal("CHARGE FULL — release Right Click to fire!")
                                .withStyle(style -> style.withColor(0xAA55FF).withBold(true)));
                        ((ServerLevel) player.level()).playSound(null, player.blockPosition(), SoundEvents.BEACON_ACTIVATE,
                                SoundSource.PLAYERS, 1.0F, 0.7F);
                    }
                }
            }
            CHARGING.keySet().removeIf(id -> server.getPlayerList().getPlayer(id) == null);
        });

        ServerLifecycleEvents.SERVER_STOPPING.register(server -> CHARGING.clear());
    }

    private static void handleInput(ServerPlayer player, boolean charging) {
        UUID id = player.getUUID();
        if (charging) {
            if (!ModArmorItems.isWearingFullDarkRoaringSet(player)) return;
            if (CHARGING.containsKey(id)) return;
            if (SkyblockPlayerState.get(player).mana().currentMana() <= 0) {
                player.sendSystemMessage(Component.literal("You need Mana to charge this ability."));
                return;
            }
            CHARGING.put(id, new ChargeState());
            player.sendSystemMessage(Component.literal("Charging... 20 Mana/tick")
                    .withStyle(style -> style.withColor(0xAA55FF)));
            return;
        }

        ChargeState state = CHARGING.remove(id);
        if (state == null) return;
        if (!ModArmorItems.isWearingFullDarkRoaringSet(player)) return;
        if (state.fullyCharged) {
            fireBeam(player);
        } else {
            player.sendSystemMessage(Component.literal("Charge cancelled. The drained Mana is not refunded.")
                    .withStyle(style -> style.withColor(0xFF5555)));
        }
    }

    private static void fireBeam(ServerPlayer player) {
        ServerLevel level = (ServerLevel) player.level();
        Vec3 start = player.getEyePosition();
        Vec3 direction = player.getLookAngle().normalize();
        Vec3 requestedEnd = start.add(direction.scale(BEAM_RANGE));
        HitResult blockHit = level.clip(new ClipContext(start, requestedEnd,
                ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, player));
        Vec3 end = blockHit.getType() == HitResult.Type.MISS ? requestedEnd : blockHit.getLocation();

        AABB search = new AABB(
                Math.min(start.x, end.x), Math.min(start.y, end.y), Math.min(start.z, end.z),
                Math.max(start.x, end.x), Math.max(start.y, end.y), Math.max(start.z, end.z)
        ).inflate(BEAM_RADIUS + 1.0D);

        Vec3 beamSegment = end.subtract(start);
        double beamLengthSquared = beamSegment.lengthSqr();
        for (EndCrystal crystal : level.getEntitiesOfClass(EndCrystal.class, search,
                GoldorEncounter::isShieldCrystal)) {
            Vec3 crystalCenter = crystal.getBoundingBox().getCenter();
            double projection = beamLengthSquared <= 1.0E-8 ? 0.0D
                    : Math.max(0.0D, Math.min(1.0D, crystalCenter.subtract(start).dot(beamSegment) / beamLengthSquared));
            Vec3 closest = start.add(beamSegment.scale(projection));
            if (crystalCenter.distanceToSqr(closest) <= (BEAM_RADIUS + 0.5D) * (BEAM_RADIUS + 0.5D)) {
                GoldorEncounter.damageShieldCrystal(crystal, 50_000.0D, player);
            }
        }

        for (LivingEntity target : level.getEntitiesOfClass(LivingEntity.class, search,
                entity -> entity != player && entity.isAlive()
                        && !MaxorEncounter.isMaxor(entity)
                        && !GoldorEncounter.isGoldor(entity)
                        && !StormEncounter.isStorm(entity)
                        && !NecronEncounter.isNecron(entity))) {
            Vec3 center = target.getBoundingBox().getCenter();
            Vec3 segment = end.subtract(start);
            double lengthSquared = segment.lengthSqr();
            double projection = lengthSquared <= 1.0E-8 ? 0.0D
                    : Math.max(0.0D, Math.min(1.0D, center.subtract(start).dot(segment) / lengthSquared));
            Vec3 closest = start.add(segment.scale(projection));
            double radius = BEAM_RADIUS + target.getBbWidth() * 0.5D;
            if (center.distanceToSqr(closest) <= radius * radius) {
                net.minecraft.core.BlockPos deathPos = target instanceof ServerPlayer
                        ? net.minecraft.core.BlockPos.containing(target.getX(), target.getY(), target.getZ())
                        : null;
                target.setHealth(0.0F);
                target.die(level.damageSources().playerAttack(player));
                if (deathPos != null) {
                    // Leave a permanent skeleton-skull marker where a player died.
                    level.setBlockAndUpdate(deathPos, Blocks.SKELETON_SKULL.defaultBlockState());
                }
            }
        }

        double distance = start.distanceTo(end);
        int samples = Math.max(1, (int) (distance / 0.4D));
        for (int i = 0; i <= samples; i++) {
            Vec3 point = start.add(end.subtract(start).scale(i / (double) samples));
            level.sendParticles(ParticleTypes.END_ROD, point.x, point.y, point.z,
                    2, 0.025D, 0.025D, 0.025D, 0.0D);
            level.sendParticles(ParticleTypes.SOUL_FIRE_FLAME, point.x, point.y, point.z,
                    1, 0.02D, 0.02D, 0.02D, 0.0D);
        }
        level.playSound(null, player.blockPosition(), SoundEvents.BEACON_POWER_SELECT,
                SoundSource.PLAYERS, 2.0F, 0.5F);
        player.sendSystemMessage(Component.literal("DARKNESS RELEASED")
                .withStyle(style -> style.withColor(0xAA55FF).withBold(true)));
    }

    private static final class ChargeState {
        private boolean fullyCharged;
    }
}
