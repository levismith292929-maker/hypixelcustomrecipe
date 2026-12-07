package dev.hypixelcustomrecipe;

import com.mojang.serialization.Codec;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.minecraft.ChatFormatting;
import net.minecraft.commands.Commands;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.SimpleMenuProvider;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.inventory.ChestMenu;
import net.minecraft.world.inventory.ContainerInput;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.ItemLore;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.level.saveddata.SavedDataType;
import net.minecraft.resources.RegistryOps;
import com.google.gson.JsonElement;
import com.google.gson.JsonParser;
import com.mojang.serialization.JsonOps;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Base64;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/** Persistent server-wide Auction House with offline seller payouts. */
public final class AuctionHouse extends SavedData {
    private record Auction(UUID id, UUID owner, long price, String stackData) {}
    private record Open(int menuId, List<UUID> slots) {}
    private static final Map<UUID, Open> OPEN = new ConcurrentHashMap<>();
    private static final Codec<AuctionHouse> CODEC = Codec.STRING.listOf().xmap(
            AuctionHouse::new, house -> {
                List<String> values = new ArrayList<>();
                house.auctions.forEach(a -> values.add("A|" + a.id() + "|" + a.owner() + "|" + a.price() + "|" + a.stackData()));
                house.pendingCoins.forEach((id, coins) -> values.add("C|" + id + "|" + coins));
                return values;
            });
    private static final SavedDataType<AuctionHouse> TYPE = new SavedDataType<>(
            Identifier.fromNamespaceAndPath(HypixelCustomRecipe.MOD_ID, "auction_house"),
            AuctionHouse::new, CODEC, null);
    private final List<Auction> auctions = new ArrayList<>();
    private final Map<UUID, Long> pendingCoins = new HashMap<>();

    private AuctionHouse() {}
    private AuctionHouse(List<String> encoded) {
        for (String value : encoded) {
            try {
                String[] p = value.split("\\|", -1);
                if (p.length == 5 && p[0].equals("A")) auctions.add(
                        new Auction(UUID.fromString(p[1]), UUID.fromString(p[2]), Math.max(1L, Long.parseLong(p[3])), p[4]));
                else if (p.length == 3 && p[0].equals("C")) pendingCoins.merge(
                        UUID.fromString(p[1]), Math.max(0L, Long.parseLong(p[2])), AuctionHouse::addSaturated);
            } catch (RuntimeException ignored) {}
        }
    }

    public static void initialize() {
        CommandRegistrationCallback.EVENT.register((dispatcher, access, environment) -> {
            dispatcher.register(Commands.literal("ah").executes(ctx -> {
                open(ctx.getSource().getPlayerOrException());
                return 1;
            }));
            dispatcher.register(Commands.literal("auctionhouse").executes(ctx -> {
                open(ctx.getSource().getPlayerOrException());
                return 1;
            }));
            dispatcher.register(Commands.literal("ahp")
                    .then(Commands.argument("price", com.mojang.brigadier.arguments.LongArgumentType.longArg(1L))
                            .executes(ctx -> {
                                ServerPlayer player = ctx.getSource().getPlayerOrException();
                                long price = com.mojang.brigadier.arguments.LongArgumentType.getLong(ctx, "price");
                                boolean listed = get((ServerLevel) player.level()).create(player, price);
                                player.sendSystemMessage(Component.literal(listed
                                        ? "Auction listed for " + String.format(java.util.Locale.ROOT, "%,d", price) + " coins."
                                        : "Hold an item to auction, and make sure the price is valid.")
                                        .withStyle(listed ? ChatFormatting.GREEN : ChatFormatting.RED));
                                return listed ? 1 : 0;
                            })));
        });
        ServerPlayConnectionEvents.JOIN.register((handler, sender, server) ->
                get(server.overworld()).claimCoins(handler.player));
    }

    private static AuctionHouse get(ServerLevel level) {
        MinecraftServer server = level.getServer();
        return server.overworld().getDataStorage().computeIfAbsent(TYPE);
    }

    private static long addSaturated(long a, long b) {
        return a > Long.MAX_VALUE - b ? Long.MAX_VALUE : a + b;
    }

    private boolean create(ServerPlayer player, long price) {
        ItemStack held = player.getMainHandItem();
        if (held.isEmpty() || price <= 0) return false;
        try {
            var ops = RegistryOps.create(JsonOps.INSTANCE, player.registryAccess());
            JsonElement json = ItemStack.CODEC.encodeStart(ops, held.copy()).getOrThrow();
            String data = Base64.getEncoder().encodeToString(json.toString().getBytes(StandardCharsets.UTF_8));
            auctions.add(new Auction(UUID.randomUUID(), player.getUUID(), price, data));
            held.shrink(held.getCount());
            setDirty();
            return true;
        } catch (RuntimeException exception) {
            player.sendSystemMessage(Component.literal("That item could not be serialized for auction.").withStyle(ChatFormatting.RED));
            return false;
        }
    }

