package dev.hypixelcustomrecipe;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.mojang.serialization.JsonOps;
import net.minecraft.core.NonNullList;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.SimpleMenuProvider;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.ChestMenu;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.core.component.DataComponents;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;

import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/** One shared, persistent eight-slot pocket for each player UUID. */
public final class DeepPocketHandler {
    private static final int STORAGE_SIZE = 8;
    private static final Map<UUID, NonNullList<ItemStack>> CONTENTS = new ConcurrentHashMap<>();

    private DeepPocketHandler() {}

    public static void open(ServerPlayer player) {
        NonNullList<ItemStack> saved = contents(player);
        boolean[] loading = {true};
        // ChestMenu's built-in layout is nine columns wide. Keep a ninth backing
        // container entry for construction, but remove its Slot entirely so the
        // player sees and can use exactly eight pocket slots.
        SimpleContainer container = new SimpleContainer(9) {
            @Override
            public boolean canPlaceItem(int slot, ItemStack stack) {
                return slot >= 0 && slot < STORAGE_SIZE
                        && !stack.isEmpty() && !stack.is(ModItems.DEEP_POCKET);
            }

            @Override
            public void setChanged() {
                super.setChanged();
                if (loading[0]) return;
                NonNullList<ItemStack> updated = NonNullList.withSize(STORAGE_SIZE, ItemStack.EMPTY);
                for (int i = 0; i < STORAGE_SIZE; i++) {
                    if (!getItem(i).isEmpty()) updated.set(i, getItem(i).copy());
                }
                CONTENTS.put(player.getUUID(), updated);
            }
        };

        for (int i = 0; i < STORAGE_SIZE; i++) {
            if (!saved.get(i).isEmpty()) container.setItem(i, saved.get(i).copy());
        }
        loading[0] = false;

        player.openMenu(new SimpleMenuProvider((id, inventory, owner) -> {
            ChestMenu menu = new ChestMenu(MenuType.GENERIC_9x1, id, inventory, container, 1) {
                @Override
                public ItemStack quickMoveStack(Player clicker, int slotIndex) {
                    if (slotIndex < 0 || slotIndex >= this.slots.size()) return ItemStack.EMPTY;
                    Slot slot = this.slots.get(slotIndex);
                    if (!slot.hasItem()) return ItemStack.EMPTY;

                    ItemStack stack = slot.getItem();
                    ItemStack original = stack.copy();
                    // Pocket slots are 0-7. Player inventory begins at 8 because
                    // the unused ninth chest slot is not added to this menu.
                    if (slotIndex < STORAGE_SIZE) {
                        if (!this.moveItemStackTo(stack, STORAGE_SIZE, this.slots.size(), true)) {
                            return ItemStack.EMPTY;
                        }
                    } else if (!this.moveItemStackTo(stack, 0, STORAGE_SIZE, false)) {
                        return ItemStack.EMPTY;
                    }

                    if (stack.isEmpty()) slot.set(ItemStack.EMPTY);
                    else slot.setChanged();
                    if (stack.getCount() == original.getCount()) return ItemStack.EMPTY;
                    slot.onTake(clicker, stack);
                    return original;
                }
            };
            // Remove the ninth chest slot instead of filling it with a barrier.
            // This leaves exactly eight accessible storage slots in the menu.
            menu.slots.remove(STORAGE_SIZE);
            return menu;
        }, Component.literal("Personal Pocket")));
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
