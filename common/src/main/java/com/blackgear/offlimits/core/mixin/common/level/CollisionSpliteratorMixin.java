package com.blackgear.offlimits.core.mixin.common.level;

import com.blackgear.offlimits.Offlimits;
import net.minecraft.world.level.CollisionSpliterator;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.Constant;
import org.spongepowered.asm.mixin.injection.ModifyConstant;

/**
 * Expands the vanilla collision iterator's vertical scan to the configured
 * build-height interval. In 1.16.5 the lower comparison is strict (> 0), so
 * the replacement is minBuildHeight - 1 to include the bottommost block.
 */
@Mixin(CollisionSpliterator.class)
public abstract class CollisionSpliteratorMixin {
    @ModifyConstant(
        method = "collisionCheck",
        constant = @Constant(intValue = 0),
        require = 0
    )
    private int offlimits$minimumCollisionY(int original) {
        return Offlimits.INSTANCE.getMinBuildHeight() - 1;
    }

    @ModifyConstant(
        method = "collisionCheck",
        constant = @Constant(intValue = 256),
        require = 0
    )
    private int offlimits$maximumCollisionY(int original) {
        return Offlimits.INSTANCE.getMaxBuildHeight();
    }

    @ModifyConstant(
        method = "collisionCheck",
        constant = @Constant(intValue = 255),
        require = 0
    )
    private int offlimits$maximumInclusiveCollisionY(int original) {
        return Offlimits.INSTANCE.getMaxBuildHeight() - 1;
    }
}
