package com.blackgear.offlimits.core.mixin.client;

import com.blackgear.offlimits.Offlimits;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.network.protocol.game.ClientboundLoginPacket;
import net.minecraft.network.protocol.game.ClientboundPlayerPositionPacket;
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
        Offlimits.LOGGER.info("[JOIN TRACE] ClientPacketListener.handleLogin TAIL reached");
        Offlimits.LOGGER.info("[WORLD SWITCH] type=join dimension={}", packet.getDimension());
    }

    @Inject(
        method = "handleRespawn(Lnet/minecraft/network/protocol/game/ClientboundRespawnPacket;)V",
        at = @At("TAIL")
    )
    private void offlimits$logRespawnWorld(ClientboundRespawnPacket packet, CallbackInfo ci) {
        Offlimits.LOGGER.info("[WORLD SWITCH] type=respawn dimension={}", packet.getDimension());
    }

    @Inject(
        method = "handleMovePlayer(Lnet/minecraft/network/protocol/game/ClientboundPlayerPositionPacket;)V",
        at = @At("HEAD"),
        require = 1
    )
    private void offlimits$traceInitialPosition(ClientboundPlayerPositionPacket packet, CallbackInfo ci) {
        Offlimits.LOGGER.info("[JOIN TRACE] ClientPacketListener.handleMovePlayer HEAD");
    }
}
