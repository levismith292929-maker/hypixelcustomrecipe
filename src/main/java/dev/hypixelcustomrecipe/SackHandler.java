package dev.hypixelcustomrecipe;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.mojang.serialization.JsonOps;
import net.minecraft.core.NonNullList;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.SimpleMenuProvider;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.ChestMenu;
import net.minecraft.world.inventory.ContainerInput;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;

import java.util.EnumMap;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

public final class SackHandler {
    private enum Type { MINING, COMBAT, FARMING }
    private static final int SIZE=54;
    private static final Map<UUID,Map<Type,NonNullList<ItemStack>>> CONTENTS=new ConcurrentHashMap<>();
    private SackHandler() {}

    public static boolean storeIfSupported(ServerPlayer player, ItemStack stack) {
        if(stack.isEmpty()) return false;
        Type type=category(stack);
        if(type==null || !hasSack(player,type)) return false;
        NonNullList<ItemStack> items=contents(player,type);
        for(ItemStack stored:items) {
            if(!stored.isEmpty() && ItemStack.isSameItemSameComponents(stored,stack)) {
                stored.grow(stack.getCount());
                refreshSackGlint(player,type);
                return true;
            }
        }
        for(int i=0;i<SIZE;i++) if(items.get(i).isEmpty()) {
            items.set(i,stack.copy());
            refreshSackGlint(player,type);
            return true;
        }
        return false;
    }

