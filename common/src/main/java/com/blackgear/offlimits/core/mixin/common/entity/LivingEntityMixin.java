package com.blackgear.offlimits.core.mixin.common.entity;

import com.blackgear.offlimits.Offlimits;
import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.Constant;
import org.spongepowered.asm.mixin.injection.ModifyConstant;

@Mixin(LivingEntity.class)
public abstract class LivingEntityMixin {
    /**
     * When the client is briefly missing a chunk, vanilla only applies its
     * unloaded-ground fallback above Y=0. Below zero that made entities stop
     * applying the normal downward motion. This is the final 0.0D constant
     * in travel; earlier constants are movement-vector components and fall tests.
     */
    @ModifyConstant(
        method = "travel",
        constant = @Constant(doubleValue = 0.0D, ordinal = 6),
        require = 0
    )
    private double offlimits$minimumLoadedTravelY(double original) {
        return Offlimits.INSTANCE.getMinBuildHeight();
    }

    /**
     * Teleport-to-ground must continue scanning through negative sections.
     * Method naming differs across some 1.16.5 mapping layers.
     */
    @ModifyConstant(
        method = {"randomTeleport", "attemptTeleport"},
        constant = @Constant(intValue = 0, ordinal = 0),
        require = 0
    )
    private int offlimits$minimumTeleportGroundY(int original) {
        return Offlimits.INSTANCE.getMinBuildHeight();
    }
}
