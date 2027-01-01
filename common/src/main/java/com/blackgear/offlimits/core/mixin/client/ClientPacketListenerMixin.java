package com.blackgear.offlimits.core.mixin.client;

import com.blackgear.offlimits.Offlimits;
import com.blackgear.offlimits.core.mixin.client.HeightCollisionTrace;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.network.protocol.game.ClientboundLoginPacket;
import net.minecraft.network.protocol.game.ClientboundRespawnPacket;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ClientPacketListener.class)
public class ClientPacketListenerMixin {
    @Inject(
        method = "handleLogin(Lnet/minecraft/network/protocol/game/ClientboundLoginPacket;)V",
        at = @At("TAIL")
    )
    private void offlimits$logInitialWorld(ClientboundLoginPacket packet, CallbackInfo ci) {
        Offlimits.LOGGER.info("[WORLD SWITCH] type=join dimension={}", packet.getDimension());
        HeightCollisionTrace.inspect("join");
    }

    @Inject(
        method = "handleRespawn(Lnet/minecraft/network/protocol/game/ClientboundRespawnPacket;)V",
        at = @At("TAIL")
    )
    private void offlimits$logRespawnWorld(ClientboundRespawnPacket packet, CallbackInfo ci) {
        Offlimits.LOGGER.info("[WORLD SWITCH] type=respawn dimension={}", packet.getDimension());
        HeightCollisionTrace.inspect("respawn");
    }
}
