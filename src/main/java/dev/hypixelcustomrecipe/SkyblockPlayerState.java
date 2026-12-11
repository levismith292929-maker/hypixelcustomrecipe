package dev.hypixelcustomrecipe;

import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.fabricmc.fabric.api.entity.event.v1.ServerPlayerEvents;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.level.ServerBossEvent;
import net.minecraft.world.BossEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.ClientboundSetActionBarTextPacket;
import net.minecraft.network.protocol.game.ClientboundSoundPacket;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.ChatFormatting;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.ItemAttributeModifiers;
import net.minecraft.world.item.component.ItemLore;
import net.minecraft.world.item.component.WrittenBookContent;
import net.minecraft.server.network.Filterable;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.Display;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.item.ItemDisplayContext;
import com.mojang.math.Transformation;
import org.joml.Quaternionf;
import org.joml.Vector3f;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.ResolvableProfile;
import com.google.common.collect.ImmutableMultimap;
import com.mojang.authlib.GameProfile;
import com.mojang.authlib.properties.Property;
import com.mojang.authlib.properties.PropertyMap;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.player.Player;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;

import java.util.Map;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.HashSet;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/** Owns the live per-player SkyBlock state on the logical server. */
public final class SkyblockPlayerState {
    public enum Pet {
        NONE(500, 40, 0.0),
        ENDERMAN(1000, 50, -0.20),
        ENDER_DRAGON(300, 20, 0.15),
        GOLDEN_DRAGON(750, 10, 0.40, 0),
        IRON_GOLEM(600, 30, 0.05, 0),
        MAXOR(500, 40, 0.0, 10),
        STORM(500, 40, 0.0, 5),
        GOLDOR(500, 40, 0.0, 5),
        NECRON(500, 40, 0.50, 25);

        private final int manaMaximum;
        private final int manaRegeneration;
        private final double damageBonus;
        private final int trueDefenseBonus;

        Pet(int manaMaximum, int manaRegeneration, double damageBonus) {
            this(manaMaximum, manaRegeneration, damageBonus, 0);
        }

        Pet(int manaMaximum, int manaRegeneration, double damageBonus, int trueDefenseBonus) {
            this.manaMaximum = manaMaximum;
            this.manaRegeneration = manaRegeneration;
            this.damageBonus = damageBonus;
            this.trueDefenseBonus = trueDefenseBonus;
        }

        public int manaMaximum() { return manaMaximum; }
        public int manaRegeneration() { return manaRegeneration; }
        public double damageMultiplier() { return 1.0 + damageBonus; }
        public int trueDefenseBonus() { return trueDefenseBonus; }
    }

    private static final Map<UUID, SkyblockPlayerState> PLAYERS = new ConcurrentHashMap<>();
    private final SkyblockManaState mana = new SkyblockManaState();
    private final Set<String> pendingAdvancements = new HashSet<>();
    private final ServerBossEvent manaBossBar = new ServerBossEvent(
            UUID.randomUUID(),
            Component.literal("Mana: 500 / 500"),
            BossEvent.BossBarColor.BLUE,
            BossEvent.BossBarOverlay.PROGRESS
    );
    private SkyblockStats stats = SkyblockStats.BASE;
    private Pet activePet = Pet.NONE;
    private int hudUpdateTicks;
    private int astraeaOrbTicks;
    private int astraeaDefenseTicks;
    private int currentHealth;
    private int maximumHealth;
    /** Permanent custom Health lost to Voidridden Ravager iron-block hits (10 units = 1 HP). */
    private int voidRavagerHealthPenalty;
    private int maxorLaserStacks;
    private int necronCorruptDamage;
    private int necronFlameWallStacks;
    private double witherTrialMaxHealthMultiplier = 1.0D;
    private boolean healthInitialized;
    private int combatTicksRemaining;
    private double healthRegenerationProgress;
    private int necronGuardCooldownTicks;
    private int skyblockLevel;
    private long coins;
    private int levelExperience;
    private int combatLevel;
    private int combatExperience;
    private int zombieKillCount;
    private int spiderKillCount;
    private boolean hunterTalismanGranted;
    private boolean hunterRingGranted;
    private int miningLevel;
    private int miningExperience;
    private int farmingLevel;
    private int farmingExperience;
    private int goldBlocksSinceGoldenGem;
    private int mewBadLuckStacks;
    private int blackCatKillsSinceMewStack;
    private boolean mewGoodLuck;
    private final Map<String, Integer> dejaVuPurchaseCounts = new ConcurrentHashMap<>();
    private boolean levelMessagesEnabled = true;
    private String tutorialVersionSent = "";
    private boolean autoPickupEnabled = true;
    private boolean keepInventoryEnabled = false;
    private boolean superHiddenTabUnlocked;
    private int notGonnaWorkBudClicks;
    private int mafiaBazaarStreak;
    private boolean mafiaAmountOneReady;
    private String recentExperienceActionBar = "";
    private int recentExperienceActionBarTicks;

    private Display.ItemDisplay petDisplay;

    private SkyblockPlayerState() {}

    public static void initialize() {
        ServerTickEvents.END_SERVER_TICK.register(server -> {
            for (ServerPlayer player : server.getPlayerList().getPlayers()) get(player).tick(player);
        });
        ServerPlayConnectionEvents.JOIN.register((handler, sender, server) -> {
            ServerPlayer player = handler.player;
            SkyblockPlayerState state = get(player);
            state.grantCombatLevelAccessories(player);
            String currentVersion = FabricLoader.getInstance().getModContainer(HypixelCustomRecipe.MOD_ID)
                    .map(container -> container.getMetadata().getVersion().getFriendlyString())
                    .orElse("unknown");
            if (!currentVersion.equals(state.tutorialVersionSent)) {
                state.sendTutorial(player);
                state.tutorialVersionSent = currentVersion;
            }
        });
        ServerPlayerEvents.COPY_FROM.register((oldPlayer, newPlayer, alive) -> {
            // A respawn must start with a clean effect list and a restored custom
            // Health pool. Otherwise a copied Void effect can leave the new
            // player permanently blinded/damaged, while the depleted SkyBlock
            // Health pool prevents further interaction or deaths.
            newPlayer.removeAllEffects();
            newPlayer.getAttribute(Attributes.MAX_HEALTH).setBaseValue(1000000000.0);
            newPlayer.getAttribute(Attributes.ATTACK_DAMAGE).setBaseValue(0.0);
            newPlayer.setHealth(1000000000.0F);
            SkyblockPlayerState state = PLAYERS.get(oldPlayer.getUUID());
            if (state != null) {
                if (!alive) {
                    if (state.keepInventoryEnabled()) {
                        for (int slot = 0; slot < oldPlayer.getInventory().getContainerSize(); slot++) {
                            newPlayer.getInventory().setItem(slot, oldPlayer.getInventory().getItem(slot).copy());
                        }
                        newPlayer.experienceLevel = oldPlayer.experienceLevel;
                        newPlayer.totalExperience = oldPlayer.totalExperience;
                        newPlayer.experienceProgress = oldPlayer.experienceProgress;
                    }
                }
                state.resetAfterRespawn(newPlayer);
                state.removePetDisplay();
                state.manaBossBar.removePlayer(oldPlayer);
                state.manaBossBar.addPlayer(newPlayer);
            }
        });
        // Run the same cleanup after the new player has actually been installed
        // by the server's respawn flow, not only while copying the old player.
        ServerPlayerEvents.AFTER_RESPAWN.register((oldPlayer, newPlayer, alive) -> {
            newPlayer.removeAllEffects();
            SkyblockPlayerState state = PLAYERS.get(newPlayer.getUUID());
            if (state != null) {
                state.resetAfterRespawn(newPlayer);
                if (state.activePet == Pet.STORM) {
                    boolean hasSoulBlade = false;
                    for (int slot = 0; slot < newPlayer.getInventory().getContainerSize(); slot++) {
                        if (newPlayer.getInventory().getItem(slot).is(DatapackItems.SOUL_BLADE)) {
                            hasSoulBlade = true;
                            break;
                        }
                    }
                    if (newPlayer.getOffhandItem().is(DatapackItems.SOUL_BLADE)) hasSoulBlade = true;
                    if (!hasSoulBlade) {
                        ItemStack soulBlade = new ItemStack(DatapackItems.SOUL_BLADE);
                        if (!newPlayer.getInventory().add(soulBlade)) newPlayer.drop(soulBlade, false);
                    }
                }
            }
        });
        ServerPlayConnectionEvents.DISCONNECT.register((handler, server) -> {
            SkyblockPlayerState state = PLAYERS.get(handler.player.getUUID());
            if (state != null) {
                state.manaBossBar.removePlayer(handler.player);
                state.removePetDisplay();
            }
        });
        ServerLifecycleEvents.SERVER_STOPPING.register(server -> {
            PLAYERS.values().forEach(state -> {
                state.removePetDisplay();
                state.manaBossBar.removeAllPlayers();
            });
            PLAYERS.clear();
        });
    }

