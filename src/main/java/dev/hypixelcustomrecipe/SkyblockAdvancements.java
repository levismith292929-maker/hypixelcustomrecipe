package dev.hypixelcustomrecipe;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.core.registries.BuiltInRegistries;
import java.util.regex.Pattern;

public final class SkyblockAdvancements {
 private static final Pattern STARRED=Pattern.compile(".*_[1-5]star$|.*_3star_void$");
 private SkyblockAdvancements(){}
 public static void initialize(){
  ServerTickEvents.END_SERVER_TICK.register(server->{for(ServerPlayer p:server.getPlayerList().getPlayers())scan(p);});
  ServerLivingEntityEvents.AFTER_DEATH.register((entity,source)->{Entity attacker=source.getEntity();if(attacker instanceof ServerPlayer p&&BuiltInRegistries.ENTITY_TYPE.getKey(entity.getType()).getPath().contains("voidridden"))award(p,"voidridden","first_kill");});
 }
 public static void award(ServerPlayer p,String category,String achievement){awardOne(p,category+"/root");if(achievement!=null&&!achievement.isBlank())awardOne(p,category+"/"+achievement);}
 private static void awardOne(ServerPlayer p,String path){var holder=((net.minecraft.server.level.ServerLevel)p.level()).getServer().getAdvancements().get(Identifier.fromNamespaceAndPath("hypixelcustomrecipe",path));if(holder!=null)p.getAdvancements().award(holder,"unlock");}
 private static void scan(ServerPlayer p){
  boolean armor=false,star=false,three=false,tool=false,drill=false,custom=false,rare=false;int armorCount=0;
  for(ItemStack s:p.getInventory().getNonEquipmentItems()){if(s.isEmpty())continue;Identifier k=BuiltInRegistries.ITEM.getKey(s.getItem());if(!k.getNamespace().equals("minecraft")){custom=true;String n=k.getPath();if(n.contains("soul")||n.contains("void")||n.contains("necron_core")||n.contains("star_shard"))rare=true;if(n.contains("drill")||n.endsWith("_hoe")||n.contains("pickaxe"))tool=true;if(n.contains("drill"))drill=true;if(STARRED.matcher(n).matches()){star=true;if(n.contains("3star"))three=true;}}}
  for(ItemStack s:java.util.List.of(p.getItemBySlot(net.minecraft.world.entity.EquipmentSlot.HEAD),p.getItemBySlot(net.minecraft.world.entity.EquipmentSlot.CHEST),p.getItemBySlot(net.minecraft.world.entity.EquipmentSlot.LEGS),p.getItemBySlot(net.minecraft.world.entity.EquipmentSlot.FEET))){if(s.isEmpty())continue;Identifier k=BuiltInRegistries.ITEM.getKey(s.getItem());if(!k.getNamespace().equals("minecraft")){armor=true;armorCount++;if(STARRED.matcher(k.getPath()).matches()){star=true;if(k.getPath().contains("3star"))three=true;}}}
  if(armor)award(p,"armors","first_set");if(armorCount==4)award(p,"armors","full_set");if(star)award(p,"stars","first_star");if(three)award(p,"stars","three_stars");if(tool)award(p,"tools","first_tool");if(drill)award(p,"tools","master_miner");if(custom)award(p,"items","first_unique");if(rare)award(p,"items","rare_find");
  for(ItemStack s:p.getInventory().getNonEquipmentItems())if(!s.isEmpty()&&BuiltInRegistries.ITEM.getKey(s.getItem()).getPath().equals("soul_shard"))award(p,"voidridden","soul_shard");
 }
}