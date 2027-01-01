package com.blackgear.offlimits.core.mixin.common.level;

import com.blackgear.offlimits.Offlimits;
import net.minecraft.world.level.Level;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(Level.class)
public class LevelMixin {
    @Inject(
        method = "isOutsideBuildHeight(I)Z",
        at = @At("HEAD"),
        cancellable = true
    )
    private static void offlimits$isOutsideBuildHeight(int y, CallbackInfoReturnable<Boolean> cir) {
        cir.setReturnValue(y < Offlimits.INSTANCE.getMinBuildHeight()
            || y >= Offlimits.INSTANCE.getMaxBuildHeight());
    }

    @Inject(
        method = "isOutsideBuildHeight(Lnet/minecraft/core/BlockPos;)Z",
        at = @At("HEAD"),
        cancellable = true,
        require = 0
    )
    private static void offlimits$isOutsideBuildHeightPos(
        net.minecraft.core.BlockPos pos,
        CallbackInfoReturnable<Boolean> cir
    ) {
        int y = pos.getY();
        cir.setReturnValue(y < Offlimits.INSTANCE.getMinBuildHeight()
            || y >= Offlimits.INSTANCE.getMaxBuildHeight());
    }

    @Inject(
        method = "isOutsideSpawnableHeight(I)Z",
        at = @At("HEAD"),
        cancellable = true,
        require = 0
    )
    private static void offlimits$isOutsideSpawnableHeight(int y, CallbackInfoReturnable<Boolean> cir) {
        cir.setReturnValue(y < Offlimits.INSTANCE.getMinBuildHeight()
            || y >= Offlimits.INSTANCE.getMaxBuildHeight());
    }
}
