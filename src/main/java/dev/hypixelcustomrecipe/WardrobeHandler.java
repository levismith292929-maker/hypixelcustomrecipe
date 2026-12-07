package dev.hypixelcustomrecipe;

import com.mojang.serialization.Codec;
import com.mojang.serialization.JsonOps;
import com.google.gson.JsonElement;
import com.google.gson.JsonParser;
import net.minecraft.ChatFormatting;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.SimpleMenuProvider;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.inventory.ChestMenu;
import net.minecraft.world.inventory.ContainerInput;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.ItemLore;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/** Persistent armor presets with quick equip, overwrite, and clear controls. */
public final class WardrobeHandler {
    private static final int SET_COUNT = 9;
    private static final int MENU_SIZE = 54;
    private static final int[] DISPLAY_SLOTS = {10, 13, 16, 19, 22, 25, 28, 31, 34};
    private static final EquipmentSlot[] ARMOR_SLOTS = {
            EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET
    };
    private static final Codec<Map<String, ItemStack>> STACK_MAP =
            Codec.unboundedMap(Codec.STRING, ItemStack.CODEC);
    private static final Map<UUID, Map<Integer, List<ItemStack>>> SETS = new ConcurrentHashMap<>();
    private static final Map<UUID, OpenWardrobe> OPEN = new ConcurrentHashMap<>();
    private static final Map<UUID, Boolean> CLEAR_MODE = new ConcurrentHashMap<>();

    private record OpenWardrobe(int containerId, SimpleContainer inventory) {}

    private WardrobeHandler() {}

    public static void open(ServerPlayer player) {
        SimpleContainer inventory = new SimpleContainer(MENU_SIZE) {
            @Override public boolean canPlaceItem(int slot, ItemStack stack) { return false; }
        };
        refresh(player, inventory);
        int id = player.openMenu(new SimpleMenuProvider(
                (containerId, playerInventory, owner) ->
                        new ChestMenu(MenuType.GENERIC_9x6, containerId, playerInventory, inventory, 6),
                Component.literal("Wardrobe"))).orElse(-1);
        OPEN.put(player.getUUID(), new OpenWardrobe(id, inventory));
        CLEAR_MODE.put(player.getUUID(), false);
    }

    public static boolean handleMenuClick(ServerPlayer player, int slot, int button, ContainerInput clickType) {
        OpenWardrobe open = OPEN.get(player.getUUID());
        if (open == null || player.containerMenu.containerId != open.containerId()) return false;
        if (slot < 0 || slot >= MENU_SIZE) return false;
        if (clickType != ContainerInput.PICKUP) return true;
        if (button != 0 && button != 1) return true;

        if (slot == 45) {
            OPEN.remove(player.getUUID());
            SkyblockMenuHandler.openMain(player);
            return true;
        }
        if (slot == 47) {
            CLEAR_MODE.put(player.getUUID(), !CLEAR_MODE.getOrDefault(player.getUUID(), false));
            refresh(player, open.inventory());
            return true;
        }
        if (slot == 49) {
            int empty = firstEmpty(player);
            if (empty < 0) {
                player.sendSystemMessage(Component.literal("Your Wardrobe is full.").withStyle(ChatFormatting.RED));
            } else {
                saveSet(player, empty);
                player.sendSystemMessage(Component.literal("Saved your armor to Wardrobe Slot " + (empty + 1) + ".")
                        .withStyle(ChatFormatting.GREEN));
            }
            refresh(player, open.inventory());
            return true;
        }

        int setIndex = displayIndex(slot);
        if (setIndex < 0) return true;
        if (setIndex >= unlockedSlotCount(player)) {
            player.sendSystemMessage(Component.literal("Reach SkyBlock Level " + requiredLevel(setIndex)
                    + " to unlock this Wardrobe slot.").withStyle(ChatFormatting.RED));
            return true;
        }
        if (CLEAR_MODE.getOrDefault(player.getUUID(), false)) {
            if (hasSet(player, setIndex)) {
                List<ItemStack> removed = sets(player).remove(setIndex);
                returnArmorToPlayer(player, removed);
                player.sendSystemMessage(Component.literal("Cleared Wardrobe Slot " + (setIndex + 1) + ".")
                        .withStyle(ChatFormatting.YELLOW));
            }
        } else if (button == 1) {
            if (saveSet(player, setIndex)) {
                player.sendSystemMessage(Component.literal("Saved your current armor to Wardrobe Slot " + (setIndex + 1) + ".")
                        .withStyle(ChatFormatting.GREEN));
            } else {
                player.sendSystemMessage(Component.literal("Equip at least one armor piece before saving a set.")
                        .withStyle(ChatFormatting.RED));
            }
        } else if (hasSet(player, setIndex)) {
            equipSet(player, setIndex);
            player.sendSystemMessage(Component.literal("Equipped Wardrobe Slot " + (setIndex + 1) + ".")
                    .withStyle(ChatFormatting.GREEN));
        } else if (saveSet(player, setIndex)) {
            player.sendSystemMessage(Component.literal("Saved your current armor to Wardrobe Slot " + (setIndex + 1) + ".")
                    .withStyle(ChatFormatting.GREEN));
        } else {
            player.sendSystemMessage(Component.literal("Equip at least one armor piece before saving a set.")
                    .withStyle(ChatFormatting.RED));
        }
        refresh(player, open.inventory());
        return true;
    }

