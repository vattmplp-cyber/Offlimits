package com.blackgear.offlimits.core.forge.mixin.via;

import com.blackgear.offlimits.core.forge.compat.via.ViaForgeBridge;

import com.viaversion.viaversion.api.minecraft.BlockPosition;
import com.viaversion.viaversion.api.protocol.packet.PacketWrapper;
import com.viaversion.viaversion.api.type.Types;
import com.viaversion.viaversion.exception.InformativeException;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Captures single-block changes that the 1.17 -> 1.16.4 handler cancels
 * because their absolute Y is outside the legacy 0..255 range.
 */
@Pseudo
@Mixin(
    targets = "com.viaversion.viabackwards.protocol.v1_17to1_16_4.rewriter.BlockItemPacketRewriter1_17$5",
    remap = false
)
public abstract class ViaBlockUpdateMixin {
    @Inject(method = "lambda$register$0", at = @At("HEAD"), cancellable = true, remap = false)
    private void offlimits$captureOutOfRangeBlock(
        PacketWrapper wrapper,
        CallbackInfo ci
    ) throws InformativeException {
        BlockPosition position = wrapper.get(Types.BLOCK_POSITION1_14, 0);
        int y = position.y();
        if (y < 0 || y >= 256) {
            if (y >= com.blackgear.offlimits.Offlimits.INSTANCE.getMinBuildHeight()
                && y < com.blackgear.offlimits.Offlimits.INSTANCE.getMaxBuildHeight()) {
                int blockStateId = wrapper.get(Types.VAR_INT, 0);
                ViaForgeBridge.captureBlockUpdate(position.x(), y, position.z(), blockStateId);
            }
            wrapper.cancel();
            ci.cancel();
        }
    }
}
