package com.blackgear.offlimits.core.mixin.common.level;

import com.blackgear.offlimits.Offlimits;
import net.minecraft.world.level.BlockGetter;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Overwrite;

@Mixin(BlockGetter.class)
public interface BlockGetterMixin {
    /**
     * @author ItsBlackGear
     * @reason The vanilla interface hard-codes the default world top.
     */
    @Overwrite
    default int getMaxBuildHeight() {
        return Offlimits.INSTANCE.getMaxBuildHeight();
    }
}
