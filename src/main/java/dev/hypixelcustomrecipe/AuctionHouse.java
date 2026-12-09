package dev.hypixelcustomrecipe;

import com.google.gson.JsonElement;
import com.google.gson.JsonParser;
import com.mojang.serialization.Codec;
import com.mojang.serialization.JsonOps;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.minecraft.ChatFormatting;
import net.minecraft.commands.Commands;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.RegistryOps;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.SimpleMenuProvider;
import net.minecraft.world.inventory.ChestMenu;
import net.minecraft.world.inventory.ContainerInput;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.ItemLore;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.level.saveddata.SavedDataType;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Base64;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/** Persistent Auction House with bidding, expiry, seller management and offline claims. */
public final class AuctionHouse extends SavedData {
    private static final long DEFAULT_AUCTION_DURATION_MS = 48L * 60L * 60L * 1000L;
    private static int expiryCheckTicks;
    private record Auction(UUID id, String customId, UUID owner, long startPrice, long highestBid,
                          UUID bidder, long expiresAt, String stackData) {}
    private record Draft(long price, long durationMs, String customId, String stackData) {}
    private record Open(int menuId, boolean managing, boolean creating, List<UUID> slots) {}
    private static final Map<UUID, Open> OPEN = new ConcurrentHashMap<>();
    private static final Map<UUID, UUID> SELECTED = new ConcurrentHashMap<>();
    private record BidTiming(UUID bidder, long remainingMillis) {}
    private static final Map<UUID, BidTiming> BID_TIMINGS = new ConcurrentHashMap<>();
    private static final Map<UUID, List<String>> PENDING_ADVANCEMENTS = new ConcurrentHashMap<>();
    private final List<Auction> auctions = new ArrayList<>();
    private final Map<UUID, Long> pendingCoins = new HashMap<>();
    private final Map<UUID, List<String>> pendingItems = new HashMap<>();
    private final Map<UUID, Draft> drafts = new HashMap<>();

    private static final Codec<AuctionHouse> CODEC = Codec.STRING.listOf().xmap(
            AuctionHouse::new, house -> {
                List<String> values = new ArrayList<>();
                house.auctions.forEach(a -> values.add("A3|" + a.id() + "|" + (a.customId().isBlank() ? "-" : a.customId()) + "|" + a.owner() + "|" +
                        a.startPrice() + "|" + a.highestBid() + "|" +
                        (a.bidder() == null ? "-" : a.bidder()) + "|" + a.expiresAt() + "|" + a.stackData()));
                house.pendingCoins.forEach((id, coins) -> values.add("C|" + id + "|" + coins));
                house.pendingItems.forEach((id, stacks) -> stacks.forEach(stack -> values.add("I|" + id + "|" + stack)));
                house.drafts.forEach((id, d) -> values.add("D|" + id + "|" + d.price() + "|" +
                        d.durationMs() + "|" + (d.customId().isBlank() ? "-" : d.customId()) + "|" + d.stackData()));
                return values;
            });
    private static final SavedDataType<AuctionHouse> TYPE = new SavedDataType<>(
            Identifier.fromNamespaceAndPath(HypixelCustomRecipe.MOD_ID, "auction_house"),
            AuctionHouse::new, CODEC, null);

    private AuctionHouse() {}
    private AuctionHouse(List<String> encoded) {
        for (String value : encoded) {
            try {
                String[] p = value.split("\\|", -1);
                if (p.length == 9 && p[0].equals("A3")) {
                    auctions.add(new Auction(UUID.fromString(p[1]), p[2].equals("-") ? "" : p[2],
                            UUID.fromString(p[3]), Math.max(1L, Long.parseLong(p[4])),
                            Math.max(0L, Long.parseLong(p[5])),
                            p[6].equals("-") ? null : UUID.fromString(p[6]),
                            Long.parseLong(p[7]), p[8]));
                } else if (p.length == 8 && p[0].equals("A2")) {
                    auctions.add(new Auction(UUID.fromString(p[1]), "", UUID.fromString(p[2]),
                            Math.max(1L, Long.parseLong(p[3])), Math.max(0L, Long.parseLong(p[4])),
                            p[5].equals("-") ? null : UUID.fromString(p[5]), Long.parseLong(p[6]), p[7]));
                } else if (p.length == 5 && p[0].equals("A")) {
                    auctions.add(new Auction(UUID.fromString(p[1]), "", UUID.fromString(p[2]),
                            Math.max(1L, Long.parseLong(p[3])), 0L, null,
                            System.currentTimeMillis() + DEFAULT_AUCTION_DURATION_MS, p[4]));
                } else if (p.length == 3 && p[0].equals("C")) {
                    pendingCoins.merge(UUID.fromString(p[1]), Math.max(0L, Long.parseLong(p[2])), AuctionHouse::addSaturated);
                } else if (p.length == 3 && p[0].equals("I")) {
                    pendingItems.computeIfAbsent(UUID.fromString(p[1]), ignored -> new ArrayList<>()).add(p[2]);
                } else if (p.length == 6 && p[0].equals("D")) {
                    drafts.put(UUID.fromString(p[1]), new Draft(Math.max(0L, Long.parseLong(p[2])),
                            Math.max(1000L, Long.parseLong(p[3])), p[4].equals("-") ? "" : p[4], p[5]));
                }
            } catch (RuntimeException ignored) {}
        }
    }