    private void claimCoins(ServerPlayer player) {
        Long amount = pendingCoins.remove(player.getUUID());
        if (amount == null || amount <= 0) return;
        SkyblockPlayerState.get(player).addCoins(player, amount);
        setDirty();
        player.sendSystemMessage(Component.literal("Auction House offline sales collected: "
                + String.format(java.util.Locale.ROOT, "%,d", amount) + " coins.")
                .withStyle(ChatFormatting.GOLD));
    }

    private static ItemStack decode(ServerPlayer player, String data) {
        try {
            String json = new String(Base64.getDecoder().decode(data), StandardCharsets.UTF_8);
            return ItemStack.CODEC.parse(RegistryOps.create(JsonOps.INSTANCE, player.registryAccess()),
                    JsonParser.parseString(json)).result().orElse(ItemStack.EMPTY);
        } catch (RuntimeException exception) {
            return ItemStack.EMPTY;
        }
    }

    private static void open(ServerPlayer player) {
        AuctionHouse house = get((ServerLevel) player.level());
        List<Auction> active = house.auctions.stream().sorted(Comparator.comparingLong(Auction::price)).toList();
        SimpleContainer menu = new SimpleContainer(54) {
            @Override public boolean canPlaceItem(int slot, ItemStack stack) { return false; }
        };
        ItemStack pane = new ItemStack(BuiltInRegistries.ITEM.getValue(Identifier.parse("minecraft:black_stained_glass_pane")));
        pane.set(DataComponents.CUSTOM_NAME, Component.literal(" "));
        for (int i = 0; i < 54; i++) menu.setItem(i, pane.copy());
        List<UUID> slotIds = new ArrayList<>();
        for (int i = 0; i < Math.min(45, active.size()); i++) {
            Auction auction = active.get(i);
            ItemStack icon = decode(player, auction.stackData());
            if (icon.isEmpty()) continue;
            List<Component> lore = new ArrayList<>(icon.getOrDefault(DataComponents.LORE, new ItemLore(List.of())).lines());
            lore.add(Component.literal(" "));
            lore.add(Component.literal("Seller: " + playerName(player, auction.owner())).withStyle(ChatFormatting.GRAY));
            lore.add(Component.literal("Buy It Now: " + String.format(java.util.Locale.ROOT, "%,d", auction.price()) + " coins").withStyle(ChatFormatting.GOLD));
            lore.add(Component.literal("Click to purchase").withStyle(ChatFormatting.YELLOW));
            icon.set(DataComponents.LORE, new ItemLore(lore));
            menu.setItem(i, icon);
            slotIds.add(auction.id());
        }
        ItemStack close = new ItemStack(Items.BARRIER);
        close.set(DataComponents.CUSTOM_NAME, Component.literal("Close").withStyle(ChatFormatting.RED));
        menu.setItem(49, close);
        int id = player.openMenu(new SimpleMenuProvider(
                (syncId, inventory, owner) -> new ChestMenu(MenuType.GENERIC_9x6, syncId, inventory, menu, 6),
                Component.literal("Auction House"))).orElse(-1);
        OPEN.put(player.getUUID(), new Open(id, slotIds));
    }

    private static String playerName(ServerPlayer viewer, UUID id) {
        ServerPlayer online = viewer.level().getServer().getPlayerList().getPlayer(id);
        return online == null ? id.toString().substring(0, 8) : online.getGameProfile().name();
    }

    public static boolean handleMenuClick(ServerPlayer player, int slot, int button, ContainerInput type) {
        Open open = OPEN.get(player.getUUID());
        if (open == null || player.containerMenu.containerId != open.menuId()) return false;
        if (type != ContainerInput.PICKUP || (button != 0 && button != 1)) return true;
        if (slot == 49) {
            OPEN.remove(player.getUUID());
            player.closeContainer();
            return true;
        }
        if (slot < 0 || slot >= open.slots().size()) return true;
        AuctionHouse house = get((ServerLevel) player.level());
        UUID auctionId = open.slots().get(slot);
        Auction auction = house.auctions.stream().filter(a -> a.id().equals(auctionId)).findFirst().orElse(null);
        if (auction == null || auction.owner().equals(player.getUUID())) return true;
        ItemStack item = decode(player, auction.stackData());
        if (item.isEmpty()) return true;
        if (!SkyblockPlayerState.get(player).trySpendCoins(auction.price())) {
            player.sendSystemMessage(Component.literal("You do not have enough coins.").withStyle(ChatFormatting.RED));
            return true;
        }
        // Remove the listing and persist the payout before delivering either reward.
        house.auctions.remove(auction);
        ServerPlayer seller = player.level().getServer().getPlayerList().getPlayer(auction.owner());
        if (seller != null) SkyblockPlayerState.get(seller).addCoins(seller, auction.price());
        else house.pendingCoins.merge(auction.owner(), auction.price(), AuctionHouse::addSaturated);
        house.setDirty();
        if (!player.getInventory().add(item)) player.drop(item, false);
        player.sendSystemMessage(Component.literal("Purchased item for "
                + String.format(java.util.Locale.ROOT, "%,d", auction.price()) + " coins.")
                .withStyle(ChatFormatting.GREEN));
        open(player);
        return true;
    }
}
