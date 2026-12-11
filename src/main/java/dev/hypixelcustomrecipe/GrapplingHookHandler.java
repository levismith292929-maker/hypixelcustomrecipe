package dev.hypixelcustomrecipe;

import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.resources.Identifier;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.Display;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/** Server-authoritative block grappling for the custom Grappling Hook. */
public final class GrapplingHookHandler {
    private static final double RANGE = 20.0D;
    private static final int MANA_COST = 100;
    private static final int COOLDOWN_TICKS = 15;
    private static final int MAX_PULL_TICKS = 60;
    private static final double CHAIN_SPACING = 0.18D;
    private static final int MAX_CHAIN_DISPLAYS = 120;
    private static final Map<UUID, GrappleState> ACTIVE = new ConcurrentHashMap<>();
    private static final Map<UUID, Integer> COOLDOWNS = new ConcurrentHashMap<>();

    private GrapplingHookHandler() {}

    public static void initialize() {
        ServerTickEvents.END_SERVER_TICK.register(server -> {
            for (ServerPlayer player : server.getPlayerList().getPlayers()) {
                UUID id = player.getUUID();
                int cooldown = COOLDOWNS.getOrDefault(id, 0);
                if (cooldown > 1) COOLDOWNS.put(id, cooldown - 1);
                else if (cooldown == 1) COOLDOWNS.remove(id);

                GrappleState state = ACTIVE.get(id);
                if (state != null) tickPull(player, state);
            }
            ACTIVE.keySet().removeIf(id -> server.getPlayerList().getPlayer(id) == null);
            COOLDOWNS.keySet().removeIf(id -> server.getPlayerList().getPlayer(id) == null);
        });
        ServerLifecycleEvents.SERVER_STOPPING.register(server -> {
            for (GrappleState state : ACTIVE.values()) removeChain(state);
            ACTIVE.clear();
            COOLDOWNS.clear();
        });
    }

    public static int cooldownTicks(ServerPlayer player) {
        return COOLDOWNS.getOrDefault(player.getUUID(), 0);
    }

    public static void use(ServerPlayer player) {
        UUID id = player.getUUID();
        int remainingCooldown = COOLDOWNS.getOrDefault(id, 0);
        if (SkyblockAbilityHandler.showCooldownMessage(player, "Grappling Hook", remainingCooldown)) return;
        if (ACTIVE.containsKey(id)) {
            player.sendSystemMessage(net.minecraft.network.chat.Component.literal(
                    "Grappling Hook is already attached.").withStyle(style -> style.withColor(0x55AAFF)), true);
            return;
        }

        ServerLevel level = (ServerLevel) player.level();
        Vec3 start = player.getEyePosition();
        Vec3 end = start.add(player.getLookAngle().normalize().scale(RANGE));
        BlockHitResult hit = level.clip(new ClipContext(start, end,
                ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, player));
        if (hit.getType() != HitResult.Type.BLOCK) return;

        Vec3 target = hit.getLocation();
        if (target.distanceToSqr(player.position()) < 4.0D) return;

        SkyblockManaState mana = SkyblockPlayerState.get(player).mana();
        if (!mana.spend(MANA_COST)) {
            player.sendSystemMessage(net.minecraft.network.chat.Component.literal(
                    "You need 100 Mana to use the Grappling Hook.")
                    .withStyle(style -> style.withColor(0x55AAFF)));
            return;
        }
        mana.setRegenerationDelay(40);

        GrappleState grapple = new GrappleState(level, hit.getBlockPos(), target);
        ACTIVE.put(id, grapple);
        COOLDOWNS.put(id, COOLDOWN_TICKS);
        createChain(grapple, player.position().add(0.0D, player.getBbHeight() * 0.5D, 0.0D));
        level.playSound(null, player.blockPosition(), SoundEvents.FISHING_BOBBER_THROW,
                SoundSource.PLAYERS, 0.9F, 1.15F);
    }