    public static void open(ServerPlayer player, ItemStack sack) {
        Type type=typeOfSack(sack);
        if(type==null) return;
        NonNullList<ItemStack> saved=contents(player,type);
        refreshSackGlint(player,type);
        // Remove legacy entries that do not belong in this sack.
        for(int i=0;i<SIZE;i++) {
            ItemStack stored=saved.get(i);
            if(!stored.isEmpty() && category(stored)!=type) {
                ItemStack returned=stored.copy();
                saved.set(i,ItemStack.EMPTY);
                if(!player.getInventory().add(returned)) player.drop(returned,false);
            }
        }

        java.util.List<net.minecraft.world.item.Item> catalog=supportedItems(type);
        final int pageSize=45;
        final int pageCount=Math.max(1,(catalog.size()+pageSize-1)/pageSize);
        final int[] page={0};
        SimpleContainer menuInventory=new SimpleContainer(SIZE);
        Runnable refresh=()->{
            for(int i=0;i<SIZE;i++) menuInventory.setItem(i,ItemStack.EMPTY);
            int from=page[0]*pageSize;
            int to=Math.min(catalog.size(),from+pageSize);
            for(int index=from;index<to;index++) {
                net.minecraft.world.item.Item item=catalog.get(index);
                ItemStack display=null;
                for(ItemStack stored:saved) if(!stored.isEmpty() && stored.getItem()==item) {
                    display=stored.copyWithCount(1);
                    break;
                }
                if(display==null) display=new ItemStack(item);
                int amount=storedAmount(saved,item);
                display.set(net.minecraft.core.component.DataComponents.LORE,
                        new net.minecraft.world.item.component.ItemLore(java.util.List.of(
                                Component.literal("Stored: "+amount),
                                Component.literal("Left-click: withdraw a stack"),
                                Component.literal("Right-click: withdraw 1"),
                                Component.literal("Shift-click: withdraw all"))));
                // Stored entries visibly glint in the catalogue.
                display.set(net.minecraft.core.component.DataComponents.ENCHANTMENT_GLINT_OVERRIDE, amount > 0);
                menuInventory.setItem(index-from,display);
            }
            ItemStack previous=new ItemStack(page[0]>0?net.minecraft.world.item.Items.ARROW:net.minecraft.world.item.Items.BARRIER);
            previous.set(net.minecraft.core.component.DataComponents.CUSTOM_NAME,
                    Component.literal(page[0]>0?"Previous Page":" "));
            menuInventory.setItem(45,previous);
            ItemStack deposit=new ItemStack(net.minecraft.world.item.Items.CHEST);
            deposit.set(net.minecraft.core.component.DataComponents.CUSTOM_NAME,Component.literal("Deposit Items"));
            deposit.set(net.minecraft.core.component.DataComponents.LORE,
                    new net.minecraft.world.item.component.ItemLore(java.util.List.of(
                            Component.literal("Click to store all matching items"),
                            Component.literal("from your inventory in this sack."))));
            menuInventory.setItem(47,deposit);
            ItemStack pageInfo=new ItemStack(net.minecraft.world.item.Items.PAPER);
            pageInfo.set(net.minecraft.core.component.DataComponents.CUSTOM_NAME,
                    Component.literal("Page "+(page[0]+1)+" / "+pageCount));
            menuInventory.setItem(49,pageInfo);
            ItemStack next=new ItemStack(page[0]+1<pageCount?net.minecraft.world.item.Items.ARROW:net.minecraft.world.item.Items.BARRIER);
            next.set(net.minecraft.core.component.DataComponents.CUSTOM_NAME,
                    Component.literal(page[0]+1<pageCount?"Next Page":" "));
            menuInventory.setItem(53,next);
        };
        refresh.run();
        String title=switch(type){case MINING->"Mining Sack";case COMBAT->"Combat Sack";case FARMING->"Farming Sack";};
        player.openMenu(new SimpleMenuProvider((id,inventory,owner)->
                new ChestMenu(MenuType.GENERIC_9x6,id,inventory,menuInventory,6) {
                    @Override public void clicked(int slotId,int button,ContainerInput clickType,Player clicker) {
                        if(!(clicker instanceof ServerPlayer serverPlayer)) return;
                        if(slotId==45 && clickType==ContainerInput.PICKUP && button==0) {
                            if(page[0]>0) page[0]--;
                            refresh.run();
                            return;
                        }
                        if(slotId==53 && clickType==ContainerInput.PICKUP && button==0) {
                            if(page[0]+1<pageCount) page[0]++;
                            refresh.run();
                            return;
                        }
                        if(slotId==47 && clickType==ContainerInput.PICKUP && button==0) {
                            int deposited=depositInventory(serverPlayer,type);
                            serverPlayer.connection.send(new net.minecraft.network.protocol.game.ClientboundSetActionBarTextPacket(Component.literal("Deposited "+deposited+" items.")));
                            refreshSackGlint(serverPlayer,type);
                            refresh.run();
                            return;
                        }
                        if(slotId>=0 && slotId<pageSize && getCarried().isEmpty()) {
                            int catalogIndex=page[0]*pageSize+slotId;
                            if(catalogIndex>=catalog.size()) return;
                            net.minecraft.world.item.Item selected=catalog.get(catalogIndex);
                            int available=storedAmount(saved,selected);
                            if(available<=0) return;
                            int amount;
                            if(clickType==ContainerInput.QUICK_MOVE) amount=available;
                            else if(clickType==ContainerInput.PICKUP && button==0)
                                amount=Math.min(available,selected.getDefaultMaxStackSize());
                            else if(clickType==ContainerInput.PICKUP && button==1) amount=1;
                            else return;
                            withdraw(serverPlayer,saved,selected,amount);
                            contents(serverPlayer,type,saved);
                            refreshSackGlint(serverPlayer,type);
                            refresh.run();
                            return;
                        }
                        // The catalog is read-only: no placing, dragging, or taking
                        // decorative controls from the sack interface. Shift-clicking
                        // from the player inventory must not insert into the catalog.
                        if(slotId>=0 && slotId<SIZE) return;
                        if(slotId>=SIZE && clickType==ContainerInput.QUICK_MOVE) return;
                        super.clicked(slotId,button,clickType,clicker);
                    }
                },Component.literal(title)));
    }

    /** True only when every supported item in all three sacks has at least 256 stored. */
    public static boolean isStuffedAllSacks(ServerPlayer player) {
        for (Type type : Type.values()) {
            if (!hasSack(player, type)) return false;
            NonNullList<ItemStack> saved = contents(player, type);
            java.util.List<net.minecraft.world.item.Item> catalog = supportedItems(type);
            if (catalog.isEmpty()) return false;
            for (net.minecraft.world.item.Item item : catalog) {
                if (storedAmount(saved, item) < 256) return false;
            }
        }
        return true;
    }

