package dev.hypixelcustomrecipe;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.phys.AABB;
import dev.hypixelcustomrecipe.entity.voidridden.VoidriddenRavager;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.animal.feline.Cat;
import net.minecraft.world.item.ItemStack;
import net.minecraft.core.registries.BuiltInRegistries;
import java.util.regex.Pattern;

public final class SkyblockAdvancements {
 private static final Pattern STARRED=Pattern.compile(".*_[1-5]star$|.*_3star_void$");
 private static final Map<UUID,RavagerFight> RAVAGER_FIGHTS=new HashMap<>();
 private static final Set<UUID> LAVA_HANDLED_ITEMS=new HashSet<>();
 private static int advancementTick;
 private static final class RavagerFight { final Map<UUID,PlayerFight> players=new HashMap<>(); }
 private static final class PlayerFight { int ironHits; boolean died; }
 private SkyblockAdvancements(){}
 public static void initialize(){
  ServerLivingEntityEvents.AFTER_DEATH.register((entity,source)->{
   Entity attacker=source.getEntity();
   if(entity instanceof VoidriddenRavager ravager)finishRavagerFight(ravager);
   if(entity instanceof ServerPlayer player)markRavagerPlayerDeath(player);
   if(entity instanceof Cat cat && attacker instanceof ServerPlayer killer && isBlackCat(cat))
    SkyblockPlayerState.get(killer).recordBlackCatKill(killer);
   if(attacker instanceof ServerPlayer p&&BuiltInRegistries.ENTITY_TYPE.getKey(entity.getType()).getPath().contains("voidridden"))award(p,"voidridden","first_kill");
  });
  ServerTickEvents.END_SERVER_TICK.register(server->{
   if(++advancementTick%20!=0)return;
   for(ServerPlayer player:server.getPlayerList().getPlayers())checkFullInventory(player);
  });
 }
 private static boolean isBlackCat(Cat cat){
  String variant=cat.getVariant().unwrapKey().map(Object::toString).orElse("").toLowerCase(java.util.Locale.ROOT);
  return variant.contains("all_black")||variant.contains("cat_variant / minecraft:black");
 }
 private static void checkFullInventory(ServerPlayer player){
  for(int slot=0;slot<36;slot++)if(!player.getInventory().getItem(slot).is(DatapackItems.SOUL_BLADE))return;
  award(player,"items","full_inventory");
 }
 private static void scanLavaItems(ServerLevel world) {
  
  var border=world.getWorldBorder();
  AABB area=new AABB(border.getMinX(),world.getMinY(),border.getMinZ(),border.getMaxX(),world.getMaxY(),border.getMaxZ());
  for(ItemEntity dropped:world.getEntitiesOfClass(ItemEntity.class,area)){
   if(!dropped.isInLava()||!isNecronItem(dropped.getItem())||LAVA_HANDLED_ITEMS.contains(dropped.getUUID()))continue;
   ServerPlayer nearest=null;double nearestDistance=64.0D;
   for(ServerPlayer candidate:world.getEntitiesOfClass(ServerPlayer.class,dropped.getBoundingBox().inflate(8.0D))){
    double distance=candidate.distanceToSqr(dropped);if(distance<nearestDistance){nearest=candidate;nearestDistance=distance;}
   }
   if(nearest!=null){LAVA_HANDLED_ITEMS.add(dropped.getUUID());award(nearest,"items","whyyyyy");}
  }
 }
 public static void beginRavagerFight(VoidriddenRavager ravager, ServerPlayer player) {
  RavagerFight fight=RAVAGER_FIGHTS.computeIfAbsent(ravager.getUUID(),id->new RavagerFight());
  fight.players.computeIfAbsent(player.getUUID(),id->new PlayerFight());
 }
 public static void recordRavagerIronHit(ServerPlayer player) {
  if(!(player.level() instanceof ServerLevel world))return;
  VoidriddenRavager closest=null;double distance=64.0D*64.0D;
  for(var entry:RAVAGER_FIGHTS.entrySet()){
   Entity entity=world.getEntity(entry.getKey());
   if(entity instanceof VoidriddenRavager ravager){
    double d=ravager.distanceToSqr(player);
    if(d<distance){distance=d;closest=ravager;}
   }
  }
  if(closest!=null){
   PlayerFight state=RAVAGER_FIGHTS.get(closest.getUUID()).players.computeIfAbsent(player.getUUID(),id->new PlayerFight());
   state.ironHits++;
  }
 }
 private static void markRavagerPlayerDeath(ServerPlayer player) {
  for(RavagerFight fight:RAVAGER_FIGHTS.values()){
   PlayerFight state=fight.players.get(player.getUUID());if(state!=null)state.died=true;
  }
 }
 private static void finishRavagerFight(VoidriddenRavager ravager) {
  RavagerFight fight=RAVAGER_FIGHTS.remove(ravager.getUUID());if(fight==null)return;
  for(UUID id:fight.players.keySet()){
   ServerPlayer player=((ServerLevel)ravager.level()).getServer().getPlayerList().getPlayer(id);if(player==null)continue;
   PlayerFight state=fight.players.get(id);
   if(state.ironHits<=2)award(player,"voidridden","beast");
   if(state.ironHits==0)award(player,"voidridden","beast_plus");
   if(!state.died)award(player,"voidridden","beast_plus_plus");
  }
 }
 public static void onPlayerDeath(ServerPlayer player, net.minecraft.world.damagesource.DamageSource source) {
  markRavagerPlayerDeath(player);
  if("lava".equals(source.getMsgId())&&wearingFullNecron(player)&&!SkyblockPlayerState.get(player).keepInventoryEnabled()){
   boolean hasOtherItems=false;
   for(ItemStack stack:player.getInventory().getNonEquipmentItems())if(!stack.isEmpty()){hasOtherItems=true;break;}
   if(hasOtherItems){
    if(isDone(player,"items","dumbass"))award(player,"items","dumbass_part_2");
    else award(player,"items","dumbass");
   }
  }
  Entity attacker=source.getEntity();
  if(isVoidDeath(source)&&hasMentallyChallengedLoadout(player))award(player,"items","mentally_challenged");
  if(attacker instanceof Mob mob&&source.getDirectEntity()==attacker
    &&SkyblockPlayerState.get(player).maximumHealth()>=50000&&!isBoss(mob))
   award(player,"items","weak");
 }
 private static boolean isDone(ServerPlayer player,String category,String id){
  var holder=((ServerLevel)player.level()).getServer().getAdvancements()
   .get(Identifier.fromNamespaceAndPath("hypixelcustomrecipe",category+"/"+id));
  return holder!=null&&player.getAdvancements().getOrStartProgress(holder).isDone();
 }
 private static boolean isVoidDeath(net.minecraft.world.damagesource.DamageSource source){
  String id=source.getMsgId();
  return id.equals("outOfWorld")||id.equals("out_of_world")||id.toLowerCase(java.util.Locale.ROOT).contains("void");
 }
 private static boolean isBoss(Mob mob){
  return mob instanceof net.minecraft.world.entity.boss.wither.WitherBoss
   ||mob instanceof net.minecraft.world.entity.boss.enderdragon.EnderDragon
   ||mob instanceof net.minecraft.world.entity.monster.warden.Warden
   ||LividEncounter.isLivid(mob)||NecronEncounter.isNecron(mob)
   ||StormEncounter.isStorm(mob)||GoldorEncounter.isGoldor(mob)
   ||BuiltInRegistries.ENTITY_TYPE.getKey(mob.getType()).getPath().contains("boss");
 }
 private static boolean hasMentallyChallengedLoadout(ServerPlayer player){
  int helmet=0,chest=0,legs=0,boots=0,soulBlades=0,necronPets=0;
  java.util.List<ItemStack> stacks=new java.util.ArrayList<>(player.getInventory().getNonEquipmentItems());
  stacks.add(player.getOffhandItem());
  for(net.minecraft.world.entity.EquipmentSlot slot:java.util.List.of(
    net.minecraft.world.entity.EquipmentSlot.HEAD,net.minecraft.world.entity.EquipmentSlot.CHEST,
    net.minecraft.world.entity.EquipmentSlot.LEGS,net.minecraft.world.entity.EquipmentSlot.FEET))
   stacks.add(player.getItemBySlot(slot));
  for(ItemStack stack:stacks){
   if(stack.isEmpty())continue;
   if(stack.is(DatapackItems.SOUL_BLADE))soulBlades+=stack.getCount();
   if(stack.is(DatapackItems.NECRON_PET))necronPets+=stack.getCount();
   Identifier id=BuiltInRegistries.ITEM.getKey(stack.getItem());
   if(!id.getNamespace().equals("hypixel"))continue;
   String name=id.getPath();
   if(!name.startsWith("roaring_")||!name.endsWith("_dark"))continue;
   if(name.contains("helmet"))helmet+=stack.getCount();
   else if(name.contains("chestplate"))chest+=stack.getCount();
   else if(name.contains("leggings"))legs+=stack.getCount();
   else if(name.contains("boots"))boots+=stack.getCount();
  }
  return helmet>=2&&chest>=2&&legs>=2&&boots>=2&&soulBlades>=5&&necronPets>=10;
 }
 private static boolean wearingFullNecron(ServerPlayer player) {
  return isNecronArmor(player.getItemBySlot(net.minecraft.world.entity.EquipmentSlot.HEAD),"helmet")
   &&isNecronArmor(player.getItemBySlot(net.minecraft.world.entity.EquipmentSlot.CHEST),"chestplate")
   &&isNecronArmor(player.getItemBySlot(net.minecraft.world.entity.EquipmentSlot.LEGS),"leggings")
   &&isNecronArmor(player.getItemBySlot(net.minecraft.world.entity.EquipmentSlot.FEET),"boots");
 }
 private static boolean isNecronArmor(ItemStack stack,String part) {
  if(stack.isEmpty())return false;Identifier id=BuiltInRegistries.ITEM.getKey(stack.getItem());
  return id.getNamespace().equals("hypixel")&&id.getPath().startsWith("necron_"+part);
 }
 private static boolean isNecronItem(ItemStack stack) {
  if(stack.isEmpty())return false;Identifier id=BuiltInRegistries.ITEM.getKey(stack.getItem());
  return id.getNamespace().equals("hypixel")&&(id.getPath().startsWith("necron_")||id.getPath().equals("necrons_scythe"));
 }

