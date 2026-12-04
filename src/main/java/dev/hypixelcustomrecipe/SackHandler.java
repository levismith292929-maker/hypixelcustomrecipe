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
import net.minecraft.world.inventory.MenuType;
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
            if(!stored.isEmpty() && ItemStack.isSameItemSameComponents(stored,stack)
                    && stored.getCount()+stack.getCount()<=stored.getMaxStackSize()) {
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
        boolean[] loading={true};
        SimpleContainer container=new SimpleContainer(SIZE) {
            @Override public void setChanged() {
                super.setChanged();
                if(!loading[0]) {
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
                new ChestMenu(MenuType.GENERIC_9x6,id,inventory,container,6),Component.literal(title)));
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
    private static Type category(ItemStack stack) {
        String id=BuiltInRegistries.ITEM.getKey(stack.getItem()).getPath();
        if(id.matches(".*(wheat|seed|carrot|potato|beetroot|melon|pumpkin|sugar_cane|cactus|nether_wart|cocoa|sweet_berries|apple|hay_block|mushroom|flower).*")) return Type.FARMING;
        if(id.matches(".*(rotten_flesh|bone|string|gunpowder|spider_eye|ender_pearl|blaze_rod|ghast_tear|slime_ball|magma_cream|leather|feather|arrow|prismarine_shard).*")) return Type.COMBAT;
        if(id.matches(".*(stone|cobblestone|deepslate|ore|raw_|ingot|nugget|diamond|emerald|lapis|redstone|coal|quartz|amethyst|copper|gold|iron|flint|gravel|sand|clay|gemstone).*")) return Type.MINING;
        return null;
    }
}