    private static int displayIndex(int slot) {
        for (int i = 0; i < DISPLAY_SLOTS.length; i++) if (DISPLAY_SLOTS[i] == slot) return i;
        return -1;
    }

    private static Map<Integer, List<ItemStack>> sets(ServerPlayer player) {
        return SETS.computeIfAbsent(player.getUUID(), ignored -> new ConcurrentHashMap<>());
    }

    private static boolean hasSet(ServerPlayer player, int index) {
        List<ItemStack> set = sets(player).get(index);
        return set != null && set.stream().anyMatch(stack -> !stack.isEmpty());
    }

    private static int unlockedSlotCount(ServerPlayer player) {
        int level = SkyblockPlayerState.get(player).level();
        if (level >= 10) return 9;
        if (level >= 7) return 8;
        if (level >= 4) return 6;
        if (level >= 2) return 5;
        if (level >= 1) return 4;
        return 3;
    }

    private static int requiredLevel(int index) {
        return switch (index) {
            case 0, 1, 2 -> 0;
            case 3 -> 1;
            case 4 -> 2;
            case 5 -> 4;
            case 6, 7 -> 7;
            default -> 10;
        };
    }

    private static int firstEmpty(ServerPlayer player) {
        for (int i = 0; i < unlockedSlotCount(player); i++) if (!hasSet(player, i)) return i;
        return -1;
    }

    private static boolean saveSet(ServerPlayer player, int index) {
        List<ItemStack> current = new ArrayList<>(ARMOR_SLOTS.length);
        boolean hasArmor = false;
        for (EquipmentSlot slot : ARMOR_SLOTS) {
            ItemStack stack = player.getItemBySlot(slot);
            current.add(stack.isEmpty() ? ItemStack.EMPTY : stack.copy());
            hasArmor |= !stack.isEmpty();
        }
        if (!hasArmor) return false;
        List<ItemStack> replaced = sets(player).put(index, current);
        returnArmorToPlayer(player, replaced);
        for (EquipmentSlot slot : ARMOR_SLOTS) player.setItemSlot(slot, ItemStack.EMPTY);
        return true;
    }

    private static void equipSet(ServerPlayer player, int index) {
        List<ItemStack> saved = sets(player).get(index);
        if (saved == null || saved.size() != ARMOR_SLOTS.length) return;
        List<ItemStack> previous = new ArrayList<>(ARMOR_SLOTS.length);
        for (EquipmentSlot slot : ARMOR_SLOTS) {
            ItemStack old = player.getItemBySlot(slot);
            previous.add(old.isEmpty() ? ItemStack.EMPTY : old.copy());
        }
        for (int i = 0; i < ARMOR_SLOTS.length; i++) {
            ItemStack next = saved.get(i);
            player.setItemSlot(ARMOR_SLOTS[i], next.isEmpty() ? ItemStack.EMPTY : next.copy());
        }
        if (previous.stream().anyMatch(stack -> !stack.isEmpty())) {
            sets(player).put(index, previous);
        } else {
            sets(player).remove(index);
        }
    }

