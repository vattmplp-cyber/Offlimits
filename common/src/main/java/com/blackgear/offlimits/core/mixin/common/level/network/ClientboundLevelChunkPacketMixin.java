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
    @Shadow private int chunkX;
    @Shadow private int chunkZ;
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
        if (Math.abs(this.chunkX + 3) <= 2 && Math.abs(this.chunkZ - 2) <= 2) {
            int mask = this.availableSections;
            int dataLength = this.buffer == null ? 0 : this.buffer.length;
            Offlimits.LOGGER.info(
                "[PACKET CHECK] chunk={},{} full={} mask=0x{} (bin={}) dataLen={}",
                this.chunkX,
                this.chunkZ,
                this.fullChunk,
                Integer.toHexString(mask),
                Integer.toBinaryString(mask),
                dataLength
            );
        }
    }
}
