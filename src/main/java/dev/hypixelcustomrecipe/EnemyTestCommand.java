package dev.hypixelcustomrecipe;

import com.mojang.brigadier.arguments.StringArgumentType;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.minecraft.commands.Commands;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;

/** Test command for spawning an individual fixed-health twin variant. */
public final class EnemyTestCommand {
    private EnemyTestCommand() {}

    public static void initialize() {
        CommandRegistrationCallback.EVENT.register((dispatcher, registryAccess, environment) ->
                dispatcher.register(Commands.literal("enemy")
                        .requires(source -> source.getEntity() instanceof ServerPlayer player
                                && source.getServer().getPlayerList().isOp(player.nameAndId()))
                        .then(Commands.literal("summon")
                                .then(Commands.literal("twin")
                                        .then(Commands.argument("mob", StringArgumentType.word())
                                                .executes(context -> {
                                                    ServerPlayer player = context.getSource().getPlayerOrException();
                                                    String id = StringArgumentType.getString(context, "mob");
                                                    if (!EnemyHealthScaling.summonTwin(player, id)) {
                                                        context.getSource().sendFailure(Component.literal(
                                                                "Unknown or unsupported hostile mob: " + id));
                                                        return 0;
                                                    }
                                                    context.getSource().sendSuccess(
                                                            () -> Component.literal("Summoned Twin " + id + "."),
                                                            false);
                                                    return 1;
                                                }))))));
    }
}