    public static void initialize() {
        CommandRegistrationCallback.EVENT.register((dispatcher, access, environment) -> {
            dispatcher.register(Commands.literal("ah").executes(ctx -> {
                open(ctx.getSource().getPlayerOrException(), false);
                return 1;
            }));
            dispatcher.register(Commands.literal("auctionhouse").executes(ctx -> {
                open(ctx.getSource().getPlayerOrException(), false);
                return 1;
            }));
            dispatcher.register(Commands.literal("ahcreate").executes(ctx -> {
                ServerPlayer player = ctx.getSource().getPlayerOrException();
                get((ServerLevel) player.level()).openCreate(player);
                return 1;
            }));
            dispatcher.register(Commands.literal("ahm")
                    .then(Commands.literal("manage").executes(ctx -> {
                        open(ctx.getSource().getPlayerOrException(), true);
                        return 1;
                    }))
                    .then(Commands.literal("price")
                            .then(Commands.argument("price", com.mojang.brigadier.arguments.LongArgumentType.longArg(1L))
                                    .executes(ctx -> {
                                        ServerPlayer player = ctx.getSource().getPlayerOrException();
                                        AuctionHouse h = get((ServerLevel) player.level());
                                        h.updateDraft(player, com.mojang.brigadier.arguments.LongArgumentType.getLong(ctx, "price"), null, null);
                                        h.openCreate(player);
                                        return 1;
                                    })))
                    .then(Commands.literal("time")
                            .then(Commands.argument("amount", com.mojang.brigadier.arguments.LongArgumentType.longArg(1L))
                                    .then(Commands.literal("seconds").executes(ctx -> setDraftTime(ctx.getSource().getPlayerOrException(), com.mojang.brigadier.arguments.LongArgumentType.getLong(ctx, "amount"), 1000L)))
                                    .then(Commands.literal("minutes").executes(ctx -> setDraftTime(ctx.getSource().getPlayerOrException(), com.mojang.brigadier.arguments.LongArgumentType.getLong(ctx, "amount"), 60000L)))
                                    .then(Commands.literal("hours").executes(ctx -> setDraftTime(ctx.getSource().getPlayerOrException(), com.mojang.brigadier.arguments.LongArgumentType.getLong(ctx, "amount"), 3600000L)))))
                    .then(Commands.literal("cancel")
                            .then(Commands.argument("id", com.mojang.brigadier.arguments.StringArgumentType.word())
                                    .executes(ctx -> get((ServerLevel) ctx.getSource().getLevel()).cancelById(
                                            ctx.getSource().getPlayerOrException(),
                                            com.mojang.brigadier.arguments.StringArgumentType.getString(ctx, "id")) ? 1 : 0)))
                    .then(Commands.literal("id")
                            .then(Commands.argument("unique_id", com.mojang.brigadier.arguments.StringArgumentType.word())
                                    .executes(ctx -> {
                                        ServerPlayer player = ctx.getSource().getPlayerOrException();
                                        String customId = com.mojang.brigadier.arguments.StringArgumentType.getString(ctx, "unique_id");
                                        AuctionHouse h = get((ServerLevel) player.level());
                                        if (h.isActiveId(customId)) {
                                            player.sendSystemMessage(Component.literal("That ID is already used by an active auction.").withStyle(ChatFormatting.RED));
                                        } else {
                                            h.updateDraft(player, null, null, customId);
                                            h.openCreate(player);
                                        }
                                        return 1;
                                    })))
                    .executes(ctx -> {
                        ServerPlayer player = ctx.getSource().getPlayerOrException();
                        open(player, true);
                        return 1;
                    }));
            dispatcher.register(Commands.literal("ahbid")
                    .then(Commands.argument("amount", com.mojang.brigadier.arguments.LongArgumentType.longArg(1L))
                            .executes(ctx -> {
                                ServerPlayer player = ctx.getSource().getPlayerOrException();
                                long amount = com.mojang.brigadier.arguments.LongArgumentType.getLong(ctx, "amount");
                                return get((ServerLevel) player.level()).bid(player, amount) ? 1 : 0;
                            })));
        });
        ServerPlayConnectionEvents.JOIN.register((handler, sender, server) ->
                get(server.overworld()).claimPending(handler.player));
        ServerTickEvents.END_SERVER_TICK.register(server -> {
            if (++expiryCheckTicks < 20) return;
            expiryCheckTicks = 0;
            AuctionHouse house = get(server.overworld());
            house.settleExpired(server);
        });
    }

