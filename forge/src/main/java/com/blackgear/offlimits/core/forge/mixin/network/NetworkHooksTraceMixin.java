package com.blackgear.offlimits.core.forge.mixin.network;

import com.blackgear.offlimits.Offlimits;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Coerce;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Logs entry to Forge's registry sync before it delegates to NetworkFilters. */
@Pseudo
@Mixin(targets = "net.minecraftforge.fml.network.NetworkHooks", remap = false)
public abstract class NetworkHooksTraceMixin {
    @Inject(
        method = "sendMCRegistryPackets",
        at = @At("HEAD"),
        remap = false,
        require = 1
    )
    private static void offlimits$traceRegistrySyncHead(
        @Coerce Object manager,
        String direction,
        CallbackInfo ci
    ) {
        Offlimits.LOGGER.info("[JOIN TRACE] NetworkHooks.sendMCRegistryPackets HEAD direction={}", direction);
    }
}