    private void resetAfterRespawn(ServerPlayer player) {
        maxorLaserStacks = 0;
        witherTrialMaxHealthMultiplier = 1.0D;
        necronCorruptDamage = 0;
        necronFlameWallStacks = 0;
        if (maximumHealth <= 0) {
            maximumHealth = SkyblockStats.BASE.health();
        }
        currentHealth = maximumHealth;
        healthInitialized = true;
        combatTicksRemaining = 0;
        healthRegenerationProgress = 0.0;
        player.setHealth(1000000000.0F);
    }

    public static SkyblockPlayerState get(Player player) {
        return PLAYERS.computeIfAbsent(player.getUUID(), ignored -> new SkyblockPlayerState());
    }

    public SkyblockStats stats() { return stats; }
    public SkyblockManaState mana() { return mana; }
    public Pet activePet() { return activePet; }
    public double damageMultiplier() { return activePet.damageMultiplier() * (keepInventoryEnabled ? 0.95D : 1.0D); }
    public int currentHealth() { return currentHealth; }
    public int maximumHealth() { return maximumHealth; }
    /** Permanently removes five displayed HP per iron-block hit. */
    public void applyVoidRavagerHealthPenalty() {
        voidRavagerHealthPenalty = (int) Math.min(Integer.MAX_VALUE, (long) voidRavagerHealthPenalty + 50L);
        maximumHealth = Math.max(1, maximumHealth - 50);
        currentHealth = Math.min(currentHealth, maximumHealth);
    }
    public void addMaxorLaserStack() { maxorLaserStacks++; }
    public void clearMaxorLaserStacks() { maxorLaserStacks = 0; }
    /** Corrupt damage permanently lowers the encounter's healing ceiling until reset. */
    public boolean applyNecronCorruptDamage(float damage) {
        int effective = (int) Math.round(Math.max(0.0F, damage));
        if (effective > 0) {
            necronCorruptDamage = (int) Math.min(Integer.MAX_VALUE,
                    (long) necronCorruptDamage + effective);
            currentHealth = Math.max(0, currentHealth - effective);
        }
        return currentHealth <= 0;
    }
    /** One flame-wall hit permanently lowers maximum Health by ten percent for this fight. */
    public void addNecronFlameWallStack() { necronFlameWallStacks++; }
    public int necronHealingCap() { return Math.max(0, maximumHealth - necronCorruptDamage); }
    public void clearNecronEncounterEffects() {
        necronCorruptDamage = 0;
        necronFlameWallStacks = 0;
        witherTrialMaxHealthMultiplier = 1.0D;
    }
    /** Each Storm lightning hit quarters the already-reduced Trial maximum Health. */
    public void applyStormLightningPenalty() {
        witherTrialMaxHealthMultiplier *= 0.25D;
    }
    public static void clearNecronEncounterEffectsForAllPlayers() {
        for (SkyblockPlayerState state : PLAYERS.values()) state.clearNecronEncounterEffects();
    }
    public static void clearMaxorLaserStacksFor(UUID playerId) {
        SkyblockPlayerState state = PLAYERS.get(playerId);
        if (state != null) state.clearMaxorLaserStacks();
    }
    /** Necron's opening nuke wipes the player's progression and stored accessories. */
    public void applyNecronNuke(ServerPlayer player) {
        skyblockLevel = 0;
        levelExperience = 0;
        combatLevel = 0;
        combatExperience = 0;
        miningLevel = 0;
        miningExperience = 0;
        farmingLevel = 0;
        farmingExperience = 0;
        maxorLaserStacks = 0;
        AccessoryBag.clear(player);
        GemTankMenu.clear(player);
        player.getInventory().clearContent();
        player.experienceLevel = 0;
        player.totalExperience = 0;
        player.experienceProgress = 0.0F;
        currentHealth = 0;
        player.setHealth(0.0F);
        player.die(player.damageSources().magic());
    }

    public long coins() { return coins; }
    public boolean trySpendCoins(long amount) {
        if (amount < 0L || coins < amount) return false;
        coins -= amount;
        return true;
    }
    public void addCoins(ServerPlayer player, long amount) {
        if (amount <= 0) return;
        coins = coins > Long.MAX_VALUE - amount ? Long.MAX_VALUE : coins + amount;
    }
    /** Applies the Mentally Challenged server-wide level penalty/bonus without triggering level-up rewards. */
    public void applyMentallyChallengedLevels(ServerPlayer player, int amount) {
        skyblockLevel = Math.max(0, skyblockLevel + amount);
        combatLevel = Math.max(0, combatLevel + amount);
        miningLevel = Math.max(0, miningLevel + amount);
        farmingLevel = Math.max(0, farmingLevel + amount);
        levelExperience = 0;
        combatExperience = 0;
        miningExperience = 0;
        farmingExperience = 0;
        if (amount > 0) {
            addCoins(player, 5000L);
        } else {
            coins = Math.max(0L, coins - 50000L);
        }
    }
    public boolean superHiddenTabUnlocked() { return superHiddenTabUnlocked; }
    public boolean rollForSuperHiddenTab(ServerPlayer player) {
        if (!superHiddenTabUnlocked && player.getRandom().nextFloat() < 0.01F) {
            superHiddenTabUnlocked = true;
            player.sendSystemMessage(Component.literal("A strange new tab has appeared in your Menu...")
                    .withStyle(ChatFormatting.LIGHT_PURPLE));
        }
        return superHiddenTabUnlocked;
    }
    public void recordNotGonnaWorkBudClick(ServerPlayer player) {
        if (player == null || isAdvancementComplete(player, "super_hidden/not_gonna_work_bud")) return;
        notGonnaWorkBudClicks++;
        if (notGonnaWorkBudClicks >= 100) {
            notGonnaWorkBudClicks = 100;
            SkyblockAdvancements.award(player, "super_hidden", "not_gonna_work_bud");
            SkyblockAdvancements.claim(player, "super_hidden", "not_gonna_work_bud");
        }
    }
    private static boolean isAdvancementComplete(ServerPlayer player, String id) {
        var holder = ((net.minecraft.server.level.ServerLevel) player.level()).getServer().getAdvancements()
                .get(net.minecraft.resources.Identifier.fromNamespaceAndPath("hypixelcustomrecipe", id));
        return holder != null && player.getAdvancements().getOrStartProgress(holder).isDone();
    }
    public void recordMafiaBazaarAmount(int amount) {
        mafiaBazaarStreak = 0;
        mafiaAmountOneReady = amount == 1;
    }
    public void recordMafiaBazaarPrice(ServerPlayer player, long price) {
        if (!mafiaAmountOneReady || price <= coins) {
            mafiaBazaarStreak = 0;
            mafiaAmountOneReady = false;
            return;
        }
        mafiaBazaarStreak++;
        if (mafiaBazaarStreak >= 25) {
            mafiaBazaarStreak = 25;
            SkyblockAdvancements.award(player, "super_hidden", "mafia");
        }
    }
    public void resetMafiaBazaarStreak() {
        mafiaBazaarStreak = 0;
        mafiaAmountOneReady = false;
    }
    public int level() { return skyblockLevel; }
    public int levelExperience() { return levelExperience; }
    public int levelExperienceRequired() { return 50; }
    public int combatLevel() { return combatLevel; }
    public int combatExperience() { return combatExperience; }
    public int recordZombieKill() { return ++zombieKillCount; }
    public int recordSpiderKill() { return ++spiderKillCount; }

