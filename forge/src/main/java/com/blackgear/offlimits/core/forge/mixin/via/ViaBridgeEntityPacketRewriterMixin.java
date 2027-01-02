package com.blackgear.offlimits.core.forge.mixin.via;

import com.blackgear.offlimits.core.forge.compat.via.ViaForgeBridge;
import com.viaversion.viabackwards.protocol.v1_21_2to1_21.rewriter.EntityPacketRewriter1_21_2;
import com.viaversion.viaversion.api.connection.UserConnection;
import com.viaversion.viaversion.api.protocol.packet.PacketWrapper;
import com.viaversion.viaversion.api.type.Types;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * 1.21.2 packs onGround in bit 0 and horizontalCollision in bit 1.
 * ViaBackwards 5.8.0 only forwarded bit 0 and always cleared bit 1.
 */
@Mixin(value = EntityPacketRewriter1_21_2.class, remap = false)
public abstract class ViaBridgeEntityPacketRewriterMixin {
    @Inject(
        method = "fixOnGround(Lcom/viaversion/viaversion/api/protocol/packet/PacketWrapper;)V",
        at = @At("HEAD"),
        cancellable = true,
        remap = false
    )
    private void offlimits$preserveHorizontalCollision(PacketWrapper wrapper, CallbackInfo ci) {
        UserConnection user = wrapper.user();
        if (!ViaForgeBridge.customHorizColEnabled() || !ViaForgeBridge.isModernTarget(user)) {
            return;
        }

        boolean onGround = wrapper.read(Types.BOOLEAN);
        boolean horizontalCollision = ViaForgeBridge.horizontalCollision(user);
        short flags = (short) ((onGround ? 1 : 0) | (horizontalCollision ? 2 : 0));
        wrapper.write(Types.UNSIGNED_BYTE, Short.valueOf(flags));
        ci.cancel();
    }
}
