package dev.hypixelcustomrecipe;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.mojang.serialization.JsonOps;
import net.minecraft.core.NonNullList;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.SimpleMenuProvider;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.ChestMenu;
import net.minecraft.world.inventory.ClickType;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;

import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/** One shared, persistent 72-slot pocket for each player UUID. */
public final class DeepPocketHandler {
    private static final int STORAGE_SIZE = 72;
    private static final int FIRST_PAGE_SLOTS = 44;
    private static final int SECOND_PAGE_SLOTS = STORAGE_SIZE - FIRST_PAGE_SLOTS;
    private static final Map<UUID, NonNullList<ItemStack>> CONTENTS = new ConcurrentHashMap<>();

    private DeepPocketHandler() {}

    public static void open(ServerPlayer player) {
        openPage(player, 0);
    }

    private static void openPage(ServerPlayer player, int page) {
        NonNullList<ItemStack> saved = contents(player);
        int rows = page == 0 ? 5 : 4;
        int storageSlots = page == 0 ? FIRST_PAGE_SLOTS : SECOND_PAGE_SLOTS;
        int startIndex = page == 0 ? 0 : FIRST_PAGE_SLOTS;
        int navigationSlot = storageSlots;
        boolean[] loading = {true};

        SimpleContainer container = new SimpleContainer(rows * 9) {
            @Override
            public boolean canPlaceItem(int slot, ItemStack stack) {
                return slot >= 0 && slot < storageSlots
                        && !stack.isEmpty() && !stack.is(ModItems.DEEP_POCKET);
            }

            @Override
            public void setChanged() {
                super.setChanged();
                if (loading[0]) return;
                NonNullList<ItemStack> updated = NonNullList.withSize(STORAGE_SIZE, ItemStack.EMPTY);
                NonNullList<ItemStack> current = contents(player);
                for (int i = 0; i < STORAGE_SIZE; i++) {
                    if (!current.get(i).isEmpty()) updated.set(i, current.get(i).copy());
                }
                for (int i = 0; i < storageSlots; i++) {
                    ItemStack stack = getItem(i);
                    updated.set(startIndex + i, stack.isEmpty() ? ItemStack.EMPTY : stack.copy());
                }
                CONTENTS.put(player.getUUID(), updated);
            }
        };

        for (int i = 0; i < storageSlots; i++) {
            ItemStack stack = saved.get(startIndex + i);
            if (!stack.isEmpty()) container.setItem(i, stack.copy());
        }
        ItemStack navigation = new ItemStack(Items.ARROW);
        navigation.set(DataComponents.CUSTOM_NAME, Component.literal(page == 0 ? "Next Page" : "Previous Page"));
        container.setItem(navigationSlot, navigation);
        loading[0] = false;

        player.openMenu(new SimpleMenuProvider((id, inventory, owner) ->
                new ChestMenu(page == 0 ? MenuType.GENERIC_9x5 : MenuType.GENERIC_9x4,
                        id, inventory, container, rows) {
                    @Override
                    public void clicked(int slotId, int button, ClickType clickType, Player clicker) {
                        if (slotId == navigationSlot && clickType != ClickType.QUICK_CRAFT
                                && clickType != ClickType.THROW) {
                            if (clicker instanceof ServerPlayer serverPlayer) {
                                openPage(serverPlayer, page == 0 ? 1 : 0);
                            }
                            return;
                        }
                        if (slotId >= 0 && slotId < storageSlots
                                && clickType == ClickType.PICKUP
                                && button == 1 && !getSlot(slotId).hasItem()) {
                            super.clicked(slotId, button, clickType, clicker);
                            return;
                        }
                        super.clicked(slotId, button, clickType, clicker);
                    }

                    @Override
                    public ItemStack quickMoveStack(Player clicker, int slotIndex) {
                        if (slotIndex < 0 || slotIndex >= this.slots.size()) return ItemStack.EMPTY;
                        Slot slot = this.slots.get(slotIndex);
                        if (!slot.hasItem()) return ItemStack.EMPTY;
                        ItemStack stack = slot.getItem();
                        ItemStack original = stack.copy();
                        int containerSize = rows * 9;

                        if (slotIndex < storageSlots) {
                            if (!this.moveItemStackTo(stack, containerSize, this.slots.size(), true)) {
                                return ItemStack.EMPTY;
                            }
                        } else if (slotIndex >= containerSize) {
                            if (!this.moveItemStackTo(stack, 0, storageSlots, false)) {
                                return ItemStack.EMPTY;
                            }
                        } else {
                            return ItemStack.EMPTY;
                        }

                        if (stack.isEmpty()) slot.set(ItemStack.EMPTY);
                        else slot.setChanged();
                        if (stack.getCount() == original.getCount()) return ItemStack.EMPTY;
                        slot.onTake(clicker, stack);
                        return original;
                    }
                }, Component.literal("Personal Pocket - Page " + (page + 1))), Component.literal("Personal Pocket")));
    }

    private static NonNullList<ItemStack> contents(ServerPlayer player) {
        return CONTENTS.computeIfAbsent(player.getUUID(),
                ignored -> NonNullList.withSize(STORAGE_SIZE, ItemStack.EMPTY));
    }

    public static void save(ServerPlayer player, ValueOutput output) {
        try {
            JsonArray array = new JsonArray();
            var ops = player.registryAccess().createSerializationContext(JsonOps.INSTANCE);
            NonNullList<ItemStack> items = contents(player);
            for (int i = 0; i < STORAGE_SIZE; i++) {
                if (items.get(i).isEmpty()) continue;
                JsonObject slot = new JsonObject();
                slot.addProperty("slot", i);
                slot.add("stack", ItemStack.CODEC.encodeStart(ops, items.get(i)).getOrThrow());
                array.add(slot);
            }
            output.putString("hypixel_deep_pocket", array.toString());
        } catch (Exception e) {
            HypixelCustomRecipe.LOGGER.error("Could not save Deep Pocket for {}", player.getGameProfile().name(), e);
        }
    }

    public static void load(ServerPlayer player, ValueInput input) {
        NonNullList<ItemStack> items = NonNullList.withSize(STORAGE_SIZE, ItemStack.EMPTY);
        String json = input.getStringOr("hypixel_deep_pocket", "");
        if (!json.isBlank()) {
            try {
                JsonArray array = JsonParser.parseString(json).getAsJsonArray();
                var ops = player.registryAccess().createSerializationContext(JsonOps.INSTANCE);
                for (JsonElement element : array) {
                    JsonObject slot = element.getAsJsonObject();
                    int index = slot.get("slot").getAsInt();
                    if (index < 0 || index >= STORAGE_SIZE) continue;
                    ItemStack stack = ItemStack.CODEC.parse(ops, slot.get("stack")).resultOrPartial(
                            message -> HypixelCustomRecipe.LOGGER.warn("Skipping invalid Deep Pocket item: {}", message)
                    ).orElse(ItemStack.EMPTY);
                    if (!stack.isEmpty() && !stack.is(ModItems.DEEP_POCKET)) items.set(index, stack);
                }
            } catch (Exception e) {
                HypixelCustomRecipe.LOGGER.error("Could not load Deep Pocket for {}", player.getGameProfile().name(), e);
            }
        }
        CONTENTS.put(player.getUUID(), items);
    }
}
