package com.blackgear.offlimits.core.mixin.common.level;

import com.blackgear.offlimits.Offlimits;
import net.minecraft.util.BitStorage;
import net.minecraft.util.Mth;
import net.minecraft.world.level.levelgen.Heightmap;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(Heightmap.class)
public class HeightmapMixin {
    @Redirect(
        method = "<init>",
        at = @At(value = "NEW", target = "(II)Lnet/minecraft/util/BitStorage;")
    )
    public BitStorage offlimits$init(int bits, int size) {
        int requiredBits = Mth.ceillog2(Offlimits.INSTANCE.getHeight() + 1);
        return new BitStorage(requiredBits, 256);
    }

    @ModifyVariable(
        method = "setHeight(III)V",
        at = @At("HEAD"),
        argsOnly = true,
        ordinal = 2,
        require = 0
    )
    private int offlimits$storeRelativeHeight(int y) {
        return y - Offlimits.INSTANCE.getMinBuildHeight();
    }

    @Inject(
        method = "getFirstAvailable(I)I",
        at = @At("RETURN"),
        cancellable = true,
        require = 0
    )
    private void offlimits$restoreAbsoluteHeight(int index, CallbackInfoReturnable<Integer> cir) {
        cir.setReturnValue(cir.getReturnValue() + Offlimits.INSTANCE.getMinBuildHeight());
    }
}