    private static void tickPull(ServerPlayer player, GrappleState grapple) {
        if (!player.isAlive() || player.level() != grapple.level
                || grapple.level.getBlockState(grapple.blockPos)
                .getCollisionShape(grapple.level, grapple.blockPos).isEmpty()
                || grapple.remainingTicks-- <= 0) {
            stop(player, grapple);
            return;
        }

        Vec3 pullFrom = player.position().add(0.0D, player.getBbHeight() * 0.5D, 0.0D);
        updateChain(grapple, pullFrom);
        Vec3 offset = grapple.target.subtract(pullFrom);
        double distance = offset.length();
        if (distance <= 1.6D) {
            stop(player, grapple);
            grapple.level.playSound(null, player.blockPosition(), SoundEvents.FISHING_BOBBER_RETRIEVE,
                    SoundSource.PLAYERS, 0.55F, 1.25F);
            return;
        }

        Vec3 direction = offset.scale(1.0D / distance);
        double strength = Math.min(1.35D, 0.28D + distance * 0.055D);
        Vec3 velocity = player.getDeltaMovement().scale(0.42D).add(direction.scale(strength));
        player.setDeltaMovement(velocity);
        player.connection.send(new net.minecraft.network.protocol.game.ClientboundSetEntityMotionPacket(player));
        player.fallDistance = 0.0F;
    }

    private static void createChain(GrappleState grapple, Vec3 start) {
        Vec3 offset = grapple.target.subtract(start);
        double distance = offset.length();
        int count = Math.max(1, Math.min(MAX_CHAIN_DISPLAYS, (int) Math.ceil(distance / CHAIN_SPACING)));
        Direction.Axis axis = dominantAxis(offset);
        var chainBlock = BuiltInRegistries.BLOCK.getValue(Identifier.withDefaultNamespace("chain"));
        var chainState = chainBlock.defaultBlockState();
        if (chainState.hasProperty(BlockStateProperties.AXIS)) {
            chainState = chainState.setValue(BlockStateProperties.AXIS, axis);
        }
        for (int i = 1; i <= count; i++) {
            Display.BlockDisplay display = EntityTypes.BLOCK_DISPLAY.create(
                    grapple.level, EntitySpawnReason.TRIGGERED);
            if (display == null) continue;
            display.setBlockState(chainState);
            display.setPos(start.x + offset.x * (i / (double) (count + 1)),
                    start.y + offset.y * (i / (double) (count + 1)),
                    start.z + offset.z * (i / (double) (count + 1)));
            display.setNoGravity(true);
            display.setInvulnerable(true);
            display.setViewRange(4.0F);
            display.setInterpolationDuration(1);
            display.setTeleportDuration(1);
            display.setSilent(true);
            if (grapple.level.addFreshEntity(display)) grapple.chain.add(display);
            else display.discard();
        }
    }

    private static void updateChain(GrappleState grapple, Vec3 start) {
        int count = grapple.chain.size();
        if (count == 0) return;
        Vec3 offset = grapple.target.subtract(start);
        for (int i = 0; i < count; i++) {
            Display.BlockDisplay display = grapple.chain.get(i);
            if (!display.isRemoved()) {
                double fraction = (i + 1.0D) / (count + 1.0D);
                display.setPos(start.x + offset.x * fraction,
                        start.y + offset.y * fraction,
                        start.z + offset.z * fraction);
            }
        }
    }

    private static Direction.Axis dominantAxis(Vec3 direction) {
        double x = Math.abs(direction.x);
        double y = Math.abs(direction.y);
        double z = Math.abs(direction.z);
        if (x >= y && x >= z) return Direction.Axis.X;
        if (z >= x && z >= y) return Direction.Axis.Z;
        return Direction.Axis.Y;
    }

    private static void stop(ServerPlayer player, GrappleState grapple) {
        ACTIVE.remove(player.getUUID(), grapple);
        removeChain(grapple);
    }

    private static void removeChain(GrappleState grapple) {
        for (Display.BlockDisplay display : grapple.chain) display.discard();
        grapple.chain.clear();
    }

    private static final class GrappleState {
        private final ServerLevel level;
        private final BlockPos blockPos;
        private final Vec3 target;
        private final List<Display.BlockDisplay> chain = new ArrayList<>();
        private int remainingTicks = MAX_PULL_TICKS;

        private GrappleState(ServerLevel level, BlockPos blockPos, Vec3 target) {
            this.level = level;
            this.blockPos = blockPos.immutable();
            this.target = target;
        }
    }
}
