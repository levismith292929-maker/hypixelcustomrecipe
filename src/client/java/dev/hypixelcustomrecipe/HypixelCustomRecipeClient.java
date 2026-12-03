package dev.hypixelcustomrecipe;

import net.fabricmc.api.ClientModInitializer;

public final class HypixelCustomRecipeClient implements ClientModInitializer {
    @Override
    public void onInitializeClient() {
        // Damage numbers are rendered by vanilla text display entities.
        VoidriddenMobRenderers.initialize();
        HolyWarRenderers.initialize();
        VoidEffectOverlay.initialize();
        RoaringChargeClient.initialize();
        DashInputClient.initialize();
        PlayerDeathDissolve.initialize();
    }
}