    private static AuctionHouse get(ServerLevel level) {
        MinecraftServer server = level.getServer();
        return server.overworld().getDataStorage().computeIfAbsent(TYPE);
    }

    private static String format(long amount) {
        return String.format(java.util.Locale.ROOT, "%,d", amount);
    }

    private static long addSaturated(long a, long b) {
        return a > Long.MAX_VALUE - b ? Long.MAX_VALUE : a + b;
    }

    private String encodeStack(ServerPlayer player, ItemStack stack) {
        var ops = RegistryOps.create(JsonOps.INSTANCE, player.registryAccess());
        JsonElement json = ItemStack.CODEC.encodeStart(ops, stack.copy()).getOrThrow();
        return Base64.getEncoder().encodeToString(json.toString().getBytes(StandardCharsets.UTF_8));
    }

    private static ItemStack decodeStack(ServerPlayer player, String data) {
        try {
            String json = new String(Base64.getDecoder().decode(data), StandardCharsets.UTF_8);
            return ItemStack.CODEC.parse(RegistryOps.create(JsonOps.INSTANCE, player.registryAccess()),
                    JsonParser.parseString(json)).result().orElse(ItemStack.EMPTY);
        } catch (RuntimeException exception) {
            return ItemStack.EMPTY;
        }
    }

    private static int setDraftTime(ServerPlayer player, long amount, long multiplier) {
        long duration;
        try { duration = Math.multiplyExact(amount, multiplier); }
        catch (ArithmeticException ex) { player.sendSystemMessage(Component.literal("That duration is too large.").withStyle(ChatFormatting.RED)); return 0; }
        AuctionHouse h = get((ServerLevel) player.level());
        h.updateDraft(player, null, duration, null);
        h.openCreate(player);
        return 1;
    }

    private boolean isActiveId(String id) {
        return auctions.stream().anyMatch(a -> a.customId().equalsIgnoreCase(id) || a.id().toString().equalsIgnoreCase(id));
    }

    private Auction findById(String id) {
        return auctions.stream().filter(a -> a.customId().equalsIgnoreCase(id) || a.id().toString().equalsIgnoreCase(id)).findFirst().orElse(null);
    }

    private boolean cancelById(ServerPlayer player, String id) {
        Auction a = findById(id);
        if (a == null || !a.owner().equals(player.getUUID())) {
            player.sendSystemMessage(Component.literal("You don't have an active auction with that ID.").withStyle(ChatFormatting.RED));
            return false;
        }
        if (a.bidder() != null) {
            player.sendSystemMessage(Component.literal("You cannot cancel an auction after it receives a bid.").withStyle(ChatFormatting.RED));
            return false;
        }
        auctions.remove(a);
        giveOrQueue(player.level().getServer(), player.getUUID(), a.stackData());
        setDirty();
        player.sendSystemMessage(Component.literal("Auction cancelled and item returned.").withStyle(ChatFormatting.GREEN));
        open(player, false);
        return true;
    }

    private Draft draft(ServerPlayer player) {
        return drafts.computeIfAbsent(player.getUUID(), ignored -> new Draft(0L, DEFAULT_AUCTION_DURATION_MS, "", ""));
    }

