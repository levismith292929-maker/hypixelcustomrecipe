package dev.hypixelcustomrecipe.mixin;

import dev.hypixelcustomrecipe.FarmingHandler;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.SugarCaneBlock;
import net.minecraft.world.level.block.Blocks;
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
        // A cane block at age 15 can only have a cane block appear directly
        // above it during this tick when natural growth succeeds. Do not rely
        // on the parent block's post-tick age value: mappings/implementation
        // details can make that state check miss otherwise successful growth.
        if (state.getValue(SugarCaneBlock.AGE) == 15
                && level.getBlockState(pos.above()).is(Blocks.SUGAR_CANE)) {
            FarmingHandler.markNaturalSugarCaneGrowth(pos.above());
        }
    }
}
