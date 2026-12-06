package dev.hypixelcustomrecipe;

import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;
import net.minecraft.core.Rotations;
import net.minecraft.network.protocol.game.ClientboundRemoveEntitiesPacket;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.HashSet;
import java.util.UUID;

/**
 * Creates short-lived, player-shaped armor echoes behind players wearing the
 * complete Roaring set. These are actual humanoid armor-stand silhouettes,
 * not particle bursts.
 */
public final class RoaringArmorHandler {
    private static final Map<UUID, Vec3> LAST_POSITIONS = new HashMap<>();
    private static final List<ArmorStand> ECHOES = new ArrayList<>();
    private static final List<PendingEcho> PENDING_ECHOES = new ArrayList<>();
    private static final int SPAWN_DELAY_TICKS = 2;
    private static final Map<UUID, UUID> ECHO_OWNERS = new HashMap<>();

    private RoaringArmorHandler() {}

    public static void initialize() {
        ServerTickEvents.END_SERVER_TICK.register(server -> {
            // Spawn afterimages two ticks after the player passes, keeping them out of the camera.
            Iterator<PendingEcho> pendingIterator = PENDING_ECHOES.iterator();
            while (pendingIterator.hasNext()) {
                PendingEcho pending = pendingIterator.next();
                if (--pending.ticksRemaining <= 0) {
                    spawnEcho(pending.level, pending.player, pending.position,
                            pending.backX, pending.backZ, pending.echoIndex);
                    pendingIterator.remove();
                }
            }

            // Fade old silhouettes quickly so the trail remains a streak, not a crowd.
            Iterator<ArmorStand> iterator = ECHOES.iterator();
            while (iterator.hasNext()) {
                ArmorStand echo = iterator.next();
                if (!echo.isAlive() || echo.tickCount >= 27) {
                    echo.discard();
                    ECHO_OWNERS.remove(echo.getUUID());
                    iterator.remove();
                }
            }

            // A victim can only be hit once per server tick, even when several
            // overlapping afterimages from the same trail touch them.
            Set<UUID> damagedThisTick = new HashSet<>();
            for (ArmorStand echo : ECHOES) {
                if (!(echo.level() instanceof ServerLevel echoLevel)) continue;
                UUID ownerId = ECHO_OWNERS.get(echo.getUUID());
                if (ownerId == null) continue;
                ServerPlayer owner = echoLevel.getServer().getPlayerList().getPlayer(ownerId);
                // Keep the server-side stand visible to other players. Its owner
                // receives a remove packet immediately after it spawns (see below).
                if (owner != null) {
                    echo.setInvisible(false);
                }
                for (LivingEntity victim : echoLevel.getEntitiesOfClass(
                        LivingEntity.class, echo.getBoundingBox().inflate(0.08D),
                        candidate -> candidate.isAlive()
                                && !(candidate instanceof ArmorStand)
                                && !(candidate instanceof Player && candidate.getUUID().equals(ownerId))
                                && !candidate.getUUID().equals(ownerId)
                                && !damagedThisTick.contains(candidate.getUUID()))) {
                    damagedThisTick.add(victim.getUUID());
                    if (victim instanceof ServerPlayer targetPlayer) {
                        SkyblockPlayerState state = SkyblockPlayerState.get(targetPlayer);
                        int maximumHealth = state.maximumHealth();
                        if (maximumHealth <= 0) continue;
                        // Player custom Health uses ten points per damage unit.
                        boolean killed = state.applyTrueDamage(Math.max(0.1F, maximumHealth * 0.001F));
                        state.markCombat();
                        if (killed) {
                            targetPlayer.die(owner != null
                                    ? targetPlayer.damageSources().playerAttack(owner)
                                    : targetPlayer.damageSources().generic());
                        }
                    } else {
                        // Mob targets take 1% of their maximum health as direct trail damage.
                        float damage = Math.max(0.1F, victim.getMaxHealth() * 0.01F);
                        victim.hurtServer(echoLevel,
                                owner != null ? echoLevel.damageSources().playerAttack(owner)
                                        : echoLevel.damageSources().generic(),
                                damage);
                    }
                }
            }

            for (ServerLevel level : server.getAllLevels()) {
                for (ServerPlayer player : level.players()) {
                    UUID id = player.getUUID();
                    if (!ModArmorItems.isWearingFullRoaringSet(player) || !player.isAlive()) {
                        LAST_POSITIONS.remove(id);
                        PENDING_ECHOES.removeIf(pending -> pending.player.getUUID().equals(id));
                        continue;
                    }

                    Vec3 current = player.position();
                    Vec3 previous = LAST_POSITIONS.put(id, current);
                    if (previous == null) continue;

                    Vec3 movement = current.subtract(previous);
                    double horizontalLength = Math.sqrt(movement.x * movement.x + movement.z * movement.z);
                    if (horizontalLength < 0.055D) continue;

                    double backX = -movement.x / horizontalLength;
                    double backZ = -movement.z / horizontalLength;
                    // Anchor the first afterimage exactly at the player's current position.
                    // The remaining silhouettes trail backward with a subtle sideways drift.
                    for (int echoIndex = 0; echoIndex < 3; echoIndex++) {
                        double distance = echoIndex * 0.34D;
                        double side = echoIndex * 0.16D;
                        double sideX = -backZ * side;
                        double sideZ = backX * side;
                        Vec3 position = new Vec3(
                                current.x + backX * distance + sideX,
                                current.y + (echoIndex * 0.025D),
                                current.z + backZ * distance + sideZ
                        );
                        PENDING_ECHOES.add(new PendingEcho(level, player, position,
                                backX, backZ, echoIndex, SPAWN_DELAY_TICKS));
                    }
                }
            }
        });
    }

