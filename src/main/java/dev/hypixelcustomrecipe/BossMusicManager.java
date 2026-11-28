package dev.hypixelcustomrecipe;

import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.protocol.game.ClientboundSoundPacket;
import net.minecraft.network.protocol.game.ClientboundStopSoundPacket;
import net.minecraft.resources.Identifier;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Plays the matching boss theme for the duration of each normal Wither Trial boss fight.
 * Long tracks are replayed at their measured duration and stopped when the encounter clears.
 */
public final class BossMusicManager {
    private static final String NAMESPACE = "hypixel";

    public static final Track MAXOR = register("boss.maxor", 3197);
    public static final Track STORM = register("boss.storm", 7016);
    public static final Track GOLDOR = register("boss.goldor", 5711);
    public static final Track NECRON = register("boss.necron", 6116);

    private static final Map<Identifier, ActiveTrack> ACTIVE = new HashMap<>();

    private BossMusicManager() {
    }

    private static Track register(String path, int durationTicks) {
        Identifier id = Identifier.fromNamespaceAndPath(NAMESPACE, path);
        SoundEvent event = Registry.register(
                BuiltInRegistries.SOUND_EVENT,
                id,
                SoundEvent.createVariableRangeEvent(id)
        );
        return new Track(id, event, durationTicks);
    }

    public static void initialize() {
        ServerTickEvents.END_SERVER_TICK.register(BossMusicManager::tick);
    }

    public static void start(ServerLevel level, Track track, BlockPos position) {
        MinecraftServer server = level.getServer();
        stopAll(server);

        BlockPos soundPosition = position.immutable();
        ActiveTrack active = new ActiveTrack(level, track, soundPosition);
        ACTIVE.put(track.id(), active);
        play(active);
    }

    public static void stop(MinecraftServer server, Track track) {
        ACTIVE.remove(track.id());
        if (server == null) return;

        ClientboundStopSoundPacket packet = new ClientboundStopSoundPacket(track.id(), SoundSource.MUSIC);
        for (ServerPlayer player : server.getPlayerList().getPlayers()) {
            player.connection.send(packet);
        }
    }

    private static void stopAll(MinecraftServer server) {
        for (ActiveTrack active : new ArrayList<>(ACTIVE.values())) {
            stop(server, active.track);
        }
    }

    private static void tick(MinecraftServer server) {
        for (ActiveTrack active : ACTIVE.values()) {
            if (active.level.getServer() != server) continue;
            if (--active.ticksUntilReplay <= 0) {
                play(active);
                active.ticksUntilReplay = active.track.durationTicks();
            }
        }
    }

    private static void play(ActiveTrack active) {
        BlockPos pos = active.position;
        ClientboundSoundPacket packet = new ClientboundSoundPacket(
                Holder.direct(active.track.event()),
                SoundSource.MUSIC,
                pos.getX() + 0.5D,
                pos.getY() + 0.5D,
                pos.getZ() + 0.5D,
                1.0F,
                1.0F,
                active.level.getRandom().nextLong()
        );
        for (ServerPlayer player : active.level.getServer().getPlayerList().getPlayers()) {
            if (player.level() == active.level) {
                player.connection.send(packet);
            }
        }
    }

    public record Track(Identifier id, SoundEvent event, int durationTicks) {
    }

    private static final class ActiveTrack {
        private final ServerLevel level;
        private final Track track;
        private final BlockPos position;
        private int ticksUntilReplay;

        private ActiveTrack(ServerLevel level, Track track, BlockPos position) {
            this.level = level;
            this.track = track;
            this.position = position;
            this.ticksUntilReplay = track.durationTicks();
        }
    }
}