    private void updateDraft(ServerPlayer player, Long price, Long duration, String customId) {
        Draft d = draft(player);
        drafts.put(player.getUUID(), new Draft(price == null ? d.price() : price,
                duration == null ? d.durationMs() : duration,
                customId == null ? d.customId() : customId, d.stackData()));
        setDirty();
        player.sendSystemMessage(Component.literal("Auction draft updated.").withStyle(ChatFormatting.GREEN));
    }

    private void saveDraftItem(ServerPlayer player, ItemStack stack) {
        Draft d = draft(player);
        String data = stack.isEmpty() ? "" : encodeStack(player, stack);
        drafts.put(player.getUUID(), new Draft(d.price(), d.durationMs(), d.customId(), data));
        setDirty();
    }

    private boolean createDraftAuction(ServerPlayer player) {
        Draft d = draft(player);
        if (d.stackData().isBlank()) {
            player.sendSystemMessage(Component.literal("Place an item in the auction slot first.").withStyle(ChatFormatting.RED));
            return false;
        }
        if (d.price() < 1) {
            player.sendSystemMessage(Component.literal("Set a starting price with /ahm price <price>.").withStyle(ChatFormatting.RED));
            return false;
        }
        if (!d.customId().isBlank() && isActiveId(d.customId())) {
            player.sendSystemMessage(Component.literal("That custom ID is already used by an active auction.").withStyle(ChatFormatting.RED));
            return false;
        }
        auctions.add(new Auction(UUID.randomUUID(), d.customId(), player.getUUID(), d.price(), 0L, null,
                System.currentTimeMillis() + d.durationMs(), d.stackData()));
        drafts.put(player.getUUID(), new Draft(d.price(), d.durationMs(), "", ""));
        setDirty();
        SkyblockAdvancements.award(player, "auction_house", "first_listing");
        player.sendSystemMessage(Component.literal("Auction listed successfully.").withStyle(ChatFormatting.GREEN));
        open(player, false);
        return true;
    }

    private boolean create(ServerPlayer player, long price) {
        ItemStack held = player.getMainHandItem();
        if (held.isEmpty() || price <= 0) return false;
        saveDraftItem(player, held);
        held.shrink(held.getCount());
        updateDraft(player, price, null, null);
        openCreate(player);
        return true;
    }

    private long minimumBid(Auction auction) {
        if (auction.highestBid() == 0L) return auction.startPrice();
        long increment = Math.max(1L, auction.highestBid() / 20L);
        return addSaturated(auction.highestBid(), increment);
    }

    private boolean bid(ServerPlayer player, long amount) {
        UUID selected = SELECTED.get(player.getUUID());
        if (selected == null) {
            player.sendSystemMessage(Component.literal("Open /ah and click an auction before bidding.").withStyle(ChatFormatting.RED));
            return false;
        }
        Auction auction = find(selected);
        if (auction == null || auction.owner().equals(player.getUUID())) {
            player.sendSystemMessage(Component.literal("That auction is no longer available.").withStyle(ChatFormatting.RED));
            return false;
        }
        if (auction.expiresAt() <= System.currentTimeMillis()) {
            player.sendSystemMessage(Component.literal("That auction has expired.").withStyle(ChatFormatting.RED));
            return false;
        }
        long minimum = minimumBid(auction);
        if (amount < minimum) {
            player.sendSystemMessage(Component.literal("Minimum bid: " + format(minimum) + " coins.").withStyle(ChatFormatting.RED));
            return false;
        }
        SkyblockPlayerState state = SkyblockPlayerState.get(player);
        if (!state.trySpendCoins(amount)) {
            player.sendSystemMessage(Component.literal("You do not have enough coins.").withStyle(ChatFormatting.RED));
            return false;
        }
        if (auction.bidder() != null) {
            ServerPlayer previousBidder = player.level().getServer().getPlayerList().getPlayer(auction.bidder());
            if (previousBidder != null) SkyblockPlayerState.get(previousBidder).addCoins(previousBidder, auction.highestBid());
            else queueCoins(auction.bidder(), auction.highestBid());
        }
        Auction updated = new Auction(auction.id(), auction.customId(), auction.owner(), auction.startPrice(),
                amount, player.getUUID(), auction.expiresAt(), auction.stackData());
        replace(auction, updated);
        BID_TIMINGS.put(auction.id(), new BidTiming(player.getUUID(),
                Math.max(0L, auction.expiresAt() - System.currentTimeMillis())));
        setDirty();
        SkyblockAdvancements.award(player, "auction_house", "first_bid");
        player.sendSystemMessage(Component.literal("Your bid of " + format(amount) + " coins was placed.").withStyle(ChatFormatting.GREEN));
        if (auction.bidder() != null) {
            ServerPlayer previous = player.level().getServer().getPlayerList().getPlayer(auction.bidder());
            if (previous != null && !previous.getUUID().equals(player.getUUID())) {
                previous.sendSystemMessage(Component.literal("You were outbid. Your " + format(auction.highestBid()) + " coins were refunded.").withStyle(ChatFormatting.YELLOW));
            }
        }
        return true;
    }

