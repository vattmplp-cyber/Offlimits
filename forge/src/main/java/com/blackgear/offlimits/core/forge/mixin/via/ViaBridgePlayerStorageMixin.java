package com.blackgear.offlimits.core.forge.mixin.via;

import com.blackgear.offlimits.core.forge.compat.via.ViaForgeBridge;
import com.viaversion.viabackwards.protocol.v1_21_2to1_21.storage.PlayerStorage;
import com.viaversion.viaversion.api.connection.UserConnection;
import com.viaversion.viaversion.api.protocol.Protocol;
import com.viaversion.viaversion.api.protocol.packet.PacketWrapper;
import com.viaversion.viaversion.exception.InformativeException;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

/**
 * Keep ViaBackwards' own position-delta input emulation unless the independent
 * viaCustomPlayerInput property selects Offlimits' native-key input packet.
 */
@Mixin(value = PlayerStorage.class, remap = false)
public abstract class ViaBridgePlayerStorageMixin {
    @Redirect(
        method = "tick(Lcom/viaversion/viaversion/api/connection/UserConnection;)V",
        at = @At(
            value = "INVOKE",
            target = "Lcom/viaversion/viaversion/api/protocol/packet/PacketWrapper;sendToServer(Ljava/lang/Class;)V",
            remap = false
        ),
        remap = false
    )
    private void offlimits$sendOrKeepNativePlayerInput(
        PacketWrapper packet,
        Class<? extends Protocol> protocol,
        UserConnection user
    ) throws InformativeException {
        PlayerStorage storage = (PlayerStorage) (Object) this;
        if (ViaForgeBridge.shouldUseCustomPlayerInput(user)) {
            return;
        }

        packet.sendToServer(protocol);
        ViaForgeBridge.traceViaPlayerInput(user, packet, storage);
    }
}