    public int mewBadLuckStacks() { return mewBadLuckStacks; }
    public boolean hasMewGoodLuck() { return mewGoodLuck; }

    /** Each stack after the first requires 50 further black-cat kills before its 1% roll. */
    public void recordBlackCatKill(ServerPlayer player) {
        if (mewGoodLuck || mewBadLuckStacks >= 3) return;
        if (mewBadLuckStacks > 0) {
            blackCatKillsSinceMewStack++;
            if (blackCatKillsSinceMewStack < 50) return;
        }
        if (player.getRandom().nextFloat() >= 0.01F) return;
        blackCatKillsSinceMewStack = 0;
        mewBadLuckStacks++;
        if (mewBadLuckStacks == 1) SkyblockAdvancements.award(player, "items", "mew");
        else if (mewBadLuckStacks == 2) SkyblockAdvancements.award(player, "items", "mew_part_2");
        else {
            mewBadLuckStacks = 0;
            mewGoodLuck = true;
            SkyblockAdvancements.award(player, "items", "mew_part_3");
        }
    }

    public int adjustCritChance(int baseChance) {
        if (mewGoodLuck) return Math.max(0, baseChance + 5);
        if (mewBadLuckStacks > 0) return Math.max(0, (int) Math.floor(baseChance * Math.pow(0.25D, mewBadLuckStacks)));
        return baseChance;
    }

    public void recordBazaarPurchase(ServerPlayer buyer, UUID seller, String itemId) {
        if (seller == null || seller.equals(buyer.getUUID())) return;
        String key = seller + "|" + itemId;
        int count = dejaVuPurchaseCounts.merge(key, 1, Integer::sum);
        if (count == 3) SkyblockAdvancements.award(buyer, "items", "deja_vu");
    }
    private void grantCombatLevelAccessories(ServerPlayer player) {
        if (combatLevel >= 10 && !hunterTalismanGranted) {
            giveUnique(player, DatapackItems.HUNTER_TALISMAN);
            hunterTalismanGranted = true;
        }
        if (combatLevel >= 25 && !hunterRingGranted) {
            giveUnique(player, DatapackItems.HUNTER_RING);
            hunterRingGranted = true;
        }
    }
    private static void giveUnique(ServerPlayer player, net.minecraft.world.item.Item item) {
        for (int i = 0; i < player.getInventory().getContainerSize(); i++) {
            if (player.getInventory().getItem(i).is(item)) return;
        }
        if (AccessoryBag.progressionStacks(player).stream().anyMatch(stack -> stack.is(item))) return;
        ItemStack reward = new ItemStack(item);
        if (!player.getInventory().add(reward)) player.drop(reward, false);
    }
    public int combatExperienceRequired() { return categoryExperienceRequired(100, combatLevel); }
    public int miningLevel() { return miningLevel; }
    public int miningExperience() { return miningExperience; }
    public int miningExperienceRequired() { return categoryExperienceRequired(250, miningLevel); }
    public int farmingLevel() { return farmingLevel; }
    public int farmingExperience() { return farmingExperience; }
    public int farmingExperienceRequired() { return categoryExperienceRequired(250, farmingLevel); }
    /** Tracks eligible gold-ore mining progress and rolls the Golden Gem drop. */
    public boolean recordGoldOreMinedForGoldenGem(ServerPlayer player) {
        goldBlocksSinceGoldenGem++;
        if (goldBlocksSinceGoldenGem >= 1000 || player.getRandom().nextFloat() < 0.01F) {
            goldBlocksSinceGoldenGem = 0;
            return true;
        }
        return false;
    }
    public double categoryExperienceMultiplier() { return 1.0D + 0.10D * skyblockLevel; }
    public boolean levelMessagesEnabled() { return levelMessagesEnabled; }
    /** Sends the complete SkyBlock tutorial in chat. Called on first join and by /tutorial. */
    public void sendTutorial(ServerPlayer player) {
        player.sendSystemMessage(Component.literal("========== SKYBLOCK GUIDE ==========")
                .withStyle(ChatFormatting.AQUA, ChatFormatting.BOLD));
        player.sendSystemMessage(Component.literal("Welcome! Your Nether Star in hotbar slot 9 opens the main Menu.")
                .withStyle(ChatFormatting.YELLOW));
        player.sendSystemMessage(Component.literal("PLAYER LEVELS: Gain Player XP by levelling Combat, Mining, or Farming. Every 50 Player XP grants one Player Level.")
                .withStyle(ChatFormatting.GOLD));
        player.sendSystemMessage(Component.literal("Each Player Level gives +1,000 coins, +10% Health, +10% Defense, +11% Intelligence, +9% Strength, +9% Crit Damage, +1 Crit Chance, and +10% category XP gain.")
                .withStyle(ChatFormatting.GRAY));
        player.sendSystemMessage(Component.literal("CATEGORY LEVELS: Combat XP comes from fighting, Mining XP from mining, and Farming XP from harvesting crops. Each category level gives +5 Player XP, +5 base Health, and +1 base Defense.")
                .withStyle(ChatFormatting.GRAY));
        player.sendSystemMessage(Component.literal("PROGRESS: Menu > Levels shows your Player, Mining, Combat, and Farming levels. Menu > Stats shows your stats and Mana.")
                .withStyle(ChatFormatting.GRAY));
        player.sendSystemMessage(Component.literal("MINING: Mine ores and resources for Mining XP. The Ore Tracker finds nearby ore veins based on its tier. Tunneler clears a path in the direction you face.")
                .withStyle(ChatFormatting.GRAY));
        player.sendSystemMessage(Component.literal("FARMING & COMBAT: Harvest crops for Farming XP and Farming Fortune. Fight mobs for Combat XP and coins. Upgrade weapons, armor, and accessories, and use Mana for item abilities.")
                .withStyle(ChatFormatting.GRAY));
        player.sendSystemMessage(Component.literal("AUTO-PICKUP & SACKS: Auto Pickup collects eligible drops from your own mining, farming, and kills while enabled. Right-click Mining, Combat, or Farming Sacks to store supported items; use the chest button to deposit and click stored items to withdraw.")
                .withStyle(ChatFormatting.GRAY));
        player.sendSystemMessage(Component.literal("GEAR: Deep Pocket storage is shared between your Deep Pockets. Use /wardrobe or /wr for armor sets, and /accessorybag or /ab for accessories.")
                .withStyle(ChatFormatting.GRAY));
        player.sendSystemMessage(Component.literal("COINS & BAZAAR: Use /sell to sell supported items, or /bz to open the Bazaar. Instant Buy fills sell offers; Instant Sell fills buy orders. Buy Orders reserve coins and Sell Offers reserve items until filled or cancelled. Bazaar orders continue matching while you are offline; completed rewards are collected when you rejoin.")
                .withStyle(ChatFormatting.GRAY));
        player.sendSystemMessage(Component.literal("SETTINGS: The Menu lets you toggle Level Up Messages, Keep Inventory, and Auto Pickup. Keep Inventory preserves your inventory on death but applies a 5% stat penalty.")
                .withStyle(ChatFormatting.GRAY));
        player.sendSystemMessage(Component.literal("COMMANDS: /tutorial repeats this guide; /adv opens your Advancements menu; /bz opens Bazaar; /ah or /auctionhouse opens the Auction House; /ahp <price> lists your held item for 48 hours with that starting bid; /ahbid <amount> bids on the auction you selected in /ah; /ahcreate opens the auction listing menu; /ahm price <price> sets the draft starting bid; /ahm time <amount> <seconds|minutes|hours> sets its duration; /ahm <id> sets a unique custom auction ID; /ahm manage opens your listings; /ahm cancel <id> cancels an unbid listing; /sell sells items; /wardrobe (/wr) opens Wardrobe; /accessorybag (/ab) opens Accessories; /level is an admin progression command.")
                .withStyle(ChatFormatting.GRAY));
        player.sendSystemMessage(Component.literal("Your coins and progression save with your player in this world. Auction House listings stay active for 48 hours while you are offline; bids are refunded when outbid, winning bids settle at expiry, and unsold items are returned. Use /ahcreate or the List Item button in /ah to create an auction. The listing draft and its item remain saved until you remove the item or create the auction. Configure it with /ahm price <price>, /ahm time <amount> <seconds|minutes|hours>, and /ahm <id>; IDs must be unique among active auctions. Use /ahm manage to manage listings and /ahm cancel <id> to cancel an unbid listing. Run /tutorial any time to see this guide again.")
                .withStyle(ChatFormatting.GREEN));
        player.sendSystemMessage(Component.literal("====================================")
                .withStyle(ChatFormatting.AQUA, ChatFormatting.BOLD));
    }

