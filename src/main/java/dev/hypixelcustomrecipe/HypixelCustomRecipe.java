package dev.hypixelcustomrecipe;

import dev.hypixelcustomrecipe.entity.voidridden.VoidriddenEffects;
import dev.hypixelcustomrecipe.entity.voidridden.VoidriddenMobs;
import dev.hypixelcustomrecipe.entity.voidridden.VoidTrailManager;
import eu.pb4.polymer.resourcepack.api.PolymerResourcePackUtils;
import net.fabricmc.api.ModInitializer;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public final class HypixelCustomRecipe implements ModInitializer {
    public static final String MOD_ID = "hypixelcustomrecipe";
    public static final Logger LOGGER = LoggerFactory.getLogger(MOD_ID);

    @Override
    public void onInitialize() {
        PolymerResourcePackUtils.addModAssets("hypixel");
        ModItems.initialize();
        HollowLogs.initialize();
        DatapackItems.initialize();
        GemstoneItems.initialize();
        GemstoneCoreItems.initialize();
        GemstoneAccessoryItems.initialize();
        GemstoneOreBlocks.initialize();
        GemstoneWorldGeneration.initialize();
        MithrilItems.initialize();
        GemstoneOreMiningHandler.initialize();
        AutoPickupHandler.initialize();
        MiningExperienceHandler.initialize();
        GreedHandler.initialize();
        MidasPickaxeHandler.initialize();
        FarmingHandler.initialize();
        IronAlloyDropHandler.initialize();
        SlayerAccessoryHandler.initialize();
        dev.hypixelcustomrecipe.entity.holy.HolyWarEntities.initialize();
        dev.hypixelcustomrecipe.entity.playernpc.PlayerNpcEntities.initialize();
        dev.hypixelcustomrecipe.entity.playernpc.PlayerNpcCommand.initialize();

        HolyWarHandler.initialize();
        ModArmorItems.initialize();
        ModCreativeTab.initialize();
        RecipeUnlocker.initialize();
        SkyblockPlayerState.initialize();
        SkyblockAdvancements.initialize();
        CoinEconomy.initialize();
        BazaarMarket.initialize();
        SkyblockAbilityHandler.initialize();
        EnemyGearProgression.initialize();
        NecronGuardHandler.initialize();
        WitherPetAbilities.initialize();
        DamageNumberHandler.initialize();
        VoidriddenEffects.initialize();
        VoidriddenMobs.initialize();
        VoidTrailManager.initialize();
        RoaringArmorHandler.initialize();
        RoaringChargeHandler.initialize();
        BossMusicManager.initialize();
        BossArena.initialize();
        MaxorEncounter.initialize();
        StormEncounter.initialize();
        GoldorEncounter.initialize();
        NecronEncounter.initialize();
        LividEncounter.initialize();
        BossTestCommand.initialize();
        LevelCommand.initialize();
        BazaarCommand.initialize();
        AuctionHouse.initialize();
        UtilityCommands.initialize();
        LOGGER.info("Registered the migrated SkyBlock item, recipe, stat, and ability systems. Holy Dragon content is excluded.");
    }
}
