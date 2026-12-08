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
    private static final EquipmentSlot[] ARMOR_SLOTS = {
            EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET
    };
    private static final Codec<Map<String, ItemStack>> STACK_MAP =
            Codec.unboundedMap(Codec.STRING, ItemStack.CODEC);
    private static final Map<UUID, Map<Integer, List<ItemStack>>> SETS = new ConcurrentHashMap<>();
    private static final Map<UUID, OpenWardrobe> OPEN = new ConcurrentHashMap<>();
    private static final Map<UUID, Boolean> CLEAR_MODE = new ConcurrentHashMap<>();
    // The preset currently being worn, so switching presets saves worn armor back to its own column.
    private static final Map<UUID, Integer> ACTIVE_OUTFIT = new ConcurrentHashMap<>();
    private static final java.util.Set<UUID> REFRESHING = ConcurrentHashMap.newKeySet();

    private record OpenWardrobe(int containerId, SimpleContainer inventory) {}

    private WardrobeHandler() {}

    public static void open(ServerPlayer player) {
        boolean[] loading = {true};
        SimpleContainer inventory = new SimpleContainer(MENU_SIZE) {
            @Override public boolean canPlaceItem(int slot, ItemStack stack) {
                if (slot < 0 || slot >= 36 || stack.isEmpty()) return false;
                int outfit = outfitIndex(slot);
                int piece = armorPieceIndex(slot);
                // The currently equipped outfit is locked in storage while worn.
                if (outfit == ACTIVE_OUTFIT.getOrDefault(player.getUUID(), -1)) return false;
                return outfit < unlockedSlotCount(player) && stack.get(DataComponents.EQUIPPABLE) != null
                        && stack.get(DataComponents.EQUIPPABLE).slot() == ARMOR_SLOTS[piece];
            }
            @Override public void setChanged() {
                super.setChanged();
                if (loading[0] || REFRESHING.contains(player.getUUID())) return;
                Map<Integer, List<ItemStack>> playerSets = sets(player);
                for (int outfit = 0; outfit < SET_COUNT; outfit++) {
                    List<ItemStack> armor = new ArrayList<>(List.of(
                            ItemStack.EMPTY, ItemStack.EMPTY, ItemStack.EMPTY, ItemStack.EMPTY));
                    boolean occupied = false;
                    for (int piece = 0; piece < 4; piece++) {
                        ItemStack stack = getItem(menuIndex(outfit, piece));
                        if (!stack.isEmpty()) { armor.set(piece, stack.copy()); occupied = true; }
                    }
                    if (occupied) playerSets.put(outfit, armor);
                    else playerSets.remove(outfit);
                }
            }
        };
        refresh(player, inventory);
        loading[0] = false;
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
        // Storage slots belonging to the currently equipped outfit are locked.
        // This blocks pickup, swap, shift-click, and other click actions until another
        // outfit is equipped (or the player unequips it through the wardrobe).
        if (slot < 36) {
            if (outfitIndex(slot) == ACTIVE_OUTFIT.getOrDefault(player.getUUID(), -1)) return true;
            return false;
        }
        if (clickType != ContainerInput.PICKUP || (button != 0 && button != 1)) return true;
        if (slot == 45) {
            OPEN.remove(player.getUUID());
            SkyblockMenuHandler.openMain(player);
            return true;
        }
        if (slot == 46) {
            CLEAR_MODE.put(player.getUUID(), !CLEAR_MODE.getOrDefault(player.getUUID(), false));
            refresh(player, open.inventory());
            return true;
        }
        if (slot >= 36 && slot <= 44) {
            int outfit = slot - 36;
            if (outfit >= unlockedSlotCount(player)) {
                player.sendSystemMessage(Component.literal("Reach SkyBlock Level " + requiredLevel(outfit)
                        + " to unlock this Wardrobe slot.").withStyle(ChatFormatting.RED));
                return true;
            }
            if (CLEAR_MODE.getOrDefault(player.getUUID(), false)) {
                List<ItemStack> removed = sets(player).remove(outfit);
                if (ACTIVE_OUTFIT.getOrDefault(player.getUUID(), -1) == outfit) {
                    ACTIVE_OUTFIT.remove(player.getUUID());
                }
                returnArmorToPlayer(player, removed);
                player.sendSystemMessage(Component.literal("Cleared Wardrobe Slot " + (outfit + 1) + ".")
                        .withStyle(ChatFormatting.YELLOW));
            } else {
                equipSet(player, outfit);
                player.sendSystemMessage(Component.literal("Equipped Wardrobe Slot " + (outfit + 1) + ".")
                        .withStyle(ChatFormatting.GREEN));
            }
            refresh(player, open.inventory());
            return true;
        }
        return true;
    }

    /** GUI layout: each column is one outfit; rows are helmet, chestplate, leggings, boots. */
    private static int menuIndex(int outfit, int piece) {
        return piece * SET_COUNT + outfit;
    }

    private static int outfitIndex(int slot) {
        return slot % SET_COUNT;
    }

    private static int armorPieceIndex(int slot) {
        return slot / SET_COUNT;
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

        List<ItemStack> worn = new ArrayList<>(ARMOR_SLOTS.length);
        boolean wearingAnything = false;
        for (EquipmentSlot slot : ARMOR_SLOTS) {
            ItemStack current = player.getItemBySlot(slot);
            worn.add(current.isEmpty() ? ItemStack.EMPTY : current.copy());
            wearingAnything |= !current.isEmpty();
        }

        int previousOutfit = ACTIVE_OUTFIT.getOrDefault(player.getUUID(), -1);
        // Return the currently worn armor to the preset it came from, never to the
        // preset being selected. This keeps every outfit's column independent.
        if (previousOutfit >= 0 && previousOutfit < SET_COUNT && wearingAnything) {
            sets(player).put(previousOutfit, worn);
        } else if (wearingAnything) {
            // Armor worn before the first Wardrobe selection has no preset column.
            // Put it safely in the player's inventory rather than overwrite an outfit.
            returnArmorToPlayer(player, worn);
        }

        for (int i = 0; i < ARMOR_SLOTS.length; i++) {
            ItemStack next = saved.get(i);
            player.setItemSlot(ARMOR_SLOTS[i], next.isEmpty() ? ItemStack.EMPTY : next.copy());
        }
        ACTIVE_OUTFIT.put(player.getUUID(), index);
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
        REFRESHING.add(player.getUUID());
        try {
        ItemStack pane = named(BuiltInRegistries.ITEM.getValue(Identifier.fromNamespaceAndPath("minecraft", "black_stained_glass_pane")), " ");
        for (int i = 0; i < MENU_SIZE; i++) inventory.setItem(i, pane.copy());
        for (int outfit = 0; outfit < SET_COUNT; outfit++) {
            List<ItemStack> set = sets(player).get(outfit);
            for (int piece = 0; piece < 4; piece++) {
                int slot = menuIndex(outfit, piece);
                if (outfit >= unlockedSlotCount(player)) {
                    inventory.setItem(slot, named(Items.BARRIER, "Locked",
                            "Wardrobe Slot " + (outfit + 1),
                            "Unlocks at SkyBlock Level " + requiredLevel(outfit) + "."));
                } else if (set != null && piece < set.size() && !set.get(piece).isEmpty()) {
                    inventory.setItem(slot, set.get(piece).copy());
                } else {
                    inventory.setItem(slot, ItemStack.EMPTY);
                }
            }
            inventory.setItem(36 + outfit, named(Items.ARMOR_STAND, "Equip Outfit " + (outfit + 1),
                    "Click to equip this complete armor set without swapping outfit columns.",
                    "Your previously worn Wardrobe set stays saved in its original column.",
                    "The equipped outfit is locked in storage while worn.",
                    "Store individual armor pieces in the four slots above."));
        }
        inventory.setItem(45, named(Items.BARRIER, "Back", "Return to the Menu."));
        boolean clearing = CLEAR_MODE.getOrDefault(player.getUUID(), false);
        ItemStack clear = named(clearing ? Items.FLINT_AND_STEEL : Items.SHEARS,
                "Clear Mode: " + (clearing ? "ON" : "OFF"),
                clearing ? "Click an outfit button to clear that set." : "Enable to clear an outfit.");
        clear.set(DataComponents.ENCHANTMENT_GLINT_OVERRIDE, clearing);
        inventory.setItem(46, clear);
        inventory.setItem(53, named(Items.BOOK, "Wardrobe",
                "Hypixel-style draggable armor storage.",
                "Rows: Helmet, Chestplate, Leggings, Boots.",
                "Place or remove each armor piece individually.",
                "Use the Equip Outfit buttons in the fifth row.",
                "Armor in your currently equipped outfit is locked and cannot be taken.",
                "Switch outfits to unlock the previous outfit's armor.",
                "3 outfits unlocked at Level 0; more at Levels 1, 2, 4, 7, and 10."));
        } finally {
            REFRESHING.remove(player.getUUID());
        }
    }

    private static ItemStack displayStack(ServerPlayer player, int index, int piece) {
        List<ItemStack> set = sets(player).get(index);
        if (set == null || piece >= set.size() || set.get(piece).isEmpty()) return ItemStack.EMPTY;
        return set.get(piece).copy();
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
            Integer activeOutfit = ACTIVE_OUTFIT.get(player.getUUID());
            if (activeOutfit != null && activeOutfit >= 0 && activeOutfit < SET_COUNT) {
                output.putString("hypixel_wardrobe_active", Integer.toString(activeOutfit));
            }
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
        String active = input.getStringOr("hypixel_wardrobe_active", "");
        try {
            int activeIndex = Integer.parseInt(active);
            if (activeIndex >= 0 && activeIndex < SET_COUNT) ACTIVE_OUTFIT.put(player.getUUID(), activeIndex);
            else ACTIVE_OUTFIT.remove(player.getUUID());
        } catch (NumberFormatException ignored) {
            ACTIVE_OUTFIT.remove(player.getUUID());
        }
    }
}