    public boolean hasPendingAdvancement(String category, String id) { return pendingAdvancements.contains(category + "/" + id); }
    public boolean queueAdvancement(String category, String id) { return pendingAdvancements.add(category + "/" + id); }
    public boolean consumePendingAdvancement(String category, String id) { return pendingAdvancements.remove(category + "/" + id); }

    public boolean autoPickupEnabled() { return autoPickupEnabled; }
    public void toggleAutoPickup() { autoPickupEnabled = !autoPickupEnabled; }
    public boolean keepInventoryEnabled() { return keepInventoryEnabled; }
    public void toggleKeepInventory() { keepInventoryEnabled = !keepInventoryEnabled; }
    public SkyblockStats applyKeepInventoryPenalty(SkyblockStats value) {
        return keepInventoryEnabled ? value.multiplyStats(0.95D) : value;
    }
    public void toggleLevelMessages() { levelMessagesEnabled = !levelMessagesEnabled; }

    private static int categoryExperienceRequired(int base, int level) {
        double cost = base;
        for (int i = 0; i < level; i++) {
            cost = Math.ceil(cost * 1.08D);
            if (cost >= Integer.MAX_VALUE) return Integer.MAX_VALUE;
        }
        return (int) cost;
    }

    /** Awards real Combat/Mining XP until the requested SkyBlock level is reached. */
    public void awardCategoryExperienceUntilLevel(ServerPlayer player, int targetLevel) {
        targetLevel = Math.max(0, targetLevel);
        if (targetLevel <= skyblockLevel) {
            skyblockLevel = targetLevel;
            levelExperience = 0;
            return;
        }
        int safety = 0;
        while (skyblockLevel < targetLevel && safety++ < 200000) {
            boolean combat = combatLevel <= miningLevel;
            int required = combat ? combatExperienceRequired() : miningExperienceRequired();
            int current = combat ? combatExperience : miningExperience;
            int missing = Math.max(1, required - current);
            int baseAmount = (int) Math.min(Integer.MAX_VALUE,
                    Math.ceil(missing / categoryExperienceMultiplier()));
            if (combat) addCombatExperience(player, Math.max(1, baseAmount));
            else addMiningExperience(player, Math.max(1, baseAmount));
        }
    }

    public void addCombatExperience(ServerPlayer player, int baseAmount) {
        addCategoryExperience(player, baseAmount, true);
    }

    public void addMiningExperience(ServerPlayer player, int baseAmount) {
        addCategoryExperience(player, baseAmount, false);
    }
    public void addFarmingExperience(ServerPlayer player, int baseAmount) {
        if (baseAmount <= 0) return;
        int gained = Math.max(1, (int) Math.floor(baseAmount * categoryExperienceMultiplier()));
        hypixelcustomrecipe$playExperienceSound(player);
        farmingExperience = Math.addExact(farmingExperience, gained);
        while (farmingExperience >= farmingExperienceRequired()) {
            farmingExperience -= farmingExperienceRequired();
            farmingLevel++;
            categoryLevelUp(player, "Farming", farmingLevel);
        }
        recentExperienceActionBar = "+" + gained + " Farming XP";
        recentExperienceActionBarTicks = 40;
        if (player.getRandom().nextFloat() < 0.01F) {
            ItemStack essence = new ItemStack(DatapackItems.FARMING_ESSENCE);
            if (!player.getInventory().add(essence)) player.drop(essence, false);
        }
    }
    public int farmingFortune(ServerPlayer player) {
        int fortune = farmingLevel;
        String held = BuiltInRegistries.ITEM.getKey(player.getMainHandItem().getItem()).getPath();
        fortune += switch (held) {
            case "wooden_hoe" -> 1; case "stone_hoe" -> 2; case "copper_hoe" -> 4;
            case "iron_hoe" -> 6; case "golden_hoe" -> 10; case "diamond_hoe" -> 15;
            case "netherite_hoe" -> 20; case "gardeners_hoe" -> 50;
            case "farmers_hoe" -> 100; case "ranchers_hoe" -> 200; default -> 0;
        };
        fortune += EnchantmentSupport.level(player, player.getMainHandItem(), "cultivation") * 20;
        return fortune;
    }

    private void addCategoryExperience(ServerPlayer player, int baseAmount, boolean combat) {
        if (baseAmount <= 0) return;
        int gained = Math.max(1, (int) Math.floor(baseAmount * categoryExperienceMultiplier()));
        hypixelcustomrecipe$playExperienceSound(player);
        if (player.getRandom().nextFloat() < 0.01F) {
            ItemStack essence = new ItemStack(combat ? DatapackItems.COMBAT_ESSENCE : DatapackItems.MINING_ESSENCE);
            if (!player.getInventory().add(essence)) player.drop(essence, false);
        }
        if (combat) {
            combatExperience = Math.addExact(combatExperience, gained);
            while (combatExperience >= combatExperienceRequired()) {
                combatExperience -= combatExperienceRequired();
                combatLevel++;
                categoryLevelUp(player, "Combat", combatLevel);
                grantCombatLevelAccessories(player);
            }
        } else {
            miningExperience = Math.addExact(miningExperience, gained);
            while (miningExperience >= miningExperienceRequired()) {
                miningExperience -= miningExperienceRequired();
                miningLevel++;
                categoryLevelUp(player, "Mining", miningLevel);
            }
        }
        recentExperienceActionBar = "+" + gained + (combat ? " Combat XP" : " Mining XP");
        recentExperienceActionBarTicks = 40;
    }

    private void categoryLevelUp(ServerPlayer player, String category, int level) {
        addLevelExperience(player, 5);
        if (levelMessagesEnabled) {
            player.sendSystemMessage(Component.literal(category + " Level Up! Level " + level
                    + " (+5 Player XP, +5 Base HP, +1 Base Defense)")
                    .withStyle(style -> style.withColor(0xFFAA00).withBold(true)));
        }
    }

    private static void hypixelcustomrecipe$playExperienceSound(ServerPlayer player) {
        player.connection.send(new ClientboundSoundPacket(
                BuiltInRegistries.SOUND_EVENT.wrapAsHolder(SoundEvents.EXPERIENCE_ORB_PICKUP),
                SoundSource.PLAYERS,
                player.getX(), player.getY(), player.getZ(),
                0.25F, 1.5F, player.getRandom().nextLong()
        ));
    }

    /** Adds gained Minecraft XP levels to the separate SkyBlock level progression. */
    public void addLevelExperience(ServerPlayer player, int amount) {
        if (amount <= 0) return;
        hypixelcustomrecipe$playExperienceSound(player);
        levelExperience = Math.addExact(levelExperience, amount);
        while (levelExperience >= 50) {
            levelExperience -= 50;
            skyblockLevel++;
            if (skyblockLevel >= 10) SkyblockAdvancements.award(player, "levels", "level_10");
            if (skyblockLevel >= 25) SkyblockAdvancements.award(player, "levels", "level_25");
            addCoins(player, 1000L);
            if (levelMessagesEnabled) {
                player.sendSystemMessage(Component.literal(
                        "SkyBlock Level Up! Level " + skyblockLevel
                                + " rewards: +1,000 coins, +10% Health, +10% Defense, +11% Intelligence, "
                                + "+9% Strength, +9% Crit Damage, +1 Crit Chance, and +10% category XP gain "
                                + "(" + (int) Math.round(categoryExperienceMultiplier() * 100.0D) + "% total).")
                        .withStyle(style -> style.withColor(0x55FFFF).withBold(true)));
            }
        }
    }