    private static final class PendingEcho {
        private final ServerLevel level;
        private final ServerPlayer player;
        private final Vec3 position;
        private final double backX;
        private final double backZ;
        private final int echoIndex;
        private int ticksRemaining;

        private PendingEcho(ServerLevel level, ServerPlayer player, Vec3 position,
                            double backX, double backZ, int echoIndex, int ticksRemaining) {
            this.level = level;
            this.player = player;
            this.position = position;
            this.backX = backX;
            this.backZ = backZ;
            this.echoIndex = echoIndex;
            this.ticksRemaining = ticksRemaining;
        }
    }

    private static void spawnEcho(ServerLevel level, ServerPlayer player, Vec3 position,
                                  double backX, double backZ, int echoIndex) {
        ArmorStand echo = new ArmorStand(level, position.x, position.y, position.z);
        echo.setPos(position.x, position.y, position.z);
        echo.setYRot(player.getYRot());
        echo.setYHeadRot(player.getYHeadRot());
        echo.setNoGravity(true);
        echo.setInvisible(player.distanceTo(echo) < 0.2D);
        echo.setNoBasePlate(true);
        echo.setShowArms(true);
        echo.setInvulnerable(true);
        echo.setSilent(true);
        echo.setGlowingTag(true);
        echo.setCustomName(net.minecraft.network.chat.Component.literal("hypixel_roaring_echo"));
        echo.setCustomNameVisible(false);

        // Keep the silhouette close to the player's current movement pose.
        float lean = (float) Math.min(22.0D, Math.sqrt(backX * backX + backZ * backZ) * 12.0D);
        echo.setBodyPose(new Rotations(lean, 0.0F, 0.0F));
        echo.setLeftArmPose(new Rotations(-12.0F, 0.0F, -8.0F));
        echo.setRightArmPose(new Rotations(12.0F, 0.0F, 8.0F));
        echo.setLeftLegPose(new Rotations(8.0F + echoIndex * 5.0F, 0.0F, 0.0F));
        echo.setRightLegPose(new Rotations(-8.0F - echoIndex * 5.0F, 0.0F, 0.0F));

        for (EquipmentSlot slot : new EquipmentSlot[]{
                EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET
        }) {
            echo.setItemSlot(slot, player.getItemBySlot(slot).copy());
        }

        level.addFreshEntity(echo);
        // Hide this afterimage only from its owner. It remains visible to everyone
        // else and stays alive server-side for its mob-damage hitbox.
        player.connection.send(new ClientboundRemoveEntitiesPacket(echo.getId()));
        ECHOES.add(echo);
        ECHO_OWNERS.put(echo.getUUID(), player.getUUID());
    }
}
