package com.blackgear.offlimits.core.forge.mixin.via;

import com.viaversion.viaversion.api.connection.UserConnection;
import com.viaversion.viaversion.api.data.entity.EntityTracker;
import com.viaversion.viaversion.api.protocol.packet.PacketWrapper;
import com.viaversion.viaversion.api.type.Type;
import com.viaversion.viaversion.api.type.Types;
import com.viaversion.viaversion.exception.InformativeException;
import java.util.BitSet;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.LocalCapture;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Observes the byte arrays consumed by ViaBackwards' writeLightArrays method.
 * The original BitSet is retained so each array is associated with its source
 * section bit, including entries discarded before/after the legacy 18-bit mask.
 */
@Pseudo
@Mixin(
    targets = "com.viaversion.viabackwards.protocol.v1_17to1_16_4.rewriter.BlockItemPacketRewriter1_17$3",
    remap = false
)
public abstract class ViaLightCaptureMixin {
    @Unique private BitSet offlimits$activeLightMask;
    @Unique private int offlimits$nextSetBit;
    @Unique private int offlimits$lightCallIndex;
    @Unique private boolean offlimits$activeSkyLayer;

    @Inject(method = "lambda$register$0", at = @At("HEAD"), remap = false)
    private void offlimits$beginLightPacket(PacketWrapper wrapper, CallbackInfo ci) {
        this.offlimits$lightCallIndex = 0;
    }


    @Inject(
        method = "lambda$register$0",
        at = @At(
            value = "INVOKE",
            target = "Lcom/viaversion/viabackwards/protocol/v1_17to1_16_4/rewriter/BlockItemPacketRewriter1_17$3;writeLightArrays(Lcom/viaversion/viaversion/api/protocol/packet/PacketWrapper;Ljava/util/BitSet;III)V",
            ordinal = 0
        ),
        locals = LocalCapture.CAPTURE_FAILHARD,
        remap = false
    )
    private void offlimits$captureEmptyLightMasks(
        PacketWrapper wrapper,
        CallbackInfo ci,
        EntityTracker tracker,
        int startSectionIndex,
        long[] skyLightMask,
        long[] blockLightMask,
        int legacySkyMask,
        int legacyBlockMask,
        long[] emptySkyLightMask,
        long[] emptyBlockLightMask
    ) {
        ViaForgeBridge.captureEmptyLight(wrapper, emptySkyLightMask, true);
        ViaForgeBridge.captureEmptyLight(wrapper, emptyBlockLightMask, false);
    }

    @Inject(method = "writeLightArrays", at = @At("HEAD"), remap = false)
    private void offlimits$beginLightArrays(
        PacketWrapper wrapper,
        BitSet mask,
        int startSectionIndex,
        int legacyMask,
        int worldSectionHeight,
        CallbackInfo ci
    ) {
        this.offlimits$activeLightMask = mask;
        this.offlimits$nextSetBit = 0;
        this.offlimits$activeSkyLayer = this.offlimits$lightCallIndex++ == 0;
    }

    @Redirect(
        method = "writeLightArrays",
        at = @At(
            value = "INVOKE",
            target = "Lcom/viaversion/viaversion/api/protocol/packet/PacketWrapper;read(Lcom/viaversion/viaversion/api/type/Type;)Ljava/lang/Object;"
        ),
        remap = false
    )
    private Object offlimits$captureDiscardedLightArrays(PacketWrapper wrapper, Type type) throws InformativeException {
        Object value = wrapper.read(type);
        if (type == Types.BYTE_ARRAY_PRIMITIVE && value instanceof byte[] && this.offlimits$activeLightMask != null) {
            int bitIndex = this.offlimits$activeLightMask.nextSetBit(this.offlimits$nextSetBit);
            if (bitIndex >= 0) {
                this.offlimits$nextSetBit = bitIndex + 1;
                ViaForgeBridge.captureLight(wrapper, bitIndex, (byte[]) value, this.offlimits$activeSkyLayer);
            }
        }
        return value;
    }
}