    private static java.util.List<net.minecraft.world.item.Item> supportedItems(Type type) {
        java.util.List<net.minecraft.world.item.Item> result=new java.util.ArrayList<>();
        for(net.minecraft.world.item.Item item:BuiltInRegistries.ITEM) {
            if(category(new ItemStack(item))==type) result.add(item);
        }
        result.sort(java.util.Comparator.comparing(item->BuiltInRegistries.ITEM.getKey(item).toString()));
        return result;
    }

    private static int depositInventory(ServerPlayer player,Type type) {
        int deposited=0;
        // Only the 36 main inventory slots are eligible; armor and offhand stay untouched.
        for(int slot=0;slot<36;slot++) {
            ItemStack stack=player.getInventory().getItem(slot);
            if(stack.isEmpty() || category(stack)!=type) continue;
            int count=stack.getCount();
            if(storeIfSupported(player,stack)) {
                player.getInventory().setItem(slot,ItemStack.EMPTY);
                deposited+=count;
            }
        }
        return deposited;
    }

    private static int storedAmount(NonNullList<ItemStack> saved,net.minecraft.world.item.Item item) {
        long total=0;
        for(ItemStack stack:saved) if(!stack.isEmpty() && stack.getItem()==item) total+=stack.getCount();
        return (int)Math.min(Integer.MAX_VALUE,total);
    }

    private static void withdraw(ServerPlayer player,NonNullList<ItemStack> saved,
                                 net.minecraft.world.item.Item item,int amount) {
        int remaining=amount;
        for(int i=0;i<SIZE && remaining>0;i++) {
            ItemStack stored=saved.get(i);
            if(stored.isEmpty() || stored.getItem()!=item) continue;
            int take=Math.min(remaining,stored.getCount());
            int left=take;
            while(left>0) {
                int chunk=Math.min(left,stored.getMaxStackSize());
                ItemStack output=stored.copyWithCount(chunk);
                if(!player.getInventory().add(output)) player.drop(output,false);
                left-=chunk;
            }
            stored.shrink(take);
            if(stored.isEmpty()) saved.set(i,ItemStack.EMPTY);
            remaining-=take;
        }
    }

    public static void save(ServerPlayer player, ValueOutput output) {
        for(Type type:Type.values()) {
            try {
                JsonArray array=new JsonArray();
                var ops=player.registryAccess().createSerializationContext(JsonOps.INSTANCE);
                NonNullList<ItemStack> items=contents(player,type);
                for(int i=0;i<SIZE;i++) if(!items.get(i).isEmpty()) {
                    JsonObject slot=new JsonObject();
                    slot.addProperty("slot",i);
                    slot.add("stack",ItemStack.CODEC.encodeStart(ops,items.get(i)).getOrThrow());
                    array.add(slot);
                }
                output.putString("hypixel_sack_"+type.name().toLowerCase(Locale.ROOT),array.toString());
            } catch(Exception e) {
                HypixelCustomRecipe.LOGGER.error("Could not save {} sack for {}",type,player.getGameProfile().name(),e);
            }
        }
    }

    public static void load(ServerPlayer player, ValueInput input) {
        for(Type type:Type.values()) {
            NonNullList<ItemStack> items=NonNullList.withSize(SIZE,ItemStack.EMPTY);
            String json=input.getStringOr("hypixel_sack_"+type.name().toLowerCase(Locale.ROOT),"");
            if(!json.isBlank()) try {
                JsonArray array=JsonParser.parseString(json).getAsJsonArray();
                var ops=player.registryAccess().createSerializationContext(JsonOps.INSTANCE);
                for(JsonElement element:array) {
                    JsonObject slot=element.getAsJsonObject();
                    int index=slot.get("slot").getAsInt();
                    if(index<0||index>=SIZE) continue;
                    ItemStack stack=ItemStack.CODEC.parse(ops,slot.get("stack")).resultOrPartial(
                            msg->HypixelCustomRecipe.LOGGER.warn("Skipping invalid sack item: {}",msg)).orElse(ItemStack.EMPTY);
                    if(!stack.isEmpty()) items.set(index,stack);
                }
            } catch(Exception e) {
                HypixelCustomRecipe.LOGGER.error("Could not load {} sack for {}",type,player.getGameProfile().name(),e);
            }
            contents(player,type,items);
            refreshSackGlint(player,type);
        }
    }

