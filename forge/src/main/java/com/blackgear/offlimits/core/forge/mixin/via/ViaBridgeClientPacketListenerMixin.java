package com.blackgear.offlimits.core.forge.mixin.via;

import com.blackgear.offlimits.core.forge.compat.via.ViaForgeBridge;
import com.blackgear.offlimits.core.mixin.client.HeightCollisionTrace;

import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.network.protocol.game.ClientboundLoginPacket;
import net.minecraft.network.protocol.game.ClientboundRespawnPacket;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Minecraft dispatches these packet handlers twice: first on Netty, where
 * PacketUtils schedules the packet, then on the render thread. Keep those two
 * passes separate and pair them by packet identity.
 */
@Mixin(ClientPacketListener.class)
public abstract class ViaBridgeClientPacketListenerMixin {
    @Inject(method = "handleLogin(Lnet/minecraft/network/protocol/game/ClientboundLoginPacket;)V", at = @At("HEAD"))
    private void offlimits$trackJoin(ClientboundLoginPacket packet, CallbackInfo ci) {
        if (Minecraft.getInstance().isSameThread()) {
            ViaForgeBridge.onRenderWorldTransition(packet, "join");
        } else {
            ViaForgeBridge.onNettyWorldTransition(packet, "join");
        }
    }

    @Inject(method = "handleRespawn(Lnet/minecraft/network/protocol/game/ClientboundRespawnPacket;)V", at = @At("HEAD"))
    private void offlimits$trackRespawn(ClientboundRespawnPacket packet, CallbackInfo ci) {
        if (Minecraft.getInstance().isSameThread()) {
            ViaForgeBridge.onRenderWorldTransition(packet, "respawn");
        } else {
            ViaForgeBridge.onNettyWorldTransition(packet, "respawn");
        }
    }

    @Inject(method = "handleLogin(Lnet/minecraft/network/protocol/game/ClientboundLoginPacket;)V", at = @At("TAIL"))
    private void offlimits$flushAfterJoin(ClientboundLoginPacket packet, CallbackInfo ci) {
        ViaForgeBridge.flushReadyPendingChunks();
        HeightCollisionTrace.inspect("join");
    }

    @Inject(method = "handleRespawn(Lnet/minecraft/network/protocol/game/ClientboundRespawnPacket;)V", at = @At("TAIL"))
    private void offlimits$flushAfterRespawn(ClientboundRespawnPacket packet, CallbackInfo ci) {
        ViaForgeBridge.flushReadyPendingChunks();
        HeightCollisionTrace.inspect("respawn");
    }
}
