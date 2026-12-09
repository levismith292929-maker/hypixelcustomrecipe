package dev.hypixelcustomrecipe;

import com.mojang.serialization.Codec;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.level.saveddata.SavedDataType;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.UUID;
import java.util.HashMap;
import java.util.Map;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;

/** A world-shared, persistent player-to-player Bazaar order book. */
public final class BazaarMarket extends SavedData {
    public enum Side { BUY, SELL }
    public record Order(UUID id, UUID owner, Side side, String itemId, long price, int amount) {}
    public record TradeQuote(int requested, int filled, long total, double averagePrice) {
        public int unfilled() { return Math.max(0, requested - filled); }
    }

    private static final Codec<BazaarMarket> CODEC = Codec.STRING.listOf().xmap(
            BazaarMarket::new, market -> {
            List<String> values = new ArrayList<>();
            market.orders.stream().map(BazaarMarket::encode).forEach(values::add);
            market.pendingCoins.forEach((id, amount) -> values.add("C|" + id + "|" + amount));
            market.pendingItems.forEach((id, stacks) -> stacks.forEach(stack -> values.add("I|" + id + "|" + stack)));
            return values;
        });
    private static final SavedDataType<BazaarMarket> TYPE = new SavedDataType<>(
            Identifier.fromNamespaceAndPath(HypixelCustomRecipe.MOD_ID, "bazaar_market"),
            BazaarMarket::new, CODEC, null);

    private final List<Order> orders = new ArrayList<>();
    private final Map<UUID, Long> pendingCoins = new HashMap<>();
    private final Map<UUID, List<String>> pendingItems = new HashMap<>();

    private BazaarMarket() {}
    private BazaarMarket(List<String> encoded) {
        for (String value : encoded) {
            try {
                String[] p = value.split("\\|", -1);
                if (p.length == 3 && p[0].equals("C")) {
                    pendingCoins.merge(UUID.fromString(p[1]), Math.max(0L, Long.parseLong(p[2])), BazaarMarket::addSaturated);
                } else if (p.length == 4 && p[0].equals("I")) {
                    pendingItems.computeIfAbsent(UUID.fromString(p[1]), ignored -> new ArrayList<>())
                            .add(p[2] + "|" + Math.max(1, Integer.parseInt(p[3])));
                } else if (p.length == 6) {
                    orders.add(new Order(UUID.fromString(p[0]), UUID.fromString(p[1]),
                            Side.valueOf(p[2]), p[3], Math.max(1L, Long.parseLong(p[4])),
                            Math.max(1, Integer.parseInt(p[5]))));
                }
            } catch (RuntimeException ignored) {}
        }
    }

    public static void initialize() {
        ServerPlayConnectionEvents.JOIN.register((handler, sender, server) ->
                get(server.overworld()).claimPending(handler.player));
    }

    public static BazaarMarket get(ServerLevel level) {
        MinecraftServer server = level.getServer();
        return server.overworld().getDataStorage().computeIfAbsent(TYPE);
    }

    private void queueCoins(UUID owner, long amount) {
        if (amount > 0) pendingCoins.merge(owner, amount, BazaarMarket::addSaturated);
        setDirty();
    }

    private void queueItems(UUID owner, Item item, int amount) {
        if (amount > 0) pendingItems.computeIfAbsent(owner, ignored -> new ArrayList<>())
                .add(itemId(item) + "|" + amount);
        setDirty();
    }

    public void claimPending(ServerPlayer player) {
        UUID owner = player.getUUID();
        Long amount = pendingCoins.remove(owner);
        long coins = amount == null ? 0L : amount;
        List<String> stacks = pendingItems.remove(owner);
        if (coins > 0) SkyblockPlayerState.get(player).addCoins(player, coins);
        int delivered = 0;
        if (stacks != null) for (String encoded : stacks) {
            try {
                String[] p = encoded.split("\\|", -1);
                if (p.length != 2) continue;
                Item item = BuiltInRegistries.ITEM.getValue(Identifier.parse(p[0]));
                int count = Math.max(1, Integer.parseInt(p[1]));
                if (item != null && item != net.minecraft.world.item.Items.AIR) {
                    give(player, createStack(item, count));
                    delivered += count;
                }
            } catch (RuntimeException ignored) {}
        }
        if (coins > 0 || delivered > 0) {
            setDirty();
            player.sendSystemMessage(net.minecraft.network.chat.Component.literal(
                    "Bazaar offline activity collected: " + String.format(java.util.Locale.ROOT, "%,d", coins)
                            + " coins and " + delivered + " item(s).")
                    .withStyle(net.minecraft.ChatFormatting.GOLD));
        }
    }

