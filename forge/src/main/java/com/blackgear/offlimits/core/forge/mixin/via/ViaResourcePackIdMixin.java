package com.blackgear.offlimits.core.forge.mixin.via;

import com.blackgear.offlimits.core.forge.compat.via.ViaResourcePackIdQueue;
import com.viaversion.viabackwards.protocol.v1_20_3to1_20_2.storage.ResourcepackIDStorage;
import com.viaversion.viaversion.api.connection.StorableObject;
import com.viaversion.viaversion.api.connection.UserConnection;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

/**
 * Preserve each 1.21.x resource-pack UUID while ViaBackwards translates the
 * push and legacy 1.16.5 status response through the 1.20.3 -> 1.20.2 bridge.
 */
@Pseudo
@Mixin(
    targets = "com.viaversion.viabackwards.protocol.v1_20_3to1_20_2.Protocol1_20_3To1_20_2",
    remap = false
)
public abstract class ViaResourcePackIdMixin {
    @Redirect(
        method = "lambda$resourcePackHandler$17",
        at = @At(
            value = "INVOKE",
            target = "Lcom/viaversion/viaversion/api/connection/UserConnection;put(Lcom/viaversion/viaversion/api/connection/StorableObject;)V",
            remap = false
        ),
        remap = false,
        require = 1
    )
    private void offlimits$enqueueResourcePackId(UserConnection connection, StorableObject storage) {
        if (storage instanceof ResourcepackIDStorage) {
            // This storage is read only by the adjacent status handler. Do not
            // overwrite the protocol's one-slot store; the FIFO is authoritative.
            ViaResourcePackIdQueue.enqueue(connection, (ResourcepackIDStorage) storage);
        } else {
            connection.put(storage);
        }
    }

    @Redirect(
        method = "lambda$resourcePackStatusHandler$16",
        at = @At(
            value = "INVOKE",
            target = "Lcom/viaversion/viaversion/api/connection/UserConnection;get(Ljava/lang/Class;)Lcom/viaversion/viaversion/api/connection/StorableObject;",
            remap = false
        ),
        remap = false,
        require = 1
    )
    private static StorableObject offlimits$dequeueResourcePackId(
        UserConnection connection,
        Class<? extends StorableObject> storageType
    ) {
        ResourcepackIDStorage storage = ViaResourcePackIdQueue.poll(connection);
        return storage != null ? storage : connection.get(storageType);
    }
}
