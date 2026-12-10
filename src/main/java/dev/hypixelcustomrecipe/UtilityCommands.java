package dev.hypixelcustomrecipe;

import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.minecraft.commands.Commands;
import net.minecraft.network.chat.Component;

/** Short and full player command aliases for the main SkyBlock menus. */
public final class UtilityCommands {
    private UtilityCommands() {}

    public static void initialize() {
        CommandRegistrationCallback.EVENT.register((dispatcher, registryAccess, environment) -> {
            dispatcher.register(Commands.literal("wardrobe").executes(ctx -> {
                WardrobeHandler.open(ctx.getSource().getPlayerOrException()); return 1;
            }));
            dispatcher.register(Commands.literal("wr").executes(ctx -> {
                WardrobeHandler.open(ctx.getSource().getPlayerOrException()); return 1;
            }));
            dispatcher.register(Commands.literal("bz").executes(ctx -> {
                SkyblockMenuHandler.openBazaar(ctx.getSource().getPlayerOrException()); return 1;
            }));
            dispatcher.register(Commands.literal("sell").executes(ctx -> {
                SkyblockMenuHandler.openSell(ctx.getSource().getPlayerOrException()); return 1;
            }));
            dispatcher.register(Commands.literal("accessorybag").executes(ctx -> {
                AccessoryBag.open(ctx.getSource().getPlayerOrException()); return 1;
            }));
            dispatcher.register(Commands.literal("ab").executes(ctx -> {
                AccessoryBag.open(ctx.getSource().getPlayerOrException()); return 1;
            }));
            dispatcher.register(Commands.literal("adv").executes(ctx -> {
                SkyblockMenuHandler.openAdvancements(ctx.getSource().getPlayerOrException(), 0, false);
                return 1;
            }));
            dispatcher.register(Commands.literal("tutorial").executes(ctx -> {
                SkyblockPlayerState.get(ctx.getSource().getPlayerOrException()).sendTutorial(
                        ctx.getSource().getPlayerOrException());
                return 1;
            }));
        });
    }
}
