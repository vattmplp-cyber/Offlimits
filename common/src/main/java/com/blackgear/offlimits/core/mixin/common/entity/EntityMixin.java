package com.blackgear.offlimits.core.mixin.common.entity;

import com.blackgear.offlimits.Offlimits;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Constant;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyConstant;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(Entity.class)
public abstract class EntityMixin {
    @Inject(method = "resetPos()V", at = @At("HEAD"), require = 0)
    private void offlimits$traceSpawnPreparationHead(CallbackInfo ci) {
        Entity entity = (Entity) (Object) this;
        if (entity instanceof net.minecraft.world.entity.player.Player) {
            Offlimits.LOGGER.info("[JOIN TRACE] Entity.resetPos HEAD playerY={}", entity.getY());
        }
    }

    @Inject(method = "resetPos()V", at = @At("TAIL"), require = 0)
    private void offlimits$traceSpawnPreparationTail(CallbackInfo ci) {
        Entity entity = (Entity) (Object) this;
        if (entity instanceof net.minecraft.world.entity.player.Player) {
            Offlimits.LOGGER.info("[JOIN TRACE] Entity.resetPos TAIL playerY={}", entity.getY());
        }
    }

    @ModifyConstant(
        method = "resetPos()V",
        constant = @Constant(doubleValue = 0.0D),
        require = 0
    )
    private double offlimits$minimumPlayerSpawnY(double original) {
        return Offlimits.INSTANCE.getMinBuildHeight();
    }

    @ModifyConstant(
        method = "resetPos()V",
        constant = @Constant(doubleValue = 256.0D),
        require = 0
    )
    private double offlimits$maximumPlayerSpawnY(double original) {
        return Offlimits.INSTANCE.getMaxBuildHeight();
    }
}