    /** Five vanilla Minecraft XP levels are required for SkyBlock Level 1. */
    private static int requiredExperienceForLevel(int currentLevel) {
        long cost = 5L;
        for (int i = 0; i < currentLevel; i++) {
            cost = (long) Math.ceil(cost * 1.65D);
            if (cost >= Integer.MAX_VALUE) return Integer.MAX_VALUE;
        }
        return (int) cost;
    }

    /** Subtracts post-vanilla-mitigation damage using the custom Defense formula. */
    public double applyDefense(double incomingDamage) {
        return stats.applyDefense(incomingDamage, activePet.trueDefenseBonus());
    }

    public boolean applyIncomingDamage(float vanillaDamage) {
        int effective = (int) Math.round(applyDefense(vanillaDamage) * 10.0);
        if (effective > 0) currentHealth = Math.max(0, currentHealth - effective);
        return currentHealth <= 0;
    }

    /** Applies fixed percentage damage without the Defense reduction. */
    public boolean applyTrueDamage(float damage) {
        int effective = (int) Math.round(Math.max(0.0F, damage) * 10.0);
        if (effective > 0) currentHealth = Math.max(0, currentHealth - effective);
        return currentHealth <= 0;
    }

    /** Keeps Health regeneration paused for five seconds after entity combat. */
    public void markCombat() {
        combatTicksRemaining = 100;
        healthRegenerationProgress = 0.0;
    }

    /** Restores custom Health points; one vanilla heart is 20 custom points. */
    public void heal(int amount) {
        // Zero custom Health is a committed death state. Only the respawn
        // callbacks may restore Health; regeneration and healing cannot revive
        // a player while the server is processing death.
        if (amount > 0 && currentHealth > 0) {
            currentHealth = Math.min(necronHealingCap(), currentHealth + amount);
        }
    }

    /** Starts the Necron guard set-bonus cooldown without charging mana. */
    public boolean tryStartNecronGuardCooldown() {
        if (necronGuardCooldownTicks > 0) return false;
        necronGuardCooldownTicks = 600;
        return true;
    }


    public void savePersistentData(ServerPlayer player, ValueOutput output) {
        output.putInt("hypixel_health", currentHealth);
        output.putInt("hypixel_max_health", maximumHealth);
        output.putInt("hypixel_void_ravager_health_penalty", voidRavagerHealthPenalty);
        output.putInt("hypixel_pet", activePet.ordinal());
        output.putInt("hypixel_necron_guard_cooldown", necronGuardCooldownTicks);
        output.putLong("hypixel_coins", coins);
        output.putInt("hypixel_skyblock_level", skyblockLevel);
        output.putInt("hypixel_skyblock_level_xp", levelExperience);
        output.putInt("hypixel_combat_level", combatLevel);
        output.putInt("hypixel_combat_xp", combatExperience);
        output.putInt("hypixel_zombie_kills", zombieKillCount);
        output.putInt("hypixel_spider_kills", spiderKillCount);
        output.putBoolean("hypixel_hunter_talisman_granted", hunterTalismanGranted);
        output.putBoolean("hypixel_hunter_ring_granted", hunterRingGranted);
        output.putInt("hypixel_mining_level", miningLevel);
        output.putInt("hypixel_mining_xp", miningExperience);
        output.putInt("hypixel_farming_level", farmingLevel);
        output.putInt("hypixel_farming_xp", farmingExperience);
        output.putInt("hypixel_gold_blocks_since_golden_gem", goldBlocksSinceGoldenGem);
        output.putInt("hypixel_mew_bad_luck_stacks", mewBadLuckStacks);
        output.putInt("hypixel_mew_cat_kills_since_stack", blackCatKillsSinceMewStack);
        output.putBoolean("hypixel_mew_good_luck", mewGoodLuck);
        output.putString("hypixel_deja_vu_purchases", dejaVuPurchaseCounts.entrySet().stream()
                .map(entry -> entry.getKey() + "=" + entry.getValue())
                .collect(java.util.stream.Collectors.joining(";")));
        output.putBoolean("hypixel_level_messages_enabled", levelMessagesEnabled);
        output.putString("hypixel_tutorial_version", tutorialVersionSent);
        output.putBoolean("hypixel_auto_pickup_enabled", autoPickupEnabled);
        output.putBoolean("hypixel_keep_inventory_enabled", keepInventoryEnabled);
        output.putString("hypixel_pending_advancements", String.join(";", pendingAdvancements));
        output.putBoolean("hypixel_super_hidden_tab_unlocked", superHiddenTabUnlocked);
        output.putInt("hypixel_not_gonna_work_bud_clicks", notGonnaWorkBudClicks);
        mana.savePersistentData(output);
        AccessoryBag.save(player, output);
        GemTankMenu.save(player, output);
        PersonalDeletorHandler.save(player, output);
        SackHandler.save(player, output);
    }

    public void loadPersistentData(ServerPlayer player, ValueInput input) {
        player.getAttribute(Attributes.MAX_HEALTH).setBaseValue(1000000000.0);
        player.getAttribute(Attributes.ATTACK_DAMAGE).setBaseValue(0.0);
        if (player.isAlive()) player.setHealth(1000000000.0F);

        voidRavagerHealthPenalty = Math.max(0, input.getIntOr("hypixel_void_ravager_health_penalty", 0));
        int savedMaximum = input.getIntOr("hypixel_max_health", 0);
        int savedHealth = input.getIntOr("hypixel_health", -1);
        if (savedMaximum > 0 && savedHealth >= 0) {
            maximumHealth = savedMaximum;
            // A zero-Health value can be saved if the server stops while a
            // player is in the death transition. A newly loaded player is
            // alive again, so do not restore that stale dead state on login.
            currentHealth = savedHealth == 0 ? savedMaximum : Math.min(savedHealth, savedMaximum);
            healthInitialized = true;
        }

        mana.loadPersistentData(input);
        AccessoryBag.load(player, input);
        GemTankMenu.load(player, input);
        PersonalDeletorHandler.load(player, input);
        SackHandler.load(player, input);
        necronGuardCooldownTicks = Math.max(0, input.getIntOr("hypixel_necron_guard_cooldown", 0));
        coins = Math.max(0L, input.getLongOr("hypixel_coins", 0L));
        skyblockLevel = Math.max(0, input.getIntOr("hypixel_skyblock_level", 0));
        levelExperience = Math.max(0, input.getIntOr("hypixel_skyblock_level_xp", 0));
        levelExperience = Math.min(levelExperience, 49);
        combatLevel = Math.max(0, input.getIntOr("hypixel_combat_level", 0));
        combatExperience = Math.max(0, input.getIntOr("hypixel_combat_xp", 0));
        zombieKillCount = Math.max(0, input.getIntOr("hypixel_zombie_kills", 0));
        spiderKillCount = Math.max(0, input.getIntOr("hypixel_spider_kills", 0));
        hunterTalismanGranted = input.getBooleanOr("hypixel_hunter_talisman_granted", false);
        hunterRingGranted = input.getBooleanOr("hypixel_hunter_ring_granted", false);
        combatExperience = Math.min(combatExperience, combatExperienceRequired() - 1);
        miningLevel = Math.max(0, input.getIntOr("hypixel_mining_level", 0));
        miningExperience = Math.max(0, input.getIntOr("hypixel_mining_xp", 0));
        miningExperience = Math.min(miningExperience, miningExperienceRequired() - 1);
        farmingLevel = Math.max(0, input.getIntOr("hypixel_farming_level", 0));
        farmingExperience = Math.max(0, input.getIntOr("hypixel_farming_xp", 0));
        farmingExperience = Math.min(farmingExperience, farmingExperienceRequired() - 1);
        goldBlocksSinceGoldenGem = Math.max(0, Math.min(999, input.getIntOr("hypixel_gold_blocks_since_golden_gem", 0)));
        mewBadLuckStacks = Math.max(0, Math.min(2, input.getIntOr("hypixel_mew_bad_luck_stacks", 0)));
        blackCatKillsSinceMewStack = Math.max(0, input.getIntOr("hypixel_mew_cat_kills_since_stack", 0));
        mewGoodLuck = input.getBooleanOr("hypixel_mew_good_luck", false);
        dejaVuPurchaseCounts.clear();
        String savedDejaVu = input.getStringOr("hypixel_deja_vu_purchases", "");
        if (!savedDejaVu.isBlank()) for (String entry : savedDejaVu.split(";")) {
            int separator = entry.lastIndexOf('=');
            if (separator > 0) try {
                dejaVuPurchaseCounts.put(entry.substring(0, separator),
                        Math.max(0, Integer.parseInt(entry.substring(separator + 1))));
            } catch (NumberFormatException ignored) {}
        }
        levelMessagesEnabled = input.getBooleanOr("hypixel_level_messages_enabled", true);
        tutorialVersionSent = input.getStringOr("hypixel_tutorial_version", "");
        autoPickupEnabled = input.getBooleanOr("hypixel_auto_pickup_enabled", true);
        keepInventoryEnabled = input.getBooleanOr("hypixel_keep_inventory_enabled", false);
        superHiddenTabUnlocked = input.getBooleanOr("hypixel_super_hidden_tab_unlocked", false);
        notGonnaWorkBudClicks = Math.max(0, Math.min(100, input.getIntOr("hypixel_not_gonna_work_bud_clicks", 0)));
        mafiaBazaarStreak = 0;
        mafiaAmountOneReady = false;
        pendingAdvancements.clear();
        String pending = input.getStringOr("hypixel_pending_advancements", "");
        if (!pending.isBlank()) for (String key : pending.split(";")) if (key.contains("/")) pendingAdvancements.add(key);
        int petIndex = input.getIntOr("hypixel_pet", 0);
        Pet[] pets = Pet.values();
        if (petIndex >= 0 && petIndex < pets.length) {
            activePet = pets[petIndex];

        }
    }

