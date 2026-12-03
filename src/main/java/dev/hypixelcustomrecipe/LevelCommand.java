package dev.hypixelcustomrecipe;

import com.mojang.brigadier.arguments.IntegerArgumentType;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.minecraft.commands.Commands;
import net.minecraft.commands.arguments.EntityArgument;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;

/** Admin command for setting SkyBlock levels through normal category XP. */
public final class LevelCommand {
    private LevelCommand() {}

    public static void initialize() {
        CommandRegistrationCallback.EVENT.register((dispatcher, registryAccess, environment) ->
                dispatcher.register(Commands.literal("level")
                        .requires(source -> source.getEntity() instanceof ServerPlayer player
                                && source.getServer().getPlayerList().isOp(player.nameAndId()))
                        .then(Commands.argument("level", IntegerArgumentType.integer(0, 100000))
                                .executes(context -> {
                                    ServerPlayer target = context.getSource().getPlayerOrException();
                                    int desired = IntegerArgumentType.getInteger(context, "level");
                                    setLevel(target, desired);
                                    context.getSource().sendSuccess(() -> Component.literal(
                                            "Your SkyBlock level is now " + targetStateLevel(target) + "."), false);
                                    return 1;
                                }))
                        .then(Commands.argument("player", EntityArgument.player())
                                .then(Commands.argument("level", IntegerArgumentType.integer(0, 100000))
                                        .executes(context -> {
                                            ServerPlayer target = EntityArgument.getPlayer(context, "player");
                                            int desired = IntegerArgumentType.getInteger(context, "level");
                                            setLevel(target, desired);
                                            context.getSource().sendSuccess(() -> Component.literal(
                                                    target.getGameProfile().name() + "'s SkyBlock level is now "
                                                            + targetStateLevel(target) + "."), true);
                                            return 1;
                                        })))));
    }

    private static void setLevel(ServerPlayer player, int desired) {
        SkyblockPlayerState.get(player).awardCategoryExperienceUntilLevel(player, desired);
    }

    private static int targetStateLevel(ServerPlayer player) {
        return SkyblockPlayerState.get(player).level();
    }
}
