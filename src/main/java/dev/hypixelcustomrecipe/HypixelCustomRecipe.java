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
        // The custom item models and textures live in assets/hypixel/.
        // Register that namespace so Polymer includes them in its generated pack.
        PolymerResourcePackUtils.addModAssets("hypixel");

        ModItems.initialize();
        DatapackItems.initialize();
        GemstoneItems.initialize();
        GemstoneCoreItems.initialize();
        GemstoneAccessoryItems.initialize();
        GemstoneOreBlocks.initialize();
        GemstoneWorldGeneration.initialize();
        GemstoneOreMiningHandler.initialize();
        MiningExperienceHandler.initialize();
        IronAlloyDropHandler.initialize();
        dev.hypixelcustomrecipe.entity.holy.HolyWarEntities.initialize();
        dev.hypixelcustomrecipe.entity.puppet.PuppetEntities.initialize();
        PuppetEncounter.initialize();
        HolyWarHandler.initialize();
        ModArmorItems.initialize();
        ModCreativeTab.initialize();
        RecipeUnlocker.initialize();
        SkyblockPlayerState.initialize();
        EnemyHealthScaling.initialize();
        EnemyTestCommand.initialize();
        SkyblockAbilityHandler.initialize();
        NecronGuardHandler.initialize();
        WitherPetAbilities.initialize();
        DamageNumberHandler.initialize();
        VoidriddenEffects.initialize();
        VoidriddenMobs.initialize();
        VoidTrailManager.initialize();
        BossMusicManager.initialize();
        BossArena.initialize();
        MaxorEncounter.initialize();
        StormEncounter.initialize();
        GoldorEncounter.initialize();
        NecronEncounter.initialize();
        BossTestCommand.initialize();
        LOGGER.info("Registered the migrated SkyBlock item, recipe, stat, and ability systems. Holy Dragon content is excluded.");
    }
}