    public void startAstraeaOrbs() {
        astraeaOrbTicks = 100;
        astraeaDefenseTicks = 200;
    }


    private int maximumManaFor(Pet pet) {
        int intelligenceBonus = stats.manaMaximum() - SkyblockStats.BASE.manaMaximum();
        int maximum = Math.max(1, pet.manaMaximum() + intelligenceBonus);
        return keepInventoryEnabled ? Math.max(1, (int) Math.floor(maximum * 0.95D)) : maximum;
    }

    private int manaRegenerationFor(Pet pet) {
        int intelligenceBonus = stats.manaRegeneration() - SkyblockStats.BASE.manaRegeneration();
        int regeneration = Math.max(0, pet.manaRegeneration() + intelligenceBonus);
        return keepInventoryEnabled ? Math.max(0, (int) Math.floor(regeneration * 0.95D)) : regeneration;
    }

    public SkyblockStats applyPetStatBonuses(SkyblockStats base) {
        return switch (activePet) {
            case MAXOR -> new SkyblockStats(base.health(), base.defense() * 2,
                    base.strength(), base.armorStrength(), base.weaponStrength(),
                    base.critChance(), base.critDamage(), base.intelligence(),
                    base.manaMaximum(), base.manaRegeneration(), base.weaponDamage());
            case GOLDOR -> new SkyblockStats(base.health(), base.defense(),
                    base.strength() * 2, base.armorStrength() * 2, base.weaponStrength() * 2,
                    base.critChance(), base.critDamage(), Math.max(0, (int) Math.round(base.intelligence() * 0.90D)),
                    base.manaMaximum(), base.manaRegeneration(), base.weaponDamage());
            case NECRON -> new SkyblockStats(base.health() * 2, base.defense() * 2,
                    base.strength() * 2, base.armorStrength() * 2, base.weaponStrength() * 2,
                    base.critChance() * 2, base.critDamage() * 2, base.intelligence() * 2,
                    base.manaMaximum() * 2, base.manaRegeneration() * 2, base.weaponDamage() * 2.0D);
            default -> base;
        };
    }

    public void activatePet(ServerPlayer player, Pet pet) {
        if (activePet == Pet.IRON_GOLEM) player.removeEffect(MobEffects.RESISTANCE);
        removePetDisplay();
        activePet = pet;
        if (pet == Pet.IRON_GOLEM) {
            player.addEffect(new MobEffectInstance(MobEffects.RESISTANCE, Integer.MAX_VALUE, 0, false, false, true));
        }
        mana.configure(maximumManaFor(pet), manaRegenerationFor(pet));
        if (pet != Pet.NONE) spawnPetDisplay(player, pet);
    }

    private void spawnPetDisplay(ServerPlayer player, Pet pet) {
        ItemStack head = new ItemStack(Items.PLAYER_HEAD);
        switch (pet) {
            case ENDERMAN -> head.set(DataComponents.PROFILE, ResolvableProfile.createUnresolved("MHF_Enderman"));
            case IRON_GOLEM -> head.set(DataComponents.PROFILE, ResolvableProfile.createUnresolved("MHF_Golem"));
            case ENDER_DRAGON -> setHeadTexture(head,
                    "eyJ0ZXh0dXJlcyI6eyJTS0lOIjp7InVybCI6Imh0dHA6Ly90ZXh0dXJlcy5taW5lY3JhZnQubmV0L3RleHR1cmUvYWVjM2ZmNTYzMjkwYjEzZmYzYmNjMzY4OThhZjdlYWE5ODhiNmNjMThkYzI1NDE0N2Y1ODM3NGFmZTliMjFiOSJ9fX0=");
            case GOLDEN_DRAGON -> setHeadTexture(head,
                    "eyJ0ZXh0dXJlcyI6eyJTS0lOIjp7InVybCI6Imh0dHA6Ly90ZXh0dXJlcy5taW5lY3JhZnQubmV0L3RleHR1cmUvMmU5ZjliMWZjMDE0MTY2Y2I0NmEwOTNlNTM0OWIyYmY2ZWRkMjAxYjY4MGQ2MmU0OGRiZjNhZjliMDQ1OTExNiJ9fX0=");
            case MAXOR -> head = new ItemStack(DatapackItems.MAXOR_PET);
            case STORM -> head = new ItemStack(DatapackItems.STORM_PET);
            case GOLDOR -> head = new ItemStack(DatapackItems.GOLDOR_PET);
            case NECRON -> head = new ItemStack(DatapackItems.NECRON_PET);
            default -> { return; }
        }

        ServerLevel level = (ServerLevel) player.level();

        // Remove any legacy armor-stand pet followers left behind by older
        // versions. Armor stands can be destroyed/recreated around lava deaths,
        // which previously allowed a new stand to be spawned every tick.
        for (ArmorStand oldDisplay : level.getEntitiesOfClass(ArmorStand.class,
                player.getBoundingBox().inflate(256.0D),
                entity -> entity.isMarker() && entity.isInvisible() && entity.isInvulnerable())) {
            oldDisplay.discard();
        }

        Display.ItemDisplay display = EntityTypes.ITEM_DISPLAY.create(level, EntitySpawnReason.TRIGGERED);
        if (display == null) return;
        display.setItemStack(head);
        display.setItemTransform(ItemDisplayContext.HEAD);
        display.setTransformation(new Transformation(new Vector3f(), new Quaternionf(),
                new Vector3f(0.65F, 0.65F, 0.65F), new Quaternionf()));
        display.setPos(player.getX(), player.getY() + 1.5D, player.getZ());
        display.setNoGravity(true);
        display.setInvulnerable(true);
        display.addTag("hypixel_pet_display");
        display.addTag("hypixel_pet_display_" + player.getUUID());
        if (level.addFreshEntity(display)) {
            petDisplay = display;
        }
    }

    private static void setHeadTexture(ItemStack head, String texture) {
        Property textureProperty = new Property("textures", texture);
        PropertyMap properties = new PropertyMap(ImmutableMultimap.of("textures", textureProperty));
        GameProfile profile = new GameProfile(UUID.randomUUID(), "SkyBlockPet", properties);
        head.set(DataComponents.PROFILE, ResolvableProfile.createResolved(profile));
    }

