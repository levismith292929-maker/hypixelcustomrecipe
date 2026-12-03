package dev.hypixelcustomrecipe.entity.playernpc;

import com.mojang.brigadier.Command;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.minecraft.commands.Commands;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EntitySpawnReason;

/** Summoning command for the player-like NPC. */
public final class PlayerNpcCommand {
    private PlayerNpcCommand() {}

    public static void initialize() {
        CommandRegistrationCallback.EVENT.register((dispatcher, registryAccess, environment) ->
                dispatcher.register(Commands.literal("summon")
                        .then(Commands.literal("hypixel:player")
                                .executes(context -> {
                                    ServerPlayer player = context.getSource().getPlayerOrException();
                                    var npc = PlayerNpcEntities.PLAYER.create(
                                            player.level(), EntitySpawnReason.COMMAND);
                                    if (npc == null) {
                                        context.getSource().sendFailure(Component.literal(
                                                "Could not create the player NPC."));
                                        return 0;
                                    }
                                    npc.snapTo(player.getX() + 1.5D, player.getY(), player.getZ(),
                                            player.getYRot(), 0.0F);
                                    npc.setCustomName(Component.literal("Player"));
                                    npc.setCustomNameVisible(true);
                                    if (!player.level().addFreshEntity(npc)) {
                                        context.getSource().sendFailure(Component.literal(
                                                "Could not spawn the player NPC here."));
                                        return 0;
                                    }
                                    context.getSource().sendSuccess(
                                            () -> Component.literal("Spawned a neutral player NPC."),
                                            false);
                                    return Command.SINGLE_SUCCESS;
                                }))));
    }
}
