package com.blackgear.offlimits.core.mixin.common.level.network;

import com.blackgear.offlimits.Offlimits;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.protocol.game.ClientboundLevelChunkPacket;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Constant;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyConstant;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ClientboundLevelChunkPacket.class)
public class ClientboundLevelChunkPacketMixin {
    @Shadow private int x;
    @Shadow private int z;
    @Shadow private int availableSections;
    @Shadow private boolean fullChunk;
    @Shadow private byte[] buffer;

    @ModifyConstant(
        method = "<init>(Lnet/minecraft/world/level/chunk/LevelChunk;I)V",
        constant = @Constant(intValue = 0x0000_FFFF),
        require = 0
    )
    private int offlimits$init(int original) {
        int count = Math.min(Offlimits.INSTANCE.getSectionsCount(), 32);
        return count == 32 ? -1 : (1 << count) - 1;
    }

    @ModifyConstant(
        method = {"calculateChunkSize", "extractChunkData"},
        constant = @Constant(intValue = 16),
        require = 0
    )
    private int offlimits$sectionCount(int original) {
        return Math.min(Offlimits.INSTANCE.getSectionsCount(), 32);
    }

    @Inject(
        method = "read(Lnet/minecraft/network/FriendlyByteBuf;)V",
        at = @At("TAIL")
    )
    private void offlimits$packetCheck(FriendlyByteBuf packetBuffer, CallbackInfo ci) {
        if (this.x >= -4 && this.x <= -2 && this.z >= 1 && this.z <= 3) {
            int mask = this.availableSections;
            int highestBit = mask == 0 ? -1 : 31 - Integer.numberOfLeadingZeros(mask);
            int dataLength = this.buffer == null ? 0 : this.buffer.length;
            int extraBytes = packetBuffer.readableBytes();
            Offlimits.LOGGER.info(
                "[PACKET CHECK] chunk={},{} full={} mask=0x{} bitCount={} highestBit={} dataLen={} extraBytes={}",
                this.x,
                this.z,
                this.fullChunk,
                Integer.toHexString(mask),
                Integer.bitCount(mask),
                highestBit,
                dataLength,
                extraBytes
            );
        }
    }
}