    public List<Order> ordersFor(UUID owner) {
        return orders.stream().filter(o -> o.owner().equals(owner)).toList();
    }

    public long lowestSellPrice(Item item) {
        String id = itemId(item);
        return orders.stream().filter(o -> o.side() == Side.SELL && o.itemId().equals(id))
                .mapToLong(Order::price).min().orElse(CoinEconomy.sellPrice(new ItemStack(item)));
    }

    /** Lowest actual player sell offer, or zero when no offer exists. */
    public long lowestSellOfferPrice(Item item) {
        String id = itemId(item);
        return orders.stream().filter(o -> o.side() == Side.SELL && o.itemId().equals(id))
                .mapToLong(Order::price).min().orElse(0L);
    }

    public long highestBuyPrice(Item item) {
        String id = itemId(item);
        return orders.stream().filter(o -> o.side() == Side.BUY && o.itemId().equals(id))
                .mapToLong(Order::price).max().orElse(0L);
    }

    /** Estimates an instant buy against currently available online sell offers. */
    public TradeQuote estimateBuy(ServerPlayer buyer, Item item, int requested) {
        int target = Math.max(1, requested), remaining = target, filled = 0;
        long total = 0L;
        String id = itemId(item);
        List<Order> book = orders.stream().filter(o -> o.side() == Side.SELL && o.itemId().equals(id)
                        && !o.owner().equals(buyer.getUUID()))
                .sorted(Comparator.comparingLong(Order::price)).toList();
        for (Order order : book) {
            if (remaining <= 0) break;
            int count = Math.min(remaining, order.amount());
            total = addSaturated(total, multiply(order.price(), count));
            filled += count;
            remaining -= count;
        }
        if (remaining > 0 && !requiresPlayerSellOffer(item)) {
            long fallback = emptyMarketBuyPrice(item);
            total = addSaturated(total, multiply(fallback, remaining));
            filled += remaining;
        }
        return new TradeQuote(target, filled, total, filled == 0 ? 0.0 : (double) total / filled);
    }

    /** Estimates an instant sell against currently available online buy orders. */
    public TradeQuote estimateSell(ServerPlayer seller, Item item, int requested) {
        int target = Math.max(1, requested);
        int remaining = Math.min(target, countInInventory(seller, item)), filled = 0;
        long total = 0L;
        String id = itemId(item);
        List<Order> book = orders.stream().filter(o -> o.side() == Side.BUY && o.itemId().equals(id)
                        && !o.owner().equals(seller.getUUID()))
                .sorted(Comparator.comparingLong(Order::price).reversed()).toList();
        for (Order order : book) {
            if (remaining <= 0) break;
            int count = Math.min(remaining, order.amount());
            total = addSaturated(total, multiply(order.price(), count));
            filled += count;
            remaining -= count;
        }
        if (remaining > 0) {
            long fallback = emptyMarketSellPrice(item);
            total = addSaturated(total, multiply(fallback, remaining));
            filled += remaining;
        }
        return new TradeQuote(target, filled, total, filled == 0 ? 0.0 : (double) total / filled);
    }

    /** Best actionable order-book entries, excluding the viewer's own orders and offline owners. */
    public List<Order> visibleOrders(ServerPlayer viewer, Item item, Side side, int limit) {
        String id = itemId(item);
        Comparator<Order> comparator = Comparator.comparingLong(Order::price);
        if (side == Side.BUY) comparator = comparator.reversed();
        return orders.stream().filter(o -> o.side() == side && o.itemId().equals(id)
                        && !o.owner().equals(viewer.getUUID()))
                .sorted(comparator).limit(Math.max(1, limit)).toList();
    }

    private static long addSaturated(long a, long b) {
        return a > Long.MAX_VALUE - b ? Long.MAX_VALUE : a + b;
    }