    private static void returnArmorToPlayer(ServerPlayer player, List<ItemStack> armor) {
        if (armor == null) return;
        for (ItemStack stack : armor) {
            if (stack.isEmpty()) continue;
            ItemStack returned = stack.copy();
            if (!player.getInventory().add(returned)) player.drop(returned, false);
        }
    }

    private static void refresh(ServerPlayer player, SimpleContainer inventory) {
        ItemStack pane = named(BuiltInRegistries.ITEM.getValue(Identifier.fromNamespaceAndPath("minecraft", "black_stained_glass_pane")), " ");
        for (int i = 0; i < MENU_SIZE; i++) inventory.setItem(i, pane.copy());
        for (int i = 0; i < SET_COUNT; i++) {
            ItemStack display = displayStack(player, i);
            inventory.setItem(DISPLAY_SLOTS[i], display);
        }
        inventory.setItem(45, named(Items.BARRIER, "Back", "Return to the Menu."));
        boolean clearing = CLEAR_MODE.getOrDefault(player.getUUID(), false);
        ItemStack clear = named(clearing ? Items.FLINT_AND_STEEL : Items.SHEARS,
                "Clear Mode: " + (clearing ? "ON" : "OFF"),
                clearing ? "Click a saved slot to clear it." : "Enable to remove saved armor sets.");
        clear.set(DataComponents.ENCHANTMENT_GLINT_OVERRIDE, clearing);
        inventory.setItem(47, clear);
        inventory.setItem(49, named(Items.CHEST, "Save Current Armor",
                "Save your equipped armor to the first empty unlocked slot.",
                "Right-click a slot to overwrite it."));
        inventory.setItem(53, named(Items.BOOK, "Wardrobe",
                "9 armor sets on one page.",
                "3 slots unlocked at Level 0.",
                "More slots unlock at Levels 1, 2, 4, 7, and 10.",
                "Left-click: equip or save an empty slot.",
                "Right-click: overwrite with your current armor."));
        inventory.setChanged();
    }

    private static ItemStack displayStack(ServerPlayer player, int index) {
        if (index >= unlockedSlotCount(player)) {
            return named(Items.BARRIER, "Wardrobe Slot " + (index + 1) + " - Locked",
                    "Unlocks at SkyBlock Level " + requiredLevel(index) + ".");
        }
        List<ItemStack> set = sets(player).get(index);
        ItemStack display = new ItemStack(Items.ARMOR_STAND);
        if (set != null) {
            for (ItemStack stack : set) {
                if (!stack.isEmpty()) {
                    display = stack.copyWithCount(1);
                    break;
                }
            }
        }
        display.set(DataComponents.CUSTOM_NAME, Component.literal("Wardrobe Slot " + (index + 1))
                .withStyle(ChatFormatting.GOLD));
        List<Component> lore = new ArrayList<>();
        if (set == null || set.stream().allMatch(ItemStack::isEmpty)) {
            lore.add(Component.literal("Empty").withStyle(ChatFormatting.GRAY));
            lore.add(Component.literal("Left-click: save current armor").withStyle(ChatFormatting.YELLOW));
        } else {
            lore.add(Component.literal("Saved armor set").withStyle(ChatFormatting.GREEN));
            for (int i = 0; i < ARMOR_SLOTS.length; i++) {
                ItemStack stack = set.get(i);
                lore.add(Component.literal(armorName(ARMOR_SLOTS[i]) + ": "
                        + (stack.isEmpty() ? "Empty" : stack.getHoverName().getString()))
                        .withStyle(ChatFormatting.GRAY));
            }
            lore.add(Component.literal("Left-click: equip").withStyle(ChatFormatting.YELLOW));
        }
        lore.add(Component.literal("Right-click: overwrite").withStyle(ChatFormatting.YELLOW));
        lore.add(Component.literal("Clear Mode: remove this set").withStyle(ChatFormatting.RED));
        display.set(DataComponents.LORE, new ItemLore(lore));
        display.set(DataComponents.ENCHANTMENT_GLINT_OVERRIDE, set != null);
        return display;
    }