    private void removePetDisplay() {
        if (petDisplay != null) {
            petDisplay.discard();
            petDisplay = null;
        }
    }

    private void updatePetDisplay(ServerPlayer player) {
        if (activePet == Pet.NONE) return;
        if (petDisplay == null || petDisplay.isRemoved() || petDisplay.level() != player.level()) {
            removePetDisplay();
            spawnPetDisplay(player, activePet);
            return;
        }
        double bob = Math.sin(player.tickCount * 0.12) * 0.12;
        double yaw = Math.toRadians(player.getYRot());
        // Keep the pet diagonally behind and to the player's right.
        double offsetX = Math.sin(yaw) + Math.cos(yaw);
        double offsetZ = -Math.cos(yaw) + Math.sin(yaw);
        petDisplay.setPos(player.getX() + offsetX, player.getY() + 1.5D + bob,
                player.getZ() + offsetZ);
        petDisplay.setYRot(player.getYRot());
    }


    /**
     * The datapack removes vanilla armor attributes and calculates Defense
     * through its own stat formula instead. Keep that behavior in the mod so
     * vanilla armor does not apply a second, separate armor reduction.
     */


    /** Shows the end-rod preview using the same 0.1-block raycast as AOTV. */
    private static void renderAotvPreview(ServerPlayer player) {
        if (!player.getMainHandItem().is(DatapackItems.AOTV)) return;
        BlockPos pos = SkyblockAbilityHandler.findRaycastTargetForPreview(player);
        if (pos != null) {
            ((ServerLevel) player.level()).sendParticles(ParticleTypes.END_ROD,
                    pos.getX() + 0.5, pos.getY() + 1.05, pos.getZ() + 0.5,
                    2, 0.15, 0.0, 0.15, 0.01);
        }
    }

    private String abilityCooldownHud(ServerPlayer player) {
        StringBuilder cooldowns = new StringBuilder();
        appendCooldown(cooldowns, "AOTE", mana.cooldownTicks("aote"));
        appendCooldown(cooldowns, "AOTV", mana.cooldownTicks("aotv"));
        appendCooldown(cooldowns, "Hyperion", mana.cooldownTicks("hyperion"));
        appendCooldown(cooldowns, "Astraea", mana.cooldownTicks("astraea"));
        appendCooldown(cooldowns, "AOTD", mana.cooldownTicks("aotd"));
        appendCooldown(cooldowns, "Necron's Scythe", mana.cooldownTicks("necrons_scythe"));
        appendCooldown(cooldowns, "Soul Blade", mana.cooldownTicks("soul_blade"));
        appendCooldown(cooldowns, "Zombie Sword", mana.cooldownTicks("zombie_sword"));
        appendCooldown(cooldowns, "Ornate Zombie Sword", mana.cooldownTicks("ornate_zombie_sword"));
        appendCooldown(cooldowns, "Embellished Zombie Sword", mana.cooldownTicks("embellished_zombie_sword"));
        appendCooldown(cooldowns, "Ore Tracker", mana.cooldownTicks("ore_tracker"));
        appendCooldown(cooldowns, "Dash Armor", mana.cooldownTicks("dash_armor"));
        appendCooldown(cooldowns, "Speed Talisman", mana.cooldownTicks("speed_talisman"));
        appendCooldown(cooldowns, "Grappling Hook", GrapplingHookHandler.cooldownTicks(player));
        return cooldowns.toString();
    }

    private static void appendCooldown(StringBuilder hud, String label, int remainingTicks) {
        if (remainingTicks <= 0) return;
        if (hud.length() == 0) hud.append(" | Cooldowns: ");
        else hud.append(" | ");
        hud.append(label).append(' ')
                .append(String.format(java.util.Locale.ROOT, "%.1fs", remainingTicks / 20.0D));
    }

    private static void stripVanillaArmorAttributes(ServerPlayer player) {
        for (EquipmentSlot slot : new EquipmentSlot[]{
                EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET
        }) {
            ItemStack stack = player.getItemBySlot(slot);
            if (!stack.isEmpty()) {
                ItemAttributeModifiers modifiers = stack.get(DataComponents.ATTRIBUTE_MODIFIERS);
                if (modifiers == null || !modifiers.equals(ItemAttributeModifiers.EMPTY)) {
                    stack.set(DataComponents.ATTRIBUTE_MODIFIERS, ItemAttributeModifiers.EMPTY);
                }

                String itemPath = BuiltInRegistries.ITEM.getKey(stack.getItem()).getPath();
                int defense = ModArmorItems.getVanillaArmorDefense(itemPath);
                int strength = ModArmorItems.getVanillaArmorStrength(itemPath);
                if (defense > 0) {
                    ItemLore existingLore = stack.getOrDefault(DataComponents.LORE, ItemLore.EMPTY);
                    boolean hasDefenseLore = existingLore.lines().stream()
                            .anyMatch(line -> line.getString().startsWith("Defense:"));
                    if (!hasDefenseLore) {
                        List<Component> lines = new ArrayList<>(existingLore.lines());
                        lines.add(Component.literal("Defense: " + defense).withStyle(ChatFormatting.GREEN));
                        if (strength > 0) {
                            lines.add(Component.literal("Strength: " + strength).withStyle(ChatFormatting.RED));
                        }
                        stack.set(DataComponents.LORE, new ItemLore(lines));
                    }
                }
            }
        }
    }

    private static boolean isArmorPiece(ServerPlayer player, EquipmentSlot slot, String itemId) {
        String path = BuiltInRegistries.ITEM.getKey(player.getItemBySlot(slot).getItem()).getPath();
        return path.equals(itemId) || (path.startsWith(itemId + "_")
                && path.substring((itemId + "_").length()).matches("(?:[0-9]+star|3star_void)"));
    }

    private void tickHealthRegeneration(ServerPlayer player) {
        if (currentHealth <= 0 || !player.isAlive()) {
            healthRegenerationProgress = 0.0;
            return;
        }
        if (combatTicksRemaining > 0) {
            combatTicksRemaining--;
            healthRegenerationProgress = 0.0;
            return;
        }

        if (currentHealth >= necronHealingCap()) {
            healthRegenerationProgress = 0.0;
            return;
        }

        // Each armor piece contributes its own regeneration bonus per 4 seconds.
        EquipmentSlot[] slots = {EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET};
        String[] suffixes = {"_helmet", "_chestplate", "_leggings", "_boots"};
        double armorBonusPerFourSeconds = 0.0;

        // Protector Dragon piece values: helmet 15, chestplate 30,
        // leggings 20, boots 10 Health per 4 seconds (75 total).
        if (isArmorPiece(player, EquipmentSlot.HEAD, "protector_dragon_helmet")) armorBonusPerFourSeconds += 15.0;
        if (isArmorPiece(player, EquipmentSlot.CHEST, "protector_dragon_chestplate")) armorBonusPerFourSeconds += 30.0;
        if (isArmorPiece(player, EquipmentSlot.LEGS, "protector_dragon_leggings")) armorBonusPerFourSeconds += 20.0;
        if (isArmorPiece(player, EquipmentSlot.FEET, "protector_dragon_boots")) armorBonusPerFourSeconds += 10.0;

        // Necron's individual piece values: helmet 70, chestplate 180,
        // leggings 100, boots 25 Health per 4 seconds.
        if (isArmorPiece(player, EquipmentSlot.HEAD, "necron_helmet")) armorBonusPerFourSeconds += 70.0;
        if (isArmorPiece(player, EquipmentSlot.CHEST, "necron_chestplate")) armorBonusPerFourSeconds += 180.0;
        if (isArmorPiece(player, EquipmentSlot.LEGS, "necron_leggings")) armorBonusPerFourSeconds += 100.0;
        if (isArmorPiece(player, EquipmentSlot.FEET, "necron_boots")) armorBonusPerFourSeconds += 25.0;

        for (EquipmentSlot slot : slots) {
            armorBonusPerFourSeconds += EnchantmentSupport.level(player, player.getItemBySlot(slot), "rejuvenate") * 10.0;
        }
        double healthPerFourSeconds = 25.0 + armorBonusPerFourSeconds;

        healthRegenerationProgress += healthPerFourSeconds / 80.0;

        int wholeHealth = (int) healthRegenerationProgress;
        if (wholeHealth > 0) {
            heal(wholeHealth);
            healthRegenerationProgress -= wholeHealth;
        }
    }