    private static void refreshSackGlint(ServerPlayer player,Type type) {
        boolean hasStoredItems=false;
        for(ItemStack stored:contents(player,type)) {
            if(!stored.isEmpty()) {
                hasStoredItems=true;
                break;
            }
        }
        for(int i=0;i<player.getInventory().getContainerSize();i++) {
            ItemStack sack=player.getInventory().getItem(i);
            if(typeOfSack(sack)==type) {
                sack.set(net.minecraft.core.component.DataComponents.ENCHANTMENT_GLINT_OVERRIDE,hasStoredItems);
            }
        }
        // Force the updated component to be sent to the client immediately.
        player.getInventory().setChanged();
        player.inventoryMenu.broadcastChanges();
        if (player.containerMenu != player.inventoryMenu) player.containerMenu.broadcastChanges();
    }

    private static NonNullList<ItemStack> contents(ServerPlayer player,Type type) {
        return CONTENTS.computeIfAbsent(player.getUUID(),id->new EnumMap<>(Type.class))
                .computeIfAbsent(type,id->NonNullList.withSize(SIZE,ItemStack.EMPTY));
    }
    private static void contents(ServerPlayer player,Type type,NonNullList<ItemStack> items) {
        CONTENTS.computeIfAbsent(player.getUUID(),id->new EnumMap<>(Type.class)).put(type,items);
    }
    private static boolean hasSack(ServerPlayer p,Type type) {
        for(int i=0;i<p.getInventory().getContainerSize();i++) if(typeOfSack(p.getInventory().getItem(i))==type) return true;
        return false;
    }
    private static Type typeOfSack(ItemStack stack) {
        if(stack.is(ModItems.MINING_SACK)) return Type.MINING;
        if(stack.is(ModItems.COMBAT_SACK)) return Type.COMBAT;
        if(stack.is(ModItems.FARMING_SACK)) return Type.FARMING;
        return null;
    }
    private static final java.util.Set<String> FARMING_ITEMS = java.util.Set.of(
            "wheat", "wheat_seeds", "carrot", "potato", "baked_potato", "poisonous_potato",
            "beetroot", "beetroot_seeds", "melon", "melon_slice", "pumpkin",
            "sugar_cane", "cactus", "nether_wart", "cocoa_beans",
            "sweet_berries", "glow_berries", "apple", "hay_block",
            "brown_mushroom", "red_mushroom", "mushroom_stew",
            "dandelion", "poppy", "blue_orchid", "allium", "azure_bluet",
            "red_tulip", "orange_tulip", "white_tulip", "pink_tulip",
            "oxeye_daisy", "cornflower", "lily_of_the_valley",
            "sunflower", "lilac", "rose_bush", "peony",
            "fern", "large_fern", "short_grass", "tall_grass",
            "vine", "lily_pad", "sea_pickle", "kelp", "dried_kelp", "leather"
    );
    private static final java.util.Set<String> COMBAT_ITEMS = java.util.Set.of(
            "rotten_flesh", "bone", "string", "gunpowder", "spider_eye",
            "fermented_spider_eye", "ender_pearl", "blaze_rod", "ghast_tear",
            "slime_ball", "magma_cream", "feather", "arrow",
            "spectral_arrow", "prismarine_shard", "prismarine_crystals",
            "phantom_membrane", "shulker_shell", "rabbit_hide", "rabbit_foot",
            "rabbit", "cooked_rabbit", "porkchop", "cooked_porkchop",
            "beef", "cooked_beef", "chicken", "cooked_chicken",
            "mutton", "cooked_mutton", "cod", "cooked_cod",
            "salmon", "cooked_salmon", "tropical_fish", "pufferfish",
            "nautilus_shell", "trident", "wither_skeleton_skull",
            "skeleton_skull", "creeper_head", "zombie_head", "dragon_head",
            "music_disc_13", "music_disc_cat", "music_disc_blocks",
            "music_disc_chirp", "music_disc_far", "music_disc_mall",
            "music_disc_mellohi", "music_disc_stal", "music_disc_strad",
            "music_disc_ward", "music_disc_11", "music_disc_wait",
            "music_disc_otherside", "music_disc_5", "music_disc_pigstep",
            "music_disc_relic", "echo_shard", "ominous_trial_key",
            "trial_key", "breeze_rod", "wind_charge"
    );
    // Overworld stone and ore products, plus the explicitly allowed Nether
    // resources (quartz and netherite). End gemstones and unrelated drops are excluded.
    private static final java.util.Set<String> MINING_ITEMS = java.util.Set.of(
            "stone", "cobblestone", "smooth_stone", "stone_bricks", "cracked_stone_bricks",
            "mossy_stone_bricks", "chiseled_stone_bricks", "deepslate", "cobbled_deepslate",
            "polished_deepslate", "deepslate_bricks", "cracked_deepslate_bricks",
            "deepslate_tiles", "cracked_deepslate_tiles", "granite", "polished_granite",
            "diorite", "polished_diorite", "andesite", "polished_andesite",
            "tuff", "polished_tuff", "tuff_bricks", "chiseled_tuff",
            "calcite", "dripstone_block", "obsidian",
            "coal_ore", "deepslate_coal_ore", "iron_ore", "deepslate_iron_ore",
            "copper_ore", "deepslate_copper_ore", "gold_ore", "deepslate_gold_ore",
            "redstone_ore", "deepslate_redstone_ore", "lapis_ore", "deepslate_lapis_ore",
            "diamond_ore", "deepslate_diamond_ore", "emerald_ore", "deepslate_emerald_ore",
            "coal", "raw_iron", "raw_copper", "raw_gold",
            "iron_ingot", "copper_ingot", "gold_ingot",
            "iron_nugget", "copper_nugget", "gold_nugget",
            "diamond", "emerald", "lapis_lazuli", "redstone",
            "coal_block", "iron_block", "copper_block", "gold_block",
            "diamond_block", "emerald_block", "lapis_block", "redstone_block",
            "amethyst_shard", "amethyst_block",
            "nether_quartz_ore", "quartz", "quartz_block",
            "ancient_debris", "netherite_scrap", "netherite_ingot", "netherite_block",
            "mithril_ore", "raw_mithril", "mithril_ingot"
    );