    private static String armorName(EquipmentSlot slot) {
        return switch (slot) {
            case HEAD -> "Helmet";
            case CHEST -> "Chestplate";
            case LEGS -> "Leggings";
            case FEET -> "Boots";
            default -> "Armor";
        };
    }

    private static ItemStack named(net.minecraft.world.item.Item item, String name, String... lore) {
        ItemStack stack = new ItemStack(item);
        stack.set(DataComponents.CUSTOM_NAME, Component.literal(name));
        if (lore.length > 0) {
            List<Component> lines = new ArrayList<>();
            for (String line : lore) lines.add(Component.literal(line));
            stack.set(DataComponents.LORE, new ItemLore(lines));
        }
        return stack;
    }

    public static void save(ServerPlayer player, ValueOutput output) {
        try {
            Map<String, ItemStack> occupied = new TreeMap<>();
            Map<Integer, List<ItemStack>> playerSets = sets(player);
            for (Map.Entry<Integer, List<ItemStack>> entry : playerSets.entrySet()) {
                int setIndex = entry.getKey();
                if (setIndex < 0 || setIndex >= SET_COUNT) continue;
                List<ItemStack> armor = entry.getValue();
                for (int slot = 0; slot < Math.min(ARMOR_SLOTS.length, armor.size()); slot++) {
                    ItemStack stack = armor.get(slot);
                    if (!stack.isEmpty()) occupied.put(setIndex + ":" + slot, stack.copy());
                }
            }
            String json = STACK_MAP.encodeStart(
                    player.registryAccess().createSerializationContext(JsonOps.INSTANCE), occupied)
                    .getOrThrow().toString();
            output.putString("hypixel_wardrobe", json);
        } catch (Exception exception) {
            HypixelCustomRecipe.LOGGER.error("Could not save Wardrobe for {}", player.getGameProfile().name(), exception);
        }
    }

    public static void load(ServerPlayer player, ValueInput input) {
        Map<Integer, List<ItemStack>> loaded = new ConcurrentHashMap<>();
        String json = input.getStringOr("hypixel_wardrobe", "");
        if (!json.isBlank()) {
            try {
                JsonElement root = JsonParser.parseString(json);
                Map<String, ItemStack> decoded = STACK_MAP.parse(
                        player.registryAccess().createSerializationContext(JsonOps.INSTANCE), root).getOrThrow();
                for (Map.Entry<String, ItemStack> entry : decoded.entrySet()) {
                    String[] parts = entry.getKey().split(":", 2);
                    if (parts.length != 2) continue;
                    int setIndex;
                    int armorIndex;
                    try {
                        setIndex = Integer.parseInt(parts[0]);
                        armorIndex = Integer.parseInt(parts[1]);
                    } catch (NumberFormatException ignored) {
                        continue;
                    }
                    if (setIndex < 0 || setIndex >= SET_COUNT || armorIndex < 0
                            || armorIndex >= ARMOR_SLOTS.length || entry.getValue().isEmpty()) continue;
                    List<ItemStack> set = loaded.computeIfAbsent(setIndex,
                            ignored -> new ArrayList<>(List.of(ItemStack.EMPTY, ItemStack.EMPTY,
                                    ItemStack.EMPTY, ItemStack.EMPTY)));
                    set.set(armorIndex, entry.getValue().copy());
                }
            } catch (Exception exception) {
                HypixelCustomRecipe.LOGGER.error("Could not load Wardrobe for {}", player.getGameProfile().name(), exception);
            }
        }
        SETS.put(player.getUUID(), loaded);
    }
}