    public int buyNow(ServerPlayer buyer, Item item, int requested) {
        int remaining = Math.max(1, requested);
        int bought = 0;
        String id = itemId(item);
        while (remaining > 0) {
            Order order = orders.stream().filter(o -> o.side() == Side.SELL && o.itemId().equals(id)
                            && !o.owner().equals(buyer.getUUID())
                            && ((ServerLevel) buyer.level()).getServer().getPlayerList().getPlayer(o.owner()) != null)
                    .min(Comparator.comparingLong(Order::price)).orElse(null);
            if (order == null) break;
            int count = Math.min(remaining, order.amount());
            long total = multiply(order.price(), count);
            if (!SkyblockPlayerState.get(buyer).trySpendCoins(total)) break;
            ServerPlayer seller = ((ServerLevel) buyer.level()).getServer().getPlayerList().getPlayer(order.owner());
            if (seller != null) {
                SkyblockPlayerState.get(seller).addCoins(seller, total);
                if (item == net.minecraft.world.item.Items.DIAMOND && order.price() == 1L && order.amount() >= 256)
                    SkyblockAdvancements.award(seller, "bazaar", "good_deal");
            } else queueCoins(order.owner(), total);
            SkyblockPlayerState.get(buyer).recordBazaarPurchase(buyer, order.owner(), id);
            give(buyer, createStack(item, count));
            replace(order, order.amount() - count);
            remaining -= count;
            bought += count;
        }
        if (remaining > 0 && !requiresPlayerSellOffer(item)) {
            long fallbackPrice = emptyMarketBuyPrice(item);
            int count = remaining;
            long total = multiply(fallbackPrice, count);
            if (SkyblockPlayerState.get(buyer).trySpendCoins(total)) {
                give(buyer, createStack(item, count));
                bought += count;
            }
        }
        if (bought > 0) { SkyblockAdvancements.award(buyer, "bazaar", "first_trade"); setDirty(); }
        return bought;
    }

    public int sellNow(ServerPlayer seller, Item item, int requested) {
        int remaining = Math.max(1, requested);
        int sold = 0;
        String id = itemId(item);
        while (remaining > 0) {
            Order order = orders.stream().filter(o -> o.side() == Side.BUY && o.itemId().equals(id)
                            && !o.owner().equals(seller.getUUID())
                            && ((ServerLevel) seller.level()).getServer().getPlayerList().getPlayer(o.owner()) != null)
                    .max(Comparator.comparingLong(Order::price)).orElse(null);
            if (order == null) break;
            int available = countInInventory(seller, item);
            int count = Math.min(Math.min(remaining, order.amount()), available);
            if (count <= 0) break;
            removeFromInventory(seller, item, count);
            long total = multiply(order.price(), count);
            ServerPlayer buyer = ((ServerLevel) seller.level()).getServer().getPlayerList().getPlayer(order.owner());
            if (buyer != null) give(buyer, createStack(item, count));
            else queueItems(order.owner(), item, count);
            SkyblockPlayerState.get(seller).addCoins(seller, total);
            replace(order, order.amount() - count);
            remaining -= count;
            sold += count;
        }
        if (remaining > 0) {
            int available = countInInventory(seller, item);
            int count = Math.min(remaining, available);
            if (count > 0) {
                removeFromInventory(seller, item, count);
                long total = multiply(emptyMarketSellPrice(item), count);
                SkyblockPlayerState.get(seller).addCoins(seller, total);
                sold += count;
            }
        }
        if (sold > 0) { SkyblockAdvancements.award(seller, "bazaar", "first_trade"); setDirty(); }
        return sold;
    }

    /** Empty-market buy price: deliberately expensive compared with the NPC sell value. */
    public static long emptyMarketBuyPrice(Item item) {
        long base = Math.max(1L, CoinEconomy.sellPrice(new ItemStack(item)));
        return base > Long.MAX_VALUE / 2L ? Long.MAX_VALUE : base * 2L;
    }

    /** Empty-market sell price: ten times the previous NPC-backed buy price. */
    public static long emptyMarketSellPrice(Item item) {
        long base = Math.max(1L, CoinEconomy.sellPrice(new ItemStack(item)));
        return base > Long.MAX_VALUE / 5L ? Long.MAX_VALUE : base * 5L;
    }

