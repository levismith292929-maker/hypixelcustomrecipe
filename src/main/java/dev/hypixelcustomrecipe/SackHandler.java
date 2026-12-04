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
                return true;
            }
        }
        for(int i=0;i<SIZE;i++) if(items.get(i).isEmpty()) {
            items.set(i,stack.copy());
            return true;
        }
        return false;
    }

    public static void open(ServerPlayer player, ItemStack sack) {
        Type type=typeOfSack(sack);
        if(type==null) return;
        NonNullList<ItemStack> saved=contents(player,type);
        // Older versions allowed arbitrary items in the menu. Return those
        // invalid stacks to the player's inventory instead of keeping them in
        // the wrong sack after this update.
        for (int i = 0; i < SIZE; i++) {
            ItemStack stored = saved.get(i);
            if (!stored.isEmpty() && category(stored) != type) {
                ItemStack returned = stored.copy();
                saved.set(i, ItemStack.EMPTY);
                if (!player.getInventory().add(returned)) player.drop(returned, false);
            }
        }
        boolean[] loading={true};
        boolean[] compacting={false};
        SimpleContainer container=new SimpleContainer(SIZE) {
            @Override public boolean canPlaceItem(int slot, ItemStack stack) {
                return category(stack) == type;
            }

            // Sack entries are virtual stacks: automatic pickup can accumulate
            // more than a normal inventory stack in one visible slot.
            @Override public int getMaxStackSize() {
                return Integer.MAX_VALUE;
            }

            @Override public void setChanged() {
                super.setChanged();
                if(!loading[0] && !compacting[0]) {
                    compacting[0]=true;
                    for(int i=0;i<SIZE;i++) {
                        ItemStack first=getItem(i);
                        if(first.isEmpty()) continue;
                        for(int j=i+1;j<SIZE;j++) {
                            ItemStack other=getItem(j);
                            if(!other.isEmpty() && ItemStack.isSameItemSameComponents(first,other)) {
                                first.grow(other.getCount());
                                super.setItem(j,ItemStack.EMPTY);
                            }
                        }
                    }
                    compacting[0]=false;
                    NonNullList<ItemStack> next=NonNullList.withSize(SIZE,ItemStack.EMPTY);
                    for(int i=0;i<SIZE;i++) next.set(i,getItem(i).copy());
                    contents(player,type,next);
                }
            }
        };
        for(int i=0;i<SIZE;i++) container.setItem(i,saved.get(i).copy());
        loading[0]=false;
        String title=switch(type){case MINING->"Mining Sack";case COMBAT->"Combat Sack";case FARMING->"Farming Sack";};
        player.openMenu(new SimpleMenuProvider((id,inventory,owner)->
                new ChestMenu(MenuType.GENERIC_9x6,id,inventory,container,6) {
                    @Override public void clicked(int slotId,int button,ContainerInput clickType,Player clicker) {
                        if(slotId>=0 && slotId<SIZE && clicker instanceof ServerPlayer serverPlayer
                                && getCarried().isEmpty()) {
                            ItemStack stored=container.getItem(slotId);
                            if(!stored.isEmpty()) {
                                int amount;
                                if(clickType==ContainerInput.QUICK_MOVE) amount=stored.getCount();
                                else if(clickType==ContainerInput.PICKUP && button==0)
                                    amount=Math.min(stored.getCount(),stored.getMaxStackSize());
                                else if(clickType==ContainerInput.PICKUP && button==1) amount=1;
                                else { super.clicked(slotId,button,clickType,clicker); return; }
                                ItemStack withdrawn=stored.copyWithCount(amount);
                                serverPlayer.getInventory().add(withdrawn);
                                if(!withdrawn.isEmpty()) serverPlayer.drop(withdrawn,false);
                                stored.shrink(amount);
                                container.setItem(slotId,stored.isEmpty()?ItemStack.EMPTY:stored);
                                return;
                            }
                        }
                        super.clicked(slotId,button,clickType,clicker);
                    }
                },Component.literal(title)));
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
        }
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
            "wheat", "wheat_seeds", "carrot", "potato", "poisonous_potato",
            "beetroot", "beetroot_seeds", "melon", "melon_slice", "pumpkin",
            "sugar_cane", "cactus", "nether_wart", "cocoa_beans",
            "sweet_berries", "glow_berries", "apple", "hay_block",
            "brown_mushroom", "red_mushroom", "mushroom_stew",
            "dandelion", "poppy", "blue_orchid", "allium", "azure_bluet",
            "red_tulip", "orange_tulip", "white_tulip", "pink_tulip",
            "oxeye_daisy", "cornflower", "lily_of_the_valley",
            "sunflower", "lilac", "rose_bush", "peony",
            "fern", "large_fern", "short_grass", "tall_grass",
            "vine", "lily_pad", "sea_pickle", "kelp", "dried_kelp"
    );
    private static final java.util.Set<String> COMBAT_ITEMS = java.util.Set.of(
            "rotten_flesh", "bone", "string", "gunpowder", "spider_eye",
            "fermented_spider_eye", "ender_pearl", "blaze_rod", "ghast_tear",
            "slime_ball", "magma_cream", "leather", "feather", "arrow",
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
    private static final java.util.Set<String> MINING_ITEMS = java.util.Set.of(
            "stone", "cobblestone", "cobbled_deepslate", "deepslate",
            "andesite", "diorite", "granite", "tuff", "calcite",
            "dripstone_block", "blackstone", "basalt", "smooth_basalt",
            "gravel", "flint", "sand", "red_sand", "clay",
            "coal", "charcoal", "raw_iron", "raw_copper", "raw_gold",
            "iron_ingot", "copper_ingot", "gold_ingot", "iron_nugget",
            "gold_nugget", "copper_nugget", "iron_block", "copper_block",
            "gold_block", "diamond", "emerald", "lapis_lazuli",
            "redstone", "quartz", "amethyst_shard", "prismarine",
            "prismarine_bricks", "dark_prismarine", "obsidian",
            "crying_obsidian", "ancient_debris", "netherite_scrap",
            "netherite_ingot", "netherite_block", "diamond_block",
            "emerald_block", "lapis_block", "redstone_block",
            "coal_block", "quartz_block", "amethyst_block",
            "copper_ore", "deepslate_copper_ore", "iron_ore",
            "deepslate_iron_ore", "gold_ore", "deepslate_gold_ore",
            "redstone_ore", "deepslate_redstone_ore", "lapis_ore",
            "deepslate_lapis_ore", "diamond_ore", "deepslate_diamond_ore",
            "emerald_ore", "deepslate_emerald_ore", "coal_ore",
            "deepslate_coal_ore", "nether_quartz_ore", "nether_gold_ore",
            "ruby", "rough_ruby", "flawed_ruby", "fine_ruby", "flawless_ruby", "perfect_ruby",
            "amethyst", "rough_amethyst", "flawed_amethyst", "fine_amethyst", "flawless_amethyst", "perfect_amethyst",
            "amber", "rough_amber", "flawed_amber", "fine_amber", "flawless_amber", "perfect_amber",
            "topaz", "rough_topaz", "flawed_topaz", "fine_topaz", "flawless_topaz", "perfect_topaz",
            "sapphire", "rough_sapphire", "flawed_sapphire", "fine_sapphire", "flawless_sapphire", "perfect_sapphire",
            "jade", "rough_jade", "flawed_jade", "fine_jade", "flawless_jade", "perfect_jade",
            "opal", "rough_opal", "flawed_opal", "fine_opal", "flawless_opal", "perfect_opal",
            "jasper", "rough_jasper", "flawed_jasper", "fine_jasper", "flawless_jasper", "perfect_jasper",
            "rainbow_gem", "mining_essence", "iron_alloy", "drill_bit",
            "enchanted_diamond", "enchanted_diamond_block"
    );

    private static Type category(ItemStack stack) {
        if (stack.isEmpty()) return null;
        String id = BuiltInRegistries.ITEM.getKey(stack.getItem()).getPath();
        if (id.endsWith("_gemstone")) return Type.MINING;
        if (id.equals("farming_essence")) return Type.FARMING;
        if (FARMING_ITEMS.contains(id)) return Type.FARMING;
        if (COMBAT_ITEMS.contains(id)) return Type.COMBAT;
        if (MINING_ITEMS.contains(id)) return Type.MINING;
        return null;
    }
}