   private static final String[] STAT_ADVANCEMENTS={"armors/first_set","armors/full_set","armors/dragon_set","armors/necron_helmet","armors/necron_chestplate","armors/necron_leggings","armors/necron_boots","armors/necron_full_set","armors/necron_scythe","armors/necron_core","armors/dark_roaring","armors/roaring_set","auction_house/first_listing","auction_house/first_bid","bazaar/first_trade","bazaar/first_order","items/first_unique","items/rare_find","auction_house/quick_fingers","auction_house/dirt_cheap","bazaar/good_deal","auction_house/bad_deal","items/zombie_slayer_250","items/zombie_slayer_500","items/spider_slayer_250","items/spider_slayer_500","items/reaper_orb_50","levels/level_10","levels/level_25","levels/level_50","stars/first_star","stars/three_stars","tools/first_tool","tools/master_miner","voidridden/first_kill","voidridden/soul_shard","wither_trial/first_trial","wither_trial/trial_victory"};
  private static final Map<UUID,Integer> STAT_BONUS_COUNTS=new HashMap<>();
  private static void refreshStatBonusCount(ServerPlayer p){int n=0;for(String path:STAT_ADVANCEMENTS){var h=((ServerLevel)p.level()).getServer().getAdvancements().get(Identifier.fromNamespaceAndPath("hypixelcustomrecipe",path));if(h!=null&&p.getAdvancements().getOrStartProgress(h).isDone())n++;}STAT_BONUS_COUNTS.put(p.getUUID(),n);}
  public static SkyblockStats applyStatBonuses(ServerPlayer p,SkyblockStats base){Integer n=STAT_BONUS_COUNTS.get(p.getUUID());if(n==null){refreshStatBonusCount(p);n=STAT_BONUS_COUNTS.getOrDefault(p.getUUID(),0);}return base.multiplyStats(1.0D+n*0.01D).add(0,0,0,0,0,0,n*5,0,0);}
  public static void award(ServerPlayer p,String category,String achievement){
  if (achievement == null || achievement.isBlank()) return;
  var holder = ((ServerLevel)p.level()).getServer().getAdvancements()
      .get(Identifier.fromNamespaceAndPath("hypixelcustomrecipe", category + "/" + achievement));
  if (holder == null || p.getAdvancements().getOrStartProgress(holder).isDone()) return;
  SkyblockPlayerState.get(p).queueAdvancement(category, achievement);
 }
 public static String rewardText(String category, String achievement) {
  return switch (category + "/" + achievement) {
   case "armors/first_set" -> "250 Coins";
   case "armors/full_set" -> "500 Coins";
   case "armors/dragon_set" -> "750 Coins";
   case "armors/necron_helmet", "armors/necron_chestplate", "armors/necron_leggings", "armors/necron_boots" -> "1,000 Coins";
   case "armors/necron_full_set" -> "2,500 Coins";
   case "armors/necron_scythe" -> "2,000 Coins";
   case "armors/necron_core" -> "2,000 Coins";
   case "armors/dark_roaring" -> "3,000 Coins";
   case "armors/roaring_set" -> "1,500 Coins";
   case "auction_house/first_listing", "auction_house/first_bid", "bazaar/first_trade", "bazaar/first_order" -> "250 Coins";
   case "auction_house/quick_fingers" -> "1,000 Coins";
   case "auction_house/dirt_cheap", "auction_house/bad_deal", "bazaar/good_deal" -> "1,500 Coins";
   case "items/first_unique" -> "500 Coins";
   case "items/rare_find" -> "1,000 Coins";
   case "items/zombie_slayer_250", "items/overqualified" -> "500 Combat XP";
   case "items/zombie_slayer_500" -> "1,000 Combat XP";
   case "items/spider_slayer_250" -> "500 Combat XP";
   case "items/spider_slayer_500" -> "1,000 Combat XP";
   case "items/reaper_orb_50" -> "1,500 Combat XP";
   case "levels/level_10" -> "500 SkyBlock XP";
   case "levels/level_25" -> "1,000 SkyBlock XP";
   case "levels/level_50" -> "2,500 SkyBlock XP";
   case "stars/first_star" -> "500 Coins";
   case "stars/three_stars" -> "1,000 Coins";
   case "tools/first_tool" -> "250 Coins";
   case "tools/master_miner" -> "1,000 Mining XP";
   case "voidridden/first_kill" -> "500 Combat XP";
   case "voidridden/soul_shard" -> "500 Coins";
   case "wither_trial/first_trial" -> "500 Combat XP";
   case "wither_trial/trial_victory" -> "2,000 Combat XP";
   case "items/dragon_warrior" -> "2,500 Coins";
   case "items/deltarune_reference" -> "1,000 Coins";
   case "items/camman18" -> "2,500 Mining XP";
   case "items/stuffed" -> "1,500 Coins";
   case "voidridden/beast" -> "1,000 Combat XP";
   case "voidridden/beast_plus" -> "1,500 Combat XP";
   case "voidridden/beast_plus_plus" -> "2,500 Combat XP";
   case "wither_trial/wither_king" -> "5,000 Combat XP";
   case "items/whyyyyy", "items/dumbass", "items/dumbass_part_2" -> "1,000 Coins";
   case "items/golden" -> "2,000 Coins";
   case "items/shiny" -> "1,500 Mining XP";
   case "items/midas" -> "2,000 Mining XP";
   case "auction_house/flash" -> "2,500 Coins";
   case "items/mew", "items/mew_part_2" -> "1,000 Coins";
   case "items/mew_part_3" -> "2,500 Coins";
   case "items/weak" -> "1,000 Combat XP";
   case "items/mentally_challenged" -> "5,000 Coins";
   case "items/deja_vu" -> "1,500 Coins";
   case "items/full_inventory" -> "2,500 Combat XP";
   default -> "250 Coins";
  };
 }
 private static void grantReward(ServerPlayer player, String category, String achievement) {
  SkyblockPlayerState state = SkyblockPlayerState.get(player);
  String key = category + "/" + achievement;
  switch (key) {
   case "items/zombie_slayer_250", "items/overqualified", "voidridden/first_kill", "wither_trial/first_trial",
        "items/weak", "voidridden/beast", "items/zombie_slayer_500", "items/spider_slayer_250",
        "items/spider_slayer_500", "items/reaper_orb_50", "voidridden/beast_plus", "voidridden/beast_plus_plus",
        "wither_trial/trial_victory", "wither_trial/wither_king", "items/full_inventory" -> {
     int amount = switch (key) {
      case "items/zombie_slayer_250", "items/overqualified", "voidridden/first_kill", "wither_trial/first_trial", "items/weak", "voidridden/beast" -> 500;
      case "items/zombie_slayer_500", "items/spider_slayer_250", "voidridden/beast_plus", "items/reaper_orb_50" -> 1000;
      case "items/spider_slayer_500", "voidridden/beast_plus_plus", "wither_trial/trial_victory" -> 2000;
      case "items/full_inventory" -> 2500;
      default -> 5000;
     };
     state.addCombatExperience(player, amount);
    }
   case "tools/master_miner", "items/camman18", "items/shiny", "items/midas" ->
     state.addMiningExperience(player, key.equals("items/camman18") ? 2500 : key.equals("items/midas") ? 2000 : key.equals("items/shiny") ? 1500 : 1000);
   case "levels/level_10", "levels/level_25", "levels/level_50" ->
     state.addLevelExperience(player, key.endsWith("level_10") ? 500 : key.endsWith("level_25") ? 1000 : 2500);
   default -> {
     long amount = switch (key) {
      case "armors/necron_full_set", "armors/necron_scythe", "armors/necron_core",
           "armors/dark_roaring", "items/dragon_warrior", "items/mentally_challenged",
           "auction_house/flash", "items/full_inventory" -> 2500L;
      case "armors/necron_helmet", "armors/necron_chestplate", "armors/necron_leggings",
           "armors/necron_boots", "armors/roaring_set", "auction_house/dirt_cheap",
           "auction_house/bad_deal", "bazaar/good_deal", "items/rare_find",
           "items/mew", "items/mew_part_2", "items/deja_vu", "items/stuffed", "items/deltarune_reference",
           "items/whyyyyy", "items/dumbass", "items/dumbass_part_2" -> 1000L;
      case "items/golden" -> 2000L;
      case "items/mew_part_3" -> 2500L;
      case "items/mentally_challenged" -> 5000L;
      default -> 250L;
     };
     state.addCoins(player, amount);
    }
  }
 }
 public static boolean isPending(ServerPlayer p, String category, String achievement) {
  return SkyblockPlayerState.get(p).hasPendingAdvancement(category, achievement);
 }
 public static boolean claim(ServerPlayer p, String category, String achievement) {
  SkyblockPlayerState state = SkyblockPlayerState.get(p);
  if (!state.hasPendingAdvancement(category, achievement)) return false;
  var advancements = ((ServerLevel)p.level()).getServer().getAdvancements();
  var holder = advancements.get(Identifier.fromNamespaceAndPath("hypixelcustomrecipe", category + "/" + achievement));
  if (holder == null || p.getAdvancements().getOrStartProgress(holder).isDone()) {
   state.consumePendingAdvancement(category, achievement);
   return false;
  }
  awardOne(p, category + "/root");
  if (!awardOne(p, category + "/" + achievement)) return false;
  grantReward(p, category, achievement);
  state.consumePendingAdvancement(category, achievement);
  String fallback = achievement.replace('_', ' ');
  fallback = Character.toUpperCase(fallback.charAt(0)) + fallback.substring(1);
  String name = holder.value().display().map(d -> d.getTitle().getString()).orElse(fallback);
  p.sendSystemMessage(net.minecraft.network.chat.Component.literal("Claimed " + name));
  p.level().playSound(null, p.blockPosition(), net.minecraft.sounds.SoundEvents.UI_TOAST_CHALLENGE_COMPLETE,
      net.minecraft.sounds.SoundSource.PLAYERS, 1.0F, 1.0F);
  refreshStatBonusCount(p);
  return true;
 }
 private static boolean awardOne(ServerPlayer p,String path){var holder=((net.minecraft.server.level.ServerLevel)p.level()).getServer().getAdvancements().get(Identifier.fromNamespaceAndPath("hypixelcustomrecipe",path));return holder!=null&&p.getAdvancements().award(holder,"unlock");}
 public static void checkOnMenuOpen(ServerPlayer p){if(p.level() instanceof ServerLevel world)scanLavaItems(world);scan(p);checkFullInventory(p);}
  private static void scan(ServerPlayer p){
  boolean armor=false,star=false,three=false,tool=false,drill=false,rare=false;int armorCount=0;Set<String> uniqueCustomItems=new HashSet<>();
  for(ItemStack s:p.getInventory().getNonEquipmentItems()){if(s.isEmpty())continue;Identifier k=BuiltInRegistries.ITEM.getKey(s.getItem());if(!k.getNamespace().equals("minecraft")){uniqueCustomItems.add(k.toString());String n=k.getPath();if(n.contains("soul")||n.contains("void")||n.contains("necron_core")||n.contains("star_shard"))rare=true;if(n.contains("drill")||n.endsWith("_hoe")||n.contains("pickaxe"))tool=true;if(n.contains("drill"))drill=true;if(STARRED.matcher(n).matches()){star=true;if(n.contains("3star"))three=true;}}}
  for(ItemStack s:java.util.List.of(p.getItemBySlot(net.minecraft.world.entity.EquipmentSlot.HEAD),p.getItemBySlot(net.minecraft.world.entity.EquipmentSlot.CHEST),p.getItemBySlot(net.minecraft.world.entity.EquipmentSlot.LEGS),p.getItemBySlot(net.minecraft.world.entity.EquipmentSlot.FEET))){if(s.isEmpty())continue;Identifier k=BuiltInRegistries.ITEM.getKey(s.getItem());if(!k.getNamespace().equals("minecraft")){armor=true;armorCount++;if(STARRED.matcher(k.getPath()).matches()){star=true;if(k.getPath().contains("3star"))three=true;}}}
  if(armor)award(p,"armors","first_set");if(armorCount==4)award(p,"armors","full_set");if(star)award(p,"stars","first_star");if(three)award(p,"stars","three_stars");if(tool)award(p,"tools","first_tool");if(drill)award(p,"tools","master_miner");if(uniqueCustomItems.size()>=20)award(p,"items","first_unique");if(rare)award(p,"items","rare_find");
  for(ItemStack s:p.getInventory().getNonEquipmentItems())if(!s.isEmpty()&&BuiltInRegistries.ITEM.getKey(s.getItem()).getPath().equals("soul_shard"))award(p,"voidridden","soul_shard");
  scanExtra(p);
 }