    /** Rare products require a real player sell offer; no empty-market NPC fallback. */
    public static boolean requiresPlayerSellOffer(Item item) {
        String id = itemId(item);
        String path = BuiltInRegistries.ITEM.getKey(item).getPath();
        return id.contains("_gemstone") || id.endsWith(":rainbow_gem")
                || path.contains("netherite")
                || path.startsWith("compact_") || path.startsWith("super_compact_")
                || switch (path) {
                    case "nether_star", "wither_skeleton_skull", "heavy_core", "trident",
                            "dragon_breath", "ghast_tear", "shulker_shell", "phantom_membrane",
                            "breeze_rod", "ender_pearl", "blaze_rod", "ancient_debris",
                            "netherite_scrap", "netherite_ingot", "deepslate_emerald_ore" -> true;
                    default -> false;
                };
    }

    public boolean createBuyOrder(ServerPlayer player, Item item, int amount, long price) {
        amount = Math.max(1, Math.min(2304, amount));
        price = Math.max(1L, price);
        long total = multiply(price, amount);
        if (!SkyblockPlayerState.get(player).trySpendCoins(total)) return false;
        orders.add(new Order(UUID.randomUUID(), player.getUUID(), Side.BUY, itemId(item), price, amount));
        SkyblockAdvancements.award(player, "bazaar", "first_order");
        setDirty();
        return true;
    }

    public boolean createSellOffer(ServerPlayer player, Item item, int amount, long price) {
        amount = Math.max(1, Math.min(2304, amount));
        price = Math.max(1L, price);
        if (countInInventory(player, item) < amount) return false;
        removeFromInventory(player, item, amount);
        orders.add(new Order(UUID.randomUUID(), player.getUUID(), Side.SELL, itemId(item), price, amount));
        SkyblockAdvancements.award(player, "bazaar", "first_order");
        setDirty();
        return true;
    }

    public boolean cancel(ServerPlayer player, UUID orderId) {
        Order order = orders.stream().filter(o -> o.id().equals(orderId)
                && o.owner().equals(player.getUUID())).findFirst().orElse(null);
        if (order == null) return false;
        orders.remove(order);
        if (order.side() == Side.BUY) {
            SkyblockPlayerState.get(player).addCoins(player, multiply(order.price(), order.amount()));
        } else {
            Item item = BuiltInRegistries.ITEM.getValue(Identifier.parse(order.itemId()));
            if (item != null && item != net.minecraft.world.item.Items.AIR) {
                give(player, createStack(item, order.amount()));
            }
        }
        setDirty();
        return true;
    }

    private void replace(Order old, int remaining) {
        orders.remove(old);
        if (remaining > 0) orders.add(new Order(old.id(), old.owner(), old.side(),
                old.itemId(), old.price(), remaining));
    }

    private static String itemId(Item item) {
        return BuiltInRegistries.ITEM.getKey(item).toString();
    }
    private static String encode(Order o) {
        return o.id() + "|" + o.owner() + "|" + o.side().name() + "|" + o.itemId()
                + "|" + o.price() + "|" + o.amount();
    }
    private static long multiply(long price, int amount) {
        return price > Long.MAX_VALUE / Math.max(1, amount) ? Long.MAX_VALUE : price * amount;
    }
    private static ItemStack createStack(Item item, int amount) {
        return new ItemStack(item, amount);
    }
    private static void give(ServerPlayer player, ItemStack stack) {
        if (stack.isEmpty()) return;
        if (!player.getInventory().add(stack)) player.drop(stack, false);
    }
    private static int countInInventory(ServerPlayer player, Item item) {
        int count = 0;
        for (int i = 0; i < player.getInventory().getContainerSize(); i++) {
            ItemStack stack = player.getInventory().getItem(i);
            if (stack.is(item)) count += stack.getCount();
        }
        return count;
    }
    private static void removeFromInventory(ServerPlayer player, Item item, int amount) {
        int remaining = amount;
        for (int i = 0; i < player.getInventory().getContainerSize() && remaining > 0; i++) {
            ItemStack stack = player.getInventory().getItem(i);
            if (!stack.is(item)) continue;
            int take = Math.min(remaining, stack.getCount());
            stack.shrink(take);
            remaining -= take;
        }
    }
}
