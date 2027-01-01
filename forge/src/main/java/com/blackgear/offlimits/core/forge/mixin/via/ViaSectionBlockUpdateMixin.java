package com.blackgear.offlimits.core.forge.mixin.via;

import com.blackgear.offlimits.core.forge.compat.via.ViaForgeBridge;

import com.blackgear.offlimits.Offlimits;
import com.viaversion.viaversion.api.minecraft.BlockChangeRecord;
import com.viaversion.viaversion.api.protocol.packet.PacketWrapper;
import com.viaversion.viaversion.api.type.Types;
import com.viaversion.viaversion.exception.InformativeException;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * ViaBackwards' exact 1.17 multiblock handler cancels the whole packet when
 * its packed section Y is outside 0..15. Preserve those records before cancel.
 */
@Pseudo
@Mixin(
    targets = "com.viaversion.viabackwards.protocol.v1_17to1_16_4.rewriter.BlockItemPacketRewriter1_17$4",
    remap = false
)
public abstract class ViaSectionBlockUpdateMixin {
    @Inject(method = "lambda$register$0", at = @At("HEAD"), cancellable = true, remap = false)
    private void offlimits$captureOutOfRangeSection(
        PacketWrapper wrapper,
        CallbackInfo ci
    ) throws InformativeException {
        long packedSectionPosition = wrapper.get(Types.LONG, 0);
        int sectionY = (int) (packedSectionPosition << 44 >> 44);
        if (sectionY < 0 || sectionY >= 16) {
            try {
                BlockChangeRecord[] changes = wrapper.passthrough(Types.VAR_LONG_BLOCK_CHANGE_ARRAY);
                ViaForgeBridge.captureSectionBlockUpdates(wrapper, packedSectionPosition, changes);
            } catch (Throwable throwable) {
                Offlimits.LOGGER.error("[VIA BRIDGE] section block update capture failed", throwable);
            }
            wrapper.cancel();
            ci.cancel();
        }
    }
}
