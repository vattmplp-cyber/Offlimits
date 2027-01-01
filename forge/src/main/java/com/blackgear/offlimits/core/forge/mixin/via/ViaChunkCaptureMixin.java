package com.blackgear.offlimits.core.forge.mixin.via;

import com.blackgear.offlimits.core.forge.compat.via.ViaForgeBridge;

import com.blackgear.offlimits.Offlimits;
import com.viaversion.viaversion.api.data.entity.EntityTracker;
import com.viaversion.viaversion.api.minecraft.chunks.Chunk;
import com.viaversion.viaversion.api.protocol.packet.PacketWrapper;
import com.viaversion.viaversion.rewriter.BlockRewriter;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.LocalCapture;

/**
 * Captures the already-decoded full chunk immediately before ViaBackwards
 * slices its ChunkSection[] to the legacy 16-section window.
 */
@Pseudo
@Mixin(
    targets = "com.viaversion.viabackwards.protocol.v1_17to1_16_4.rewriter.BlockItemPacketRewriter1_17",
    remap = false
)
public abstract class ViaChunkCaptureMixin {
    @Inject(
        method = "lambda$registerPackets$6",
        at = @At(
            value = "INVOKE",
            target = "Ljava/util/Arrays;copyOfRange([Ljava/lang/Object;II)[Ljava/lang/Object;"
        ),
        locals = LocalCapture.CAPTURE_FAILHARD,
        remap = false
    )
    private void offlimits$captureExtraSections(
        BlockRewriter blockRewriter,
        PacketWrapper wrapper,
        CallbackInfo ci,
        EntityTracker tracker,
        int worldSectionHeight,
        Chunk chunk,
        int startSectionIndex
    ) {
        try {
            ViaForgeBridge.captureChunk(chunk, tracker, worldSectionHeight, startSectionIndex);
        } catch (Throwable throwable) {
            Offlimits.LOGGER.error("[VIA BRIDGE] chunk capture failed", throwable);
        }
    }
}