    /** Whether an item belongs in the Farming Sack. */
    public static boolean isFarmingItem(ItemStack stack) {
        if (stack.isEmpty()) return false;
        return FARMING_ITEMS.contains(BuiltInRegistries.ITEM.getKey(stack.getItem()).getPath());
    }

    /** Farming XP counts harvested crop products, never seeds. */
    public static boolean isFarmingXpItem(ItemStack stack) {
        if (!isFarmingItem(stack)) return false;
        String id = BuiltInRegistries.ITEM.getKey(stack.getItem()).getPath();
        return !id.endsWith("_seeds");
    }

    /** Consumes one matching crop/seed from the player's inventory or Farming Sack. */
    public static boolean takeOneFarmingItem(ServerPlayer player, net.minecraft.world.item.Item item) {
        for (int slot = 0; slot < 36; slot++) {
            ItemStack stack = player.getInventory().getItem(slot);
            if (!stack.isEmpty() && stack.is(item)) {
                stack.shrink(1);
                if (stack.isEmpty()) player.getInventory().setItem(slot, ItemStack.EMPTY);
                return true;
            }
        }
        if (!hasSack(player, Type.FARMING)) return false;
        NonNullList<ItemStack> saved = contents(player, Type.FARMING);
        for (int slot = 0; slot < SIZE; slot++) {
            ItemStack stack = saved.get(slot);
            if (!stack.isEmpty() && stack.is(item)) {
                stack.shrink(1);
                if (stack.isEmpty()) saved.set(slot, ItemStack.EMPTY);
                refreshSackGlint(player, Type.FARMING);
                return true;
            }
        }
        return false;
    }

    private static Type category(ItemStack stack) {
        if (stack.isEmpty()) return null;
        String id = BuiltInRegistries.ITEM.getKey(stack.getItem()).getPath();
        if (id.equals("farming_essence")) return Type.FARMING;
        if (FARMING_ITEMS.contains(id)) return Type.FARMING;
        if (COMBAT_ITEMS.contains(id)) return Type.COMBAT;
        if (MINING_ITEMS.contains(id)) return Type.MINING;
        return null;
    }
}

