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
        ItemStack locked = new ItemStack(Items.GRAY_STAINED_GLASS_PANE);
        locked.set(DataComponents.CUSTOM_NAME, Component.literal("Personal Pocket"));
        locked.set(DataComponents.LORE, new net.minecraft.world.item.component.ItemLore(
                java.util.List.of(Component.literal("8 shared storage slots"))));
        container.setItem(8, locked);
        loading[0] = false;

        player.openMenu(new SimpleMenuProvider((id, inventory, owner) -> {
            ChestMenu menu = new ChestMenu(MenuType.GENERIC_9x1, id, inventory, container, 1);
            // The ninth cell is only a label; the other eight are normal inventory slots.
            menu.slots.set(8, new Slot(container, 8, 8 + 8 * 18, 18) {
                @Override public boolean mayPickup(Player player) { return false; }
                @Override public boolean mayPlace(ItemStack stack) { return false; }
            });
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
