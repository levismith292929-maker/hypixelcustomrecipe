package dev.hypixelcustomrecipe;

import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.arguments.LongArgumentType;
import com.mojang.brigadier.arguments.StringArgumentType;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.minecraft.commands.Commands;
import net.minecraft.network.chat.Component;
import net.minecraft.ChatFormatting;
import net.minecraft.server.level.ServerPlayer;

/** Player controls for exact Bazaar quantity and unit-price entry. */
public final class BazaarCommand {
    private BazaarCommand() {}

    public static void initialize() {
        CommandRegistrationCallback.EVENT.register((dispatcher, registryAccess, environment) ->
                dispatcher.register(Commands.literal("bazaar")
                        .then(Commands.literal("amount")
                                .then(Commands.argument("amount", IntegerArgumentType.integer(1, 2304))
                                        .executes(context -> {
                                            ServerPlayer player = context.getSource().getPlayerOrException();
                                            int amount = IntegerArgumentType.getInteger(context, "amount");
                                            SkyblockPlayerState.get(player).recordMafiaBazaarAmount(amount);
                                            SkyblockMenuHandler.setBazaarAmount(player, amount);
                                            player.sendSystemMessage(Component.literal("Bazaar amount set to " + amount + ".")
                                                    .withStyle(ChatFormatting.GREEN));
                                            return 1;
                                        })))
                        .then(Commands.literal("price")
                                .then(Commands.argument("coins", LongArgumentType.longArg(1L))
                                        .executes(context -> {
                                            ServerPlayer player = context.getSource().getPlayerOrException();
                                            long price = LongArgumentType.getLong(context, "coins");
                                            SkyblockPlayerState.get(player).recordMafiaBazaarPrice(player, price);
                                            SkyblockMenuHandler.setBazaarPrice(player, price);
                                            player.sendSystemMessage(Component.literal("Bazaar unit price set to "
                                                    + String.format(java.util.Locale.ROOT, "%,d", price) + " coins.")
                                                    .withStyle(ChatFormatting.GREEN));
                                            return 1;
                                        })))
                        .then(Commands.literal("search")
                                .then(Commands.argument("item_name", StringArgumentType.greedyString())
                                        .executes(context -> {
                                            ServerPlayer player = context.getSource().getPlayerOrException();
                                            String query = StringArgumentType.getString(context, "item_name");
                                            SkyblockMenuHandler.setBazaarSearch(player, query);
                                            player.sendSystemMessage(Component.literal(query.equalsIgnoreCase("clear")
                                                    ? "Bazaar search cleared." : "Searching Bazaar for: " + query)
                                                    .withStyle(ChatFormatting.GREEN));
                                            return 1;
                                        })))
                        .executes(context -> {
                            context.getSource().sendSuccess(() -> Component.literal(
                                    "Use /bazaar amount <1-2304>, /bazaar price <coins>, or /bazaar search <item name> while viewing the Bazaar."), false);
                            return 1;
                        })));
    }
}