    private Auction find(UUID id) {
        return auctions.stream().filter(a -> a.id().equals(id)).findFirst().orElse(null);
    }

    private void replace(Auction oldAuction, Auction newAuction) {
        int index = auctions.indexOf(oldAuction);
        if (index >= 0) auctions.set(index, newAuction);
    }

    private void queueCoins(UUID owner, long amount) {
        if (owner != null && amount > 0) pendingCoins.merge(owner, amount, AuctionHouse::addSaturated);
    }

    private void queueItem(UUID owner, String stackData) {
        if (owner != null) pendingItems.computeIfAbsent(owner, ignored -> new ArrayList<>()).add(stackData);
    }

    private void giveOrQueue(MinecraftServer server, UUID owner, String stackData) {
        ServerPlayer online = server.getPlayerList().getPlayer(owner);
        if (online == null) {
            queueItem(owner, stackData);
            return;
        }
        ItemStack stack = decodeStack(online, stackData);
        if (stack.isEmpty()) {
            queueItem(owner, stackData);
            return;
        }
        if (!online.getInventory().add(stack)) online.drop(stack, false);
    }

    private static void awardOrQueue(MinecraftServer server, UUID playerId, String category, String advancement) {
        ServerPlayer online = server.getPlayerList().getPlayer(playerId);
        if (online != null) SkyblockAdvancements.award(online, category, advancement);
        else PENDING_ADVANCEMENTS.computeIfAbsent(playerId, ignored -> new ArrayList<>())
                .add(category + "/" + advancement);
    }

    private static String auctionItemId(String stackData) {
        try {
            String json = new String(Base64.getDecoder().decode(stackData), StandardCharsets.UTF_8);
            return JsonParser.parseString(json).getAsJsonObject().get("id").getAsString();
        } catch (RuntimeException exception) { return ""; }
    }

    private static int auctionItemCount(String stackData) {
        try {
            String json = new String(Base64.getDecoder().decode(stackData), StandardCharsets.UTF_8);
            JsonElement count = JsonParser.parseString(json).getAsJsonObject().get("count");
            return count == null ? 1 : count.getAsInt();
        } catch (RuntimeException exception) { return 0; }
    }

    private static boolean isRareAuctionItem(String id) {
        if (id == null || id.isBlank()) return false;
        if (id.startsWith("hypixel:")) {
            String path = id.substring("hypixel:".length());
            return path.contains("necron") || path.contains("dragon") || path.contains("roaring")
                    || path.contains("gemstone") || path.contains("scythe") || path.contains("soul_blade")
                    || path.startsWith("pet_") || path.contains("core") || path.contains("midas");
        }
        return switch (id) {
            case "minecraft:nether_star", "minecraft:elytra", "minecraft:heavy_core",
                    "minecraft:dragon_egg", "minecraft:enchanted_golden_apple",
                    "minecraft:netherite_upgrade_smithing_template" -> true;
            default -> false;
        };
    }

