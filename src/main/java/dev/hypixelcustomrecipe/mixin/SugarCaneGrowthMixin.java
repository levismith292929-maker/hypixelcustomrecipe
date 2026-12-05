package dev.hypixelcustomrecipe.mixin;

import dev.hypixelcustomrecipe.FarmingHandler;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.SugarCaneBlock;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(SugarCaneBlock.class)
public abstract class SugarCaneGrowthMixin {
    @Inject(method = "randomTick", at = @At("TAIL"))
    private void hypixel$trackNaturalSugarCaneGrowth(BlockState state, ServerLevel level,
                                                     BlockPos pos, RandomSource random, CallbackInfo ci) {
        if (state.getValue(SugarCaneBlock.AGE) == 15
                && level.getBlockState(pos).getValue(SugarCaneBlock.AGE) == 0
                && level.getBlockState(pos.above()).is(net.minecraft.world.level.block.Blocks.SUGAR_CANE)) {
            FarmingHandler.markNaturalSugarCaneGrowth(pos.above());
        }
    }
}
