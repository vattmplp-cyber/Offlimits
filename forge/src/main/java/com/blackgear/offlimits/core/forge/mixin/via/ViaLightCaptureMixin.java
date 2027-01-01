package com.blackgear.offlimits.core.forge.mixin.via;

import com.blackgear.offlimits.core.forge.compat.via.ViaForgeBridge;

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
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.LocalCapture;

/**
 * ViaBackwards 5.8.0 writeLightArrays reads three distinct regions:
 * [0,startSectionIndex), the legacy 18-bit window, then
 * [startSectionIndex+18, worldSectionHeight+2). Only the first and third
 * regions are discarded modern light sections; the middle region is emitted
 * into the vanilla packet and must never be treated as sidecar data.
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
    @Unique private int offlimits$arrayReadIndex;
    @Unique private int offlimits$lowRangeReads;
    @Unique private int offlimits$legacyRangeReads;
    @Unique private int offlimits$startSectionIndex;
    @Unique private int offlimits$worldSectionHeight;
    @Unique private boolean offlimits$activeSkyLayer;
    @Unique private long offlimits$packetGeneration;

    @Inject(method = "lambda$register$0", at = @At("HEAD"), remap = false)
    private void offlimits$beginLightPacket(PacketWrapper wrapper, CallbackInfo ci) {
        this.offlimits$lightCallIndex = 0;
        this.offlimits$packetGeneration = ViaForgeBridge.generation();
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
        com.viaversion.viaversion.api.data.entity.EntityTracker tracker,
        int startSectionIndex,
        long[] skyLightMask,
        long[] blockLightMask,
        int legacySkyMask,
        int legacyBlockMask,
        long[] emptySkyLightMask,
        long[] emptyBlockLightMask
    ) {
        ViaForgeBridge.captureEmptyLight(wrapper, emptySkyLightMask, true, this.offlimits$packetGeneration);
        ViaForgeBridge.captureEmptyLight(wrapper, emptyBlockLightMask, false, this.offlimits$packetGeneration);
    }

    @Inject(method = "writeLightArrays", at = @At("HEAD"), remap = false)
    private void offlimits$beginLightArrays(
        PacketWrapper wrapper,
        BitSet mask,
        int legacyMask,
        int startSectionIndex,
        int worldSectionHeight,
        CallbackInfo ci
    ) {
        this.offlimits$activeLightMask = mask;
        this.offlimits$nextSetBit = 0;
        this.offlimits$arrayReadIndex = 0;
        this.offlimits$lowRangeReads = mask.get(0, startSectionIndex).cardinality();
        this.offlimits$legacyRangeReads = Integer.bitCount(legacyMask);
        this.offlimits$startSectionIndex = startSectionIndex;
        this.offlimits$worldSectionHeight = worldSectionHeight;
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
            int arrayIndex = this.offlimits$arrayReadIndex++;
            int bitIndex = -1;

            if (arrayIndex < this.offlimits$lowRangeReads) {
                bitIndex = this.offlimits$activeLightMask.nextSetBit(this.offlimits$nextSetBit);
                if (bitIndex >= 0 && bitIndex < this.offlimits$startSectionIndex) {
                    this.offlimits$nextSetBit = bitIndex + 1;
                } else {
                    bitIndex = -1;
                }
            } else if (arrayIndex >= this.offlimits$lowRangeReads + this.offlimits$legacyRangeReads) {
                int highRangeStart = this.offlimits$startSectionIndex + 18;
                if (this.offlimits$nextSetBit < highRangeStart) {
                    this.offlimits$nextSetBit = highRangeStart;
                }
                bitIndex = this.offlimits$activeLightMask.nextSetBit(this.offlimits$nextSetBit);
                if (bitIndex >= 0 && bitIndex < this.offlimits$worldSectionHeight + 2) {
                    this.offlimits$nextSetBit = bitIndex + 1;
                } else {
                    bitIndex = -1;
                }
            }

            if (bitIndex >= 0) {
                ViaForgeBridge.captureLight(wrapper, bitIndex, (byte[]) value, this.offlimits$activeSkyLayer, this.offlimits$packetGeneration);
            }
        }
        return value;
    }
}