    private void settleExpired(MinecraftServer server) {
        long now = System.currentTimeMillis();
        List<Auction> expired = auctions.stream().filter(a -> a.expiresAt() <= now).toList();
        if (expired.isEmpty()) return;
        for (Auction auction : expired) {
            auctions.remove(auction);
            if (auction.bidder() != null) {
                ServerPlayer seller = server.getPlayerList().getPlayer(auction.owner());
                ServerPlayer winner = server.getPlayerList().getPlayer(auction.bidder());
                if (seller != null) SkyblockPlayerState.get(seller).addCoins(seller, auction.highestBid());
                else queueCoins(auction.owner(), auction.highestBid());
                giveOrQueue(server, auction.bidder(), auction.stackData());

                BidTiming timing = BID_TIMINGS.remove(auction.id());
                if (timing != null && timing.bidder().equals(auction.bidder())) {
                    if (timing.remainingMillis() <= 10_000L) awardOrQueue(server, auction.bidder(), "auction_house", "quick_fingers");
                    if (timing.remainingMillis() <= 500L) awardOrQueue(server, auction.bidder(), "auction_house", "flash");
                }
                String itemId = auctionItemId(auction.stackData());
                int itemCount = auctionItemCount(auction.stackData());
                if ("minecraft:dirt".equals(itemId) && itemCount == 1 && auction.highestBid() >= 5000L)
                    awardOrQueue(server, auction.owner(), "auction_house", "dirt_cheap");
                if (auction.startPrice() == 1L && auction.highestBid() <= 5L && isRareAuctionItem(itemId))
                    awardOrQueue(server, auction.bidder(), "auction_house", "bad_deal");
            } else {
                BID_TIMINGS.remove(auction.id());
                giveOrQueue(server, auction.owner(), auction.stackData());
            }
        }
        setDirty();
    }

    private void claimPending(ServerPlayer player) {
        UUID owner = player.getUUID();
        List<String> pendingAdvancements = PENDING_ADVANCEMENTS.remove(owner);
        if (pendingAdvancements != null) for (String entry : pendingAdvancements) {
            String[] parts = entry.split("/", 2);
            if (parts.length == 2) SkyblockAdvancements.award(player, parts[0], parts[1]);
        }
        Long coins = pendingCoins.remove(owner);
        List<String> items = pendingItems.remove(owner);
        if (coins != null && coins > 0) SkyblockPlayerState.get(player).addCoins(player, coins);
        int claimed = 0;
        if (items != null) {
            for (String data : items) {
                ItemStack stack = decodeStack(player, data);
                if (!stack.isEmpty()) {
                    if (!player.getInventory().add(stack)) player.drop(stack, false);
                    claimed += stack.getCount();
                }
            }
        }
        if ((coins != null && coins > 0) || (items != null && !items.isEmpty())) {
            setDirty();
            player.sendSystemMessage(Component.literal("Auction House rewards collected: " +
                    format(coins == null ? 0 : coins) + " coins and " + claimed + " item(s).")
                    .withStyle(ChatFormatting.GOLD));
        }
    }

    private static void open(ServerPlayer player, boolean managing) {
        AuctionHouse house = get((ServerLevel) player.level());
        List<Auction> visible = house.auctions.stream()
                .filter(a -> !managing || a.owner().equals(player.getUUID()))
                .sorted(Comparator.comparingLong(Auction::expiresAt)).toList();
        SimpleContainer menu = new SimpleContainer(54) {
            @Override public boolean canPlaceItem(int slot, ItemStack stack) { return false; }
        };
        ItemStack pane = new ItemStack(BuiltInRegistries.ITEM.getValue(Identifier.parse("minecraft:black_stained_glass_pane")));
        pane.set(DataComponents.CUSTOM_NAME, Component.literal(" "));
        for (int i = 0; i < 54; i++) menu.setItem(i, pane.copy());
        List<UUID> slotIds = new ArrayList<>();
        for (int i = 0; i < Math.min(45, visible.size()); i++) {
            Auction auction = visible.get(i);
            ItemStack icon = decodeStack(player, auction.stackData());
            if (icon.isEmpty()) continue;
            List<Component> lore = new ArrayList<>(icon.getOrDefault(DataComponents.LORE, new ItemLore(List.of())).lines());
            lore.add(Component.literal(" "));
            lore.add(Component.literal(auction.owner().equals(player.getUUID()) ? "Your auction" : "Seller: " + playerName(player, auction.owner())).withStyle(ChatFormatting.GRAY));
            lore.add(Component.literal("Auction ID: " + (auction.customId().isBlank() ? auction.id().toString() : auction.customId())).withStyle(ChatFormatting.AQUA));
            lore.add(Component.literal("Starting bid: " + format(auction.startPrice()) + " coins").withStyle(ChatFormatting.GOLD));
            lore.add(Component.literal(auction.bidder() == null ? "No bids yet" : "Current bid: " + format(auction.highestBid()) + " coins").withStyle(ChatFormatting.YELLOW));
            lore.add(Component.literal("Expires in: " + remaining(auction.expiresAt())).withStyle(ChatFormatting.GRAY));
            lore.add(Component.literal(managing
                    ? (auction.bidder() == null ? "Click to cancel and reclaim" : "Cannot cancel: has a bid")
                    : (auction.owner().equals(player.getUUID()) ? "Your listing — manage in My Auctions" : "Click to select, then use /ahbid <amount>")).withStyle(ChatFormatting.AQUA));
            icon.set(DataComponents.LORE, new ItemLore(lore));
            menu.setItem(i, icon);
            slotIds.add(auction.id());
        }
        ItemStack manage = new ItemStack(Items.WRITABLE_BOOK);
        manage.set(DataComponents.CUSTOM_NAME, Component.literal(managing ? "Browse Auctions" : "My Auctions").withStyle(ChatFormatting.GREEN));
        menu.setItem(45, manage);
        if (!managing) {
            ItemStack listItem = new ItemStack(Items.ANVIL);
            listItem.set(DataComponents.CUSTOM_NAME, Component.literal("List Item").withStyle(ChatFormatting.GREEN));
            menu.setItem(47, listItem);
        }
        ItemStack refresh = new ItemStack(Items.CLOCK);
        refresh.set(DataComponents.CUSTOM_NAME, Component.literal("Refresh").withStyle(ChatFormatting.YELLOW));
        menu.setItem(48, refresh);
        ItemStack close = new ItemStack(Items.BARRIER);
        close.set(DataComponents.CUSTOM_NAME, Component.literal("Close").withStyle(ChatFormatting.RED));
        menu.setItem(49, close);
        int id = player.openMenu(new SimpleMenuProvider(
                (syncId, inventory, owner) -> new ChestMenu(MenuType.GENERIC_9x6, syncId, inventory, menu, 6),
                Component.literal(managing ? "Your Auctions" : "Auction House"))).orElse(-1);
        OPEN.put(player.getUUID(), new Open(id, managing, false, slotIds));
    }

