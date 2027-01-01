package com.blackgear.offlimits.core.mixin.common.entity;

import com.blackgear.offlimits.Offlimits;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.Constant;
import org.spongepowered.asm.mixin.injection.ModifyConstant;

@Mixin(Entity.class)
public abstract class EntityMixin {
    @ModifyConstant(
        method = {"preparePlayerToSpawn", "prepareForSpawn"},
        constant = @Constant(doubleValue = 0.0D),
        require = 0
    )
    private double offlimits$minimumPlayerSpawnY(double original) {
        return Offlimits.INSTANCE.getMinBuildHeight();
    }

    @ModifyConstant(
        method = {"preparePlayerToSpawn", "prepareForSpawn"},
        constant = @Constant(doubleValue = 256.0D),
        require = 0
    )
    private double offlimits$maximumPlayerSpawnY(double original) {
        return Offlimits.INSTANCE.getMaxBuildHeight();
    }
}
