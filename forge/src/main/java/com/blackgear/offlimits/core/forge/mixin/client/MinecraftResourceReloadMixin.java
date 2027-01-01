package com.blackgear.offlimits.core.forge.mixin.client;

import com.blackgear.offlimits.core.forge.compat.resources.ResourcePackReloadQueue;
import java.util.concurrent.CompletableFuture;
import net.minecraft.client.Minecraft;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Ensures a server switch cannot start a second ModelBakery resource reload
 * while the previous resource-pack reload is still running.
 */
@Mixin(Minecraft.class)
public abstract class MinecraftResourceReloadMixin {
    @Inject(
        method = "reloadResourcePacks()Ljava/util/concurrent/CompletableFuture;",
        at = @At("HEAD"),
        cancellable = true
    )
    private void offlimits$serializeResourcePackReloads(
        CallbackInfoReturnable<CompletableFuture<Void>> cir
    ) {
        if (!ResourcePackReloadQueue.isReentrantCall()) {
            cir.setReturnValue(ResourcePackReloadQueue.enqueue((Minecraft) (Object) this));
        }
    }
}
