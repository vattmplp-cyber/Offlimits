package com.blackgear.offlimits.core.mixin.client;

import com.blackgear.offlimits.Offlimits;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.core.SectionPos;
import net.minecraft.network.protocol.game.ClientboundLoginPacket;
import net.minecraft.network.protocol.game.ClientboundRespawnPacket;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Constant;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyConstant;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ClientPacketListener.class)
public class ClientPacketListenerMixin {
    @ModifyConstant(
        method = "readSectionList",
        constant = @Constant(intValue = 18),
        require = 0
    )
    private int offlimits$lightSectionCount(int original) {
        return Offlimits.LIGHT.getLightSectionCount();
    }

    @Redirect(
        method = "readSectionList",
        at = @At(
            value = "INVOKE",
            target = "Lnet/minecraft/core/SectionPos;asLong(III)J"
        ),
        require = 0
    )
    private long offlimits$lightSectionPosition(int x, int sectionY, int z) {
        return SectionPos.asLong(x, sectionY + Offlimits.INSTANCE.getMinSection(), z);
    }

    @Inject(
        method = "handleLogin(Lnet/minecraft/network/protocol/game/ClientboundLoginPacket;)V",
        at = @At("TAIL")
    )
    private void offlimits$logInitialWorld(ClientboundLoginPacket packet, CallbackInfo ci) {
        Offlimits.LOGGER.info("[WORLD SWITCH] type=join dimension={}", packet.getDimension());
    }

    @Inject(
        method = "handleRespawn(Lnet/minecraft/network/protocol/game/ClientboundRespawnPacket;)V",
        at = @At("TAIL")
    )
    private void offlimits$logRespawnWorld(ClientboundRespawnPacket packet, CallbackInfo ci) {
        Offlimits.LOGGER.info("[WORLD SWITCH] type=respawn dimension={}", packet.getDimension());
    }
}
