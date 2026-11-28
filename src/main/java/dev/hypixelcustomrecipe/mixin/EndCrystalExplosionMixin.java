package dev.hypixelcustomrecipe.mixin;

import dev.hypixelcustomrecipe.MaxorEncounter;
import net.minecraft.world.entity.boss.enderdragon.EndCrystal;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.Constant;
import org.spongepowered.asm.mixin.injection.ModifyConstant;

/**
 * Maxor's challenge crystals remain breakable, but their explosion has no power.
 * Other End Crystals retain vanilla behavior.
 */
@Mixin(EndCrystal.class)
public abstract class EndCrystalExplosionMixin {
    @ModifyConstant(method = "hurtServer", constant = @Constant(floatValue = 6.0F))
    private float hypixelcustomrecipe$zeroMaxorCrystalExplosion(float vanillaPower) {
        EndCrystal crystal = (EndCrystal) (Object) this;
        return MaxorEncounter.isChallengeCrystal(crystal.getUUID()) ? 0.0F : vanillaPower;
    }
}