    public SkyblockStats applyCategoryBonuses(SkyblockStats base) {
        int totalCategoryLevels = combatLevel + miningLevel + farmingLevel;
        return base.add(totalCategoryLevels * 50, totalCategoryLevels, 0, 0, 0, 0, 0, 0, 0);
    }

    private void tick(ServerPlayer player) {
        if (necronGuardCooldownTicks > 0) necronGuardCooldownTicks--;
        // Keep one permanent Stat Viewer in hotbar slot 9, matching the datapack.
        for (int slot = 0; slot < player.getInventory().getContainerSize(); slot++) {
            if (slot != 8 && player.getInventory().getItem(slot).is(DatapackItems.STAT_VIEWER)) {
                player.getInventory().setItem(slot, ItemStack.EMPTY);
            }
        }
        if (!player.getInventory().getItem(8).is(DatapackItems.STAT_VIEWER)) {
            player.getInventory().setItem(8, new ItemStack(DatapackItems.STAT_VIEWER));
        }
        if (player.getOffhandItem().is(DatapackItems.STAT_VIEWER)) {
            player.setItemSlot(EquipmentSlot.OFFHAND, ItemStack.EMPTY);
        }
        stripVanillaArmorAttributes(player);
        stats = applyPetStatBonuses(SkyblockLevelBonuses.apply(AccessoryBag.applyGemstoneAccessories(player, AccessoryBag.applyAdminRing(player, applyCategoryBonuses(
                VanillaWeaponStats.applyHeldWeapon(ModArmorItems.getSkyblockStats(player), player.getMainHandItem())))), skyblockLevel));
        stats = SkyblockAdvancements.applyStatBonuses(player, stats);
        // DARK Roaring overrides every other mana source while the complete tier is worn.
        if (ModArmorItems.isWearingFullDarkRoaringSet(player)) {
            stats = new SkyblockStats(stats.health(), stats.defense(), stats.strength(),
                    stats.armorStrength(), stats.weaponStrength(), stats.critChance(), stats.critDamage(),
                    stats.intelligence(), 10000, 100, stats.weaponDamage());
        }
        if (astraeaDefenseTicks > 0) {
            stats = stats.add(0, 500, 0, 0, 0, 0, 0, 0, 0);
            astraeaDefenseTicks--;
        }
        stats = applyKeepInventoryPenalty(stats);

        int recalculatedMaximum = Math.max(1, (int) Math.floor(stats.health()
                * Math.pow(0.98D, maxorLaserStacks) * Math.pow(0.90D, necronFlameWallStacks)
                * witherTrialMaxHealthMultiplier) - voidRavagerHealthPenalty);
        if (!healthInitialized) {
            maximumHealth = recalculatedMaximum;
            currentHealth = maximumHealth;
            healthInitialized = true;
        } else if (currentHealth <= 0) {
            // Do not refill the external Health pool here. A player at zero
            // must remain dead until ServerPlayerEvents.AFTER_RESPAWN calls
            // resetAfterRespawn().
            maximumHealth = recalculatedMaximum;
        } else {
            int healthDifference = recalculatedMaximum - maximumHealth;
            maximumHealth = recalculatedMaximum;
            currentHealth = Math.max(1, Math.min(necronHealingCap(), currentHealth + healthDifference));
        }

        // The custom Health pool is authoritative. Keep vanilla health as a
        // very large reserve so even large custom hits cannot trigger vanilla death before
        // resistance, shields, and other mitigation have run.
        player.getAttribute(Attributes.MAX_HEALTH).setBaseValue(1000000000.0);
        player.getAttribute(Attributes.ATTACK_DAMAGE).setBaseValue(0.0);
        if (player.isAlive() && player.getHealth() < 1000000000.0F) player.setHealth(1000000000.0F);

        if (activePet == Pet.IRON_GOLEM && !player.hasEffect(MobEffects.RESISTANCE)) {
            player.addEffect(new MobEffectInstance(
                    MobEffects.RESISTANCE, Integer.MAX_VALUE, 0, false, false, true));
        }
        tickHealthRegeneration(player);
        if (ModArmorItems.isWearingFullDarkRoaringSet(player)) {
            mana.configure(keepInventoryEnabled ? 9500 : 10000,
                    keepInventoryEnabled ? 95 : 100); // 5 mana/tick = 100 mana/second.
        } else {
            mana.configure(AccessoryBag.applyManaMaximumMultiplier(player, maximumManaFor(activePet)),
                    manaRegenerationFor(activePet));
        }
        mana.tick();
        renderAotvPreview(player);
        if (!manaBossBar.getPlayers().contains(player)) manaBossBar.addPlayer(player);
        manaBossBar.setName(Component.literal(
                "Mana: " + mana.currentMana() + " / " + mana.maximumMana()));
        manaBossBar.setProgress(Math.max(0.0F, Math.min(1.0F,
                mana.currentMana() / (float) mana.maximumMana())));
        updatePetDisplay(player);

        if (astraeaOrbTicks > 0) {
            ServerLevel level = (ServerLevel) player.level();
            double rotation = (100 - astraeaOrbTicks) * Math.toRadians(5.0);
            var darkDust = new net.minecraft.core.particles.DustParticleOptions(0x141414, 2.0F);
            for (int i = 0; i < 4; i++) {
                double angle = rotation + i * (Math.PI / 2.0);
                double x = player.getX() + Math.cos(angle) * 2.2;
                double y = player.getY() + 1.0;
                double z = player.getZ() + Math.sin(angle) * 2.2;
                level.sendParticles(darkDust, x, y, z, 5, 0.06, 0.06, 0.06, 0.0);
                level.sendParticles(ParticleTypes.SOUL_FIRE_FLAME,
                        x, y + 0.2, z, 1, 0.15, 0.15, 0.15, 0.0);
                level.sendParticles(darkDust, x, y, z, 1, 0.05, 0.05, 0.05, 0.0);
            }
            astraeaOrbTicks--;
        }

        if (recentExperienceActionBarTicks > 0) {
            recentExperienceActionBarTicks--;
        } else {
            recentExperienceActionBar = "";
        }

        if (++hudUpdateTicks >= 1) {
            hudUpdateTicks = 0;
            var hud = Component.literal("Health: ")
                    .withStyle(ChatFormatting.RED)
                    .append(Component.literal(String.format(java.util.Locale.ROOT, "%d/%d",
                            (int) Math.round(currentHealth / 10.0),
                            (int) Math.round(maximumHealth / 10.0)))
                            .withStyle(ChatFormatting.RED))
                    .append(Component.literal(" | ").withStyle(ChatFormatting.WHITE))
                    .append(Component.literal("Defense: ").withStyle(ChatFormatting.GREEN))
                    .append(Component.literal(Integer.toString(stats.defense()))
                            .withStyle(ChatFormatting.GREEN))
                    .append(Component.literal(String.format(java.util.Locale.ROOT,
                            " | Level: %d (%d/%d XP)", skyblockLevel, levelExperience,
                            levelExperienceRequired())).withStyle(ChatFormatting.WHITE))
                    .append(Component.literal(" | Coins: " + String.format(java.util.Locale.ROOT, "%,d", coins)).withStyle(ChatFormatting.GOLD))
                    .append(Component.literal(abilityCooldownHud(player)).withStyle(ChatFormatting.WHITE));
            if (!recentExperienceActionBar.isEmpty()) {
                hud = hud.append(Component.literal(" | " + recentExperienceActionBar)
                        .withStyle(ChatFormatting.YELLOW));
            }
            player.connection.send(new ClientboundSetActionBarTextPacket(hud));
        }
    }
}