    private static String remaining(long expiry) {
        long seconds = Math.max(0L, (expiry - System.currentTimeMillis()) / 1000L);
        long hours = seconds / 3600L;
        long minutes = (seconds % 3600L) / 60L;
        return hours + "h " + minutes + "m";
    }

    private static String playerName(ServerPlayer viewer, UUID id) {
        ServerPlayer online = viewer.level().getServer().getPlayerList().getPlayer(id);
        return online == null ? id.toString().substring(0, 8) : online.getGameProfile().name();
    }

    private void openCreate(ServerPlayer player) {
        Draft d = draft(player);
        boolean[] loading = {true};
        SimpleContainer menu = new SimpleContainer(54) {
            @Override public boolean canPlaceItem(int slot, ItemStack stack) {
                return slot == 13 && !stack.isEmpty();
            }
            @Override public void setChanged() {
                super.setChanged();
                if (!loading[0]) {
                    saveDraftItem(player, getItem(13));
                }
            }
        };
        ItemStack pane = new ItemStack(BuiltInRegistries.ITEM.getValue(Identifier.parse("minecraft:black_stained_glass_pane")));
        pane.set(DataComponents.CUSTOM_NAME, Component.literal(" "));
        for (int i = 0; i < 54; i++) {
            if (i != 13) menu.setItem(i, pane.copy());
        }
        if (!d.stackData().isBlank()) menu.setItem(13, decodeStack(player, d.stackData()));
        loading[0] = false;
        ItemStack price = new ItemStack(Items.GOLD_INGOT);
        price.set(DataComponents.CUSTOM_NAME, Component.literal("Starting Price: " + format(d.price()) + " coins").withStyle(ChatFormatting.GOLD));
        price.set(DataComponents.LORE, new ItemLore(List.of(Component.literal("Use /ahm price <price>").withStyle(ChatFormatting.GRAY))));
        menu.setItem(29, price);
        ItemStack time = new ItemStack(Items.CLOCK);
        time.set(DataComponents.CUSTOM_NAME, Component.literal("Duration: " + durationLabel(d.durationMs())).withStyle(ChatFormatting.YELLOW));
        time.set(DataComponents.LORE, new ItemLore(List.of(Component.literal("/ahm time <amount> <seconds|minutes|hours>").withStyle(ChatFormatting.GRAY))));
        menu.setItem(31, time);
        ItemStack custom = new ItemStack(Items.NAME_TAG);
        custom.set(DataComponents.CUSTOM_NAME, Component.literal("Custom ID: " + (d.customId().isBlank() ? "Not set" : d.customId())).withStyle(ChatFormatting.AQUA));
        custom.set(DataComponents.LORE, new ItemLore(List.of(Component.literal("/ahm id <unique id> (must be unique)").withStyle(ChatFormatting.GRAY))));
        menu.setItem(33, custom);
        ItemStack create = new ItemStack(Items.EMERALD);
        create.set(DataComponents.CUSTOM_NAME, Component.literal("Create Auction").withStyle(ChatFormatting.GREEN, ChatFormatting.BOLD));
        menu.setItem(47, create);
        ItemStack back = new ItemStack(Items.ARROW);
        back.set(DataComponents.CUSTOM_NAME, Component.literal("Back to Auction House").withStyle(ChatFormatting.YELLOW));
        menu.setItem(45, back);
        ItemStack close = new ItemStack(Items.BARRIER);
        close.set(DataComponents.CUSTOM_NAME, Component.literal("Close").withStyle(ChatFormatting.RED));
        menu.setItem(49, close);
        int id = player.openMenu(new SimpleMenuProvider(
                (syncId, inventory, owner) -> new ChestMenu(MenuType.GENERIC_9x6, syncId, inventory, menu, 6),
                Component.literal("Create Auction"))).orElse(-1);
        OPEN.put(player.getUUID(), new Open(id, false, true, List.of()));
    }

