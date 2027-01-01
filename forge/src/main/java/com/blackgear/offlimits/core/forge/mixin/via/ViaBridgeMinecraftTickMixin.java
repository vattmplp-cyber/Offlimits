package com.blackgear.offlimits.core.forge.mixin.via;

import com.blackgear.offlimits.core.forge.compat.via.ViaForgeBridge;
import net.minecraft.client.Minecraft;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * CLIENT_TICK_END belongs after all player movement and action packets in the
 * actual client tick, not on ViaBackwards' independent 50 ms scheduler.
 */
@Mixin(Minecraft.class)
public abstract class ViaBridgeMinecraftTickMixin {
    @Inject(method = "tick()V", at = @At("TAIL"))
    private void offlimits$sendClientTickEnd(CallbackInfo ci) {
        ViaForgeBridge.sendClientTickEnd();
    }
}