 private static void scanExtra(ServerPlayer p) {
  java.util.List<ItemStack> stacks=new java.util.ArrayList<>(p.getInventory().getNonEquipmentItems());
  for(net.minecraft.world.entity.EquipmentSlot slot:java.util.List.of(net.minecraft.world.entity.EquipmentSlot.HEAD,net.minecraft.world.entity.EquipmentSlot.CHEST,net.minecraft.world.entity.EquipmentSlot.LEGS,net.minecraft.world.entity.EquipmentSlot.FEET)) stacks.add(p.getItemBySlot(slot));
  boolean h=false,c=false,l=false,b=false,dragonH=false,dragonC=false,dragonL=false,dragonB=false,roaring=false,dark=false,dragon=false,scythe=false,core=false,midas=false,goldGem=false,goldPet=false,superOre=false;
  for(ItemStack s:stacks) if(!s.isEmpty()) {
   Identifier k=BuiltInRegistries.ITEM.getKey(s.getItem()); String n=k.getPath();
   if(k.getNamespace().equals("hypixel")) {
    if(n.startsWith("necron_helmet"))h=true; if(n.startsWith("necron_chestplate"))c=true; if(n.startsWith("necron_leggings"))l=true; if(n.startsWith("necron_boots"))b=true;
     if(n.startsWith("roaring_")){roaring=true;if(n.endsWith("_dark"))dark=true;}
    if(n.contains("dragon_"))dragon=true;
    if(n.equals("necrons_scythe"))scythe=true;if(n.equals("necron_core"))core=true;
    if(n.equals("midas_pickaxe"))midas=true;if(n.equals("golden_gem"))goldGem=true;
    if(n.equals("pet_golden_dragon"))goldPet=true;if(n.equals("super_compact_deepslate_emerald_ore"))superOre=true;
    if(n.matches("(old|strong|superior|young|wise|unstable|protector)_dragon_helmet_3star"))dragonH=true;
    if(n.matches("(old|strong|superior|young|wise|unstable|protector)_dragon_chestplate_3star"))dragonC=true;
    if(n.matches("(old|strong|superior|young|wise|unstable|protector)_dragon_leggings_3star"))dragonL=true;
    if(n.matches("(old|strong|superior|young|wise|unstable|protector)_dragon_boots_3star"))dragonB=true;
   }
  }
  if(h)award(p,"armors","necron_helmet");if(c)award(p,"armors","necron_chestplate");if(l)award(p,"armors","necron_leggings");if(b)award(p,"armors","necron_boots");
  if(h&&c&&l&&b)award(p,"armors","necron_full_set");if(scythe)award(p,"armors","necron_scythe");if(core)award(p,"armors","necron_core");
  if(roaring){award(p,"armors","roaring_set");award(p,"items","deltarune_reference");}if(dark)award(p,"armors","dark_roaring");
  if(dragon)award(p,"armors","dragon_set");if(dragonH&&dragonC&&dragonL&&dragonB)award(p,"items","dragon_warrior");
  if(midas){award(p,"tools","midas_pick");award(p,"items","midas");}
  if(goldGem)award(p,"items","shiny");
  if(goldPet)award(p,"items","golden");
  if(superOre)award(p,"items","camman18");
  if(SackHandler.isStuffedAllSacks(p))award(p,"items","stuffed");
 }
}