    private static String durationLabel(long ms) {
        if (ms % 3600000L == 0) return (ms / 3600000L) + " hours";
        if (ms % 60000L == 0) return (ms / 60000L) + " minutes";
        return (ms / 1000L) + " seconds";
    }

    public static boolean handleMenuClick(ServerPlayer player, int slot, int button, ContainerInput type) {
        Open open = OPEN.get(player.getUUID());
        if (open == null || player.containerMenu.containerId != open.menuId()) return false;
        if (open.creating()) {
            // Always let vanilla handle the draft item slot and player inventory for every
            // click type. This supports every ItemStack, normal pickup, shift-click and swaps.
            if (slot == 13 || slot >= 54) return false;
            if (type != ContainerInput.PICKUP || (button != 0 && button != 1)) return true;
            AuctionHouse h = get((ServerLevel) player.level());
            if (slot == 47) {
                h.createDraftAuction(player);
                return true;
            }
            if (slot == 45) { open(player, false); return true; }
            if (slot == 49) { OPEN.remove(player.getUUID()); player.closeContainer(); return true; }
            return true;
        }
        if (slot == 49) {
            OPEN.remove(player.getUUID());
            player.closeContainer();
            return true;
        }
        if (slot == 47 && !open.managing()) {
            get((ServerLevel) player.level()).openCreate(player);
            return true;
        }
        if (slot == 45) {
            open(player, !open.managing());
            return true;
        }
        if (slot == 48) {
            open(player, open.managing());
            return true;
        }
        if (slot < 0 || slot >= open.slots().size()) return true;
        AuctionHouse house = get((ServerLevel) player.level());
        Auction auction = house.find(open.slots().get(slot));
        if (auction == null) {
            open(player, open.managing());
            return true;
        }
        if (open.managing()) {
            if (auction.bidder() != null) {
                player.sendSystemMessage(Component.literal("You cannot cancel an auction after it receives a bid.").withStyle(ChatFormatting.RED));
                return true;
            }
            house.auctions.remove(auction);
            house.giveOrQueue(player.level().getServer(), player.getUUID(), auction.stackData());
            house.setDirty();
            player.sendSystemMessage(Component.literal("Auction cancelled. Your item has been returned.").withStyle(ChatFormatting.GREEN));
            open(player, true);
            return true;
        }
        if (auction.owner().equals(player.getUUID())) {
            player.sendSystemMessage(Component.literal("This is your auction. Manage it from My Auctions.").withStyle(ChatFormatting.YELLOW));
            return true;
        }
        SELECTED.put(player.getUUID(), auction.id());
        player.sendSystemMessage(Component.literal("Selected auction. Current bid: " +
                format(auction.highestBid() == 0 ? auction.startPrice() : auction.highestBid()) +
                " coins. Use /ahbid <amount> to bid.").withStyle(ChatFormatting.YELLOW));
        return true;
    }
}
