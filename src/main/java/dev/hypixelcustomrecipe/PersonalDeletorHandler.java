package dev.hypixelcustomrecipe;

import net.minecraft.core.NonNullList;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.SimpleMenuProvider;
import net.minecraft.world.inventory.ChestMenu;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

public final class PersonalDeletorHandler {
    private static final Map<UUID, List<String>> FILTERS = new ConcurrentHashMap<>();
    private PersonalDeletorHandler() {}

    public static void open(ServerPlayer player, ItemStack deletor) {
        int limit = capacity(deletor);
        List<String> saved = FILTERS.computeIfAbsent(player.getUUID(), id -> new ArrayList<>());
        boolean[] loading={true};
        SimpleContainer container = new SimpleContainer(18) {
            @Override public boolean canPlaceItem(int slot, ItemStack stack) {
                return slot < limit && !stack.isEmpty() && !isDeletor(stack);
            }
            @Override public void setChanged() {
                super.setChanged();
                if (loading[0]) return;
                List<String> next = new ArrayList<>();
                for (int i=0;i<limit;i++) {
                    ItemStack item=getItem(i);
                    if(!item.isEmpty()) next.add(BuiltInRegistries.ITEM.getKey(item.getItem()).toString());
                }
                FILTERS.put(player.getUUID(), next);
            }
        };
        for(int i=0;i<Math.min(limit,saved.size());i++) {
            var id=net.minecraft.resources.Identifier.tryParse(saved.get(i));
            if(id!=null) {
                Item item=BuiltInRegistries.ITEM.get(id).map(ref -> ref.value()).orElse(net.minecraft.world.item.Items.AIR);
                if(item!=net.minecraft.world.item.Items.AIR) container.setItem(i,new ItemStack(item));
            }
        }
        // The chest menu is always 9x2, so visibly seal unused filter positions.
        // canPlaceItem and canTakeItem prevent inserting, taking, or shift-clicking panes.
        Item blackGlass = BuiltInRegistries.ITEM.get(
                net.minecraft.resources.Identifier.tryParse("minecraft:black_stained_glass"))
                .map(ref -> ref.value()).orElse(Items.AIR);
        for (int slot = limit; slot < 18; slot++) {
            container.setItem(slot, new ItemStack(blackGlass));
        }
        loading[0]=false;
        player.openMenu(new SimpleMenuProvider((id, inventory, owner) -> {
            ChestMenu menu = new ChestMenu(MenuType.GENERIC_9x2, id, inventory, container, 2);
            // Seal the unused positions at the Slot layer so they cannot be picked up,
            // shift-clicked into, swapped, or dragged out of the menu.
            for (int slot = limit; slot < 18; slot++) {
                menu.slots.set(slot, new Slot(container, slot,
                        8 + (slot % 9) * 18, 18 + (slot / 9) * 18) {
                    @Override public boolean mayPickup(Player player) {
                        return false;
                    }
                    @Override public boolean mayPlace(ItemStack stack) {
                        return false;
                    }
                });
            }
            return menu;
        }, Component.literal("Personal Deletor Filters")));
    }

    public static boolean shouldDelete(ServerPlayer player, ItemStack stack) {
        if (stack.isEmpty() || !hasDeletor(player)) return false;
        return FILTERS.getOrDefault(player.getUUID(), List.of())
                .contains(BuiltInRegistries.ITEM.getKey(stack.getItem()).toString());
    }

    /**
     * Mirrors /clear for the configured item types: remove matching stacks
     * from the player's inventory, rather than killing dropped item entities.
     */
    public static void clearMatchingInventory(ServerPlayer player) {
        if (!hasDeletor(player)) return;
        var inventory = player.getInventory();
        for (int slot = 0; slot < inventory.getContainerSize(); slot++) {
            ItemStack stack = inventory.getItem(slot);
            if (shouldDelete(player, stack)) {
                inventory.setItem(slot, ItemStack.EMPTY);
            }
        }
    }

    public static void save(ServerPlayer player, ValueOutput output) {
        output.putString("hypixel_personal_deletor_filters",
                String.join(",",FILTERS.getOrDefault(player.getUUID(),List.of())));
    }

    public static void load(ServerPlayer player, ValueInput input) {
        String value=input.getStringOr("hypixel_personal_deletor_filters","");
        List<String> filters=new ArrayList<>();
        if(!value.isBlank()) for(String id:value.split(",")) if(!id.isBlank()) filters.add(id);
        FILTERS.put(player.getUUID(),filters);
    }

    private static boolean hasDeletor(ServerPlayer player) {
        for(int i=0;i<player.getInventory().getContainerSize();i++)
            if(isDeletor(player.getInventory().getItem(i))) return true;
        return false;
    }
    private static boolean isDeletor(ItemStack stack) {
        return stack.is(DatapackItems.PERSONAL_DELETOR_1)||stack.is(DatapackItems.PERSONAL_DELETOR_2)
                ||stack.is(DatapackItems.PERSONAL_DELETOR_3)||stack.is(DatapackItems.PERSONAL_DELETOR_4)
                ||stack.is(DatapackItems.PERSONAL_DELETOR_5);
    }
    private static int capacity(ItemStack stack) {
        if(stack.is(DatapackItems.PERSONAL_DELETOR_5)) return 12;
        if(stack.is(DatapackItems.PERSONAL_DELETOR_4)) return 10;
        if(stack.is(DatapackItems.PERSONAL_DELETOR_3)) return 8;
        if(stack.is(DatapackItems.PERSONAL_DELETOR_2)) return 6;
        return 4;
    }
}
