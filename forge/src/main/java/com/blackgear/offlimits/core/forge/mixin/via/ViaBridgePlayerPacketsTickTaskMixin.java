package com.blackgear.offlimits.core.forge.mixin.via;

import com.blackgear.offlimits.core.forge.compat.via.ViaForgeBridge;
import com.viaversion.viabackwards.protocol.v1_21_2to1_21.task.PlayerPacketsTickTask;
import com.viaversion.viabackwards.protocol.v1_21_2to1_21.storage.PlayerStorage;
import com.viaversion.viaversion.api.connection.UserConnection;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Stop the ViaBackwards 5.8.0 asynchronous repeating task from emitting a
 * second CLIENT_TICK_END or position-derived PLAYER_INPUT packet.
 */
@Mixin(value = PlayerPacketsTickTask.class, remap = false)
public abstract class ViaBridgePlayerPacketsTickTaskMixin {
    @Inject(
        method = "run(Lcom/viaversion/viaversion/api/connection/UserConnection;Lcom/viaversion/viabackwards/protocol/v1_21_2to1_21/storage/PlayerStorage;)V",
        at = @At("HEAD"),
        cancellable = true,
        remap = false
    )
    private void offlimits$cancelOutOfBandTick(UserConnection user, PlayerStorage storage, CallbackInfo ci) {
        if (ViaForgeBridge.cancelPlayerPacketsTickTask(user)) {
            ci.cancel();
        }
    }
}
