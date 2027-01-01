package com.blackgear.offlimits.core.forge.mixin.via;

import com.blackgear.offlimits.core.forge.compat.via.ViaForgeBridge;

import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.network.protocol.game.ClientboundLoginPacket;
import net.minecraft.network.protocol.game.ClientboundRespawnPacket;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Bump the sidecar generation before a new world begins consuming chunk data.
 * This also covers lobby -> hub transfers that retain the same connection.
 */
@Mixin(ClientPacketListener.class)
public abstract class ViaBridgeClientPacketListenerMixin {
    @Inject(method = "handleLogin(Lnet/minecraft/network/protocol/game/ClientboundLoginPacket;)V", at = @At("HEAD"))
    private void offlimits$resetOnJoin(ClientboundLoginPacket packet, CallbackInfo ci) {
        ViaForgeBridge.resetWorld("join");
    }

    @Inject(method = "handleRespawn(Lnet/minecraft/network/protocol/game/ClientboundRespawnPacket;)V", at = @At("HEAD"))
    private void offlimits$resetOnRespawn(ClientboundRespawnPacket packet, CallbackInfo ci) {
        ViaForgeBridge.resetWorld("respawn");
    }
}
