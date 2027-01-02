package com.blackgear.offlimits.core.forge.mixin.via;

import com.blackgear.offlimits.core.forge.compat.via.ViaForgeBridge;
import com.viaversion.viabackwards.protocol.v1_21_2to1_21.task.PlayerPacketsTickTask;
import com.viaversion.viabackwards.protocol.v1_21_2to1_21.storage.PlayerStorage;
import com.viaversion.viaversion.api.connection.UserConnection;
import com.viaversion.viaversion.api.protocol.Protocol;
import com.viaversion.viaversion.api.protocol.packet.PacketWrapper;
import com.viaversion.viaversion.exception.InformativeException;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

/**
 * Keep ViaBackwards' original task running. Only replace its CLIENT_TICK_END
 * call when the explicit customTickEnd JVM property is enabled; the PLAYER_INPUT
 * emulation remains independently controlled in PlayerStorage.
 */
@Mixin(value = PlayerPacketsTickTask.class, remap = false)
public abstract class ViaBridgePlayerPacketsTickTaskMixin {
    @Redirect(
        method = "run(Lcom/viaversion/viaversion/api/connection/UserConnection;Lcom/viaversion/viabackwards/protocol/v1_21_2to1_21/storage/PlayerStorage;)V",
        at = @At(
            value = "INVOKE",
            target = "Lcom/viaversion/viaversion/api/protocol/packet/PacketWrapper;sendToServer(Ljava/lang/Class;)V",
            remap = false
        ),
        remap = false
    )
    private void offlimits$sendOrKeepNativeTickEnd(
        PacketWrapper packet,
        Class<? extends Protocol> protocol,
        UserConnection user,
        PlayerStorage storage
    ) throws InformativeException {
        if (ViaForgeBridge.shouldUseCustomTickEnd(user)) {
            return;
        }

        ViaForgeBridge.traceViaPlayerTickEnd(user, storage);
        packet.sendToServer(protocol);
    }
}
