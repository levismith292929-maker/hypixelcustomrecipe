package dev.hypixelcustomrecipe;

import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.phys.Vec3;
import net.minecraft.core.Rotations;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Creates short-lived, player-shaped armor echoes behind players wearing the
 * complete Roaring set. These are actual humanoid armor-stand silhouettes,
 * not particle bursts.
 */
public final class RoaringArmorHandler {
    private static final Map<UUID, Vec3> LAST_POSITIONS = new HashMap<>();
    private static final List<ArmorStand> ECHOES = new ArrayList<>();

    private RoaringArmorHandler() {}

    public static void initialize() {
        ServerTickEvents.END_SERVER_TICK.register(server -> {
            // Fade old silhouettes quickly so the trail remains a streak, not a crowd.
            Iterator<ArmorStand> iterator = ECHOES.iterator();
            while (iterator.hasNext()) {
                ArmorStand echo = iterator.next();
                if (!echo.isAlive() || echo.tickCount >= 27) {
                    echo.discard();
                    iterator.remove();
                }
            }

            for (ServerLevel level : server.getAllLevels()) {
                for (ServerPlayer player : level.players()) {
                    UUID id = player.getUUID();
                    if (!ModArmorItems.isWearingFullRoaringSet(player) || !player.isAlive()) {
                        LAST_POSITIONS.remove(id);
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
                    // Three offset copies produce the layered, dragged-out afterimage in the reference.
                    for (int echoIndex = 0; echoIndex < 3; echoIndex++) {
                        double distance = 0.38D + echoIndex * 0.34D;
                        // Shift the whole trail off-center so it sweeps diagonally past the player
                        // instead of beginning as a stack directly behind their back.
                        double side = 0.42D + echoIndex * 0.16D;
                        double sideX = -backZ * side;
                        double sideZ = backX * side;
                        Vec3 position = new Vec3(
                                previous.x + backX * distance + sideX,
                                previous.y + (echoIndex * 0.025D),
                                previous.z + backZ * distance + sideZ
                        );
                        spawnEcho(level, player, position, backX, backZ, echoIndex);
                    }
                }
            }
        });
    }

    private static void spawnEcho(ServerLevel level, ServerPlayer player, Vec3 position,
                                  double backX, double backZ, int echoIndex) {
        ArmorStand echo = new ArmorStand(level, position.x, position.y, position.z);
        echo.setPos(position.x, position.y, position.z);
        echo.setYRot(player.getYRot());
        echo.setYHeadRot(player.getYHeadRot());
        echo.setNoGravity(true);
        echo.setInvisible(true);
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
        ECHOES.add(echo);
    }
}
