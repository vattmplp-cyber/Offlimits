package com.blackgear.offlimits.core.forge.mixin.via;

import com.blackgear.offlimits.core.forge.compat.via.ViaForgeBridge;
import net.minecraft.network.Connection;
import net.minecraft.network.protocol.Packet;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Snapshot collision state when native 1.16.5 movement packets enter the
 * outbound connection, before ViaBackwards rewrites their on-ground flags.
 */
@Mixin(Connection.class)
public abstract class ViaBridgeConnectionSendMixin {
    @Inject(method = "send(Lnet/minecraft/network/protocol/Packet;)V", at = @At("HEAD"))
    private void offlimits$traceMovement(Packet<?> packet, CallbackInfo ci) {
        ViaForgeBridge.traceClientPacket((Connection) (Object) this, packet);
    }
}
