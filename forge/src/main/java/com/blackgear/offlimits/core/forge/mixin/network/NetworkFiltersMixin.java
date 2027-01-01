package com.blackgear.offlimits.core.forge.mixin.network;

import io.netty.channel.ChannelHandler;
import io.netty.channel.ChannelPipeline;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Coerce;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Forge 1.16.5 NetworkFilters.injectIfNecessary iterates
 * Map<String, Function<NetworkManager, VanillaPacketFilter>>. Its
 * lambda$injectIfNecessary$1(NetworkManager, String, Function) calls
 * ChannelPipeline.addBefore(String, String, ChannelHandler), returning the
 * ChannelPipeline. Keep that insertion idempotent even if two callers race.
 */
@Pseudo
@Mixin(targets = "net.minecraftforge.network.NetworkFilters", remap = false)
public abstract class NetworkFiltersMixin {
    private static final Logger OFFLIMITS_LOGGER = LogManager.getLogger("offlimits");

    @Inject(
        method = "injectIfNecessary",
        at = @At("HEAD"),
        remap = false,
        require = 1
    )
    private static void offlimits$traceNetworkFiltersHead(@Coerce Object manager, CallbackInfo ci) {
        OFFLIMITS_LOGGER.info("[JOIN TRACE] NetworkFilters.injectIfNecessary HEAD");
    }

    @Redirect(
        method = "lambda$injectIfNecessary$1",
        at = @At(
            value = "INVOKE",
            target = "Lio/netty/channel/ChannelPipeline;addBefore(Ljava/lang/String;Ljava/lang/String;Lio/netty/channel/ChannelHandler;)Lio/netty/channel/ChannelPipeline;"
        ),
        remap = false,
        require = 1
    )
    private static ChannelPipeline offlimits$addFilterOnlyWhenMissing(
        ChannelPipeline pipeline,
        String baseName,
        String handlerName,
        ChannelHandler handler
    ) {
        if (pipeline.get(handlerName) != null) {
            OFFLIMITS_LOGGER.debug(
                "[NETWORK FILTER] skipped existing Forge handler={}",
                handlerName
            );
            return pipeline;
        }

        try {
            return pipeline.addBefore(baseName, handlerName, handler);
        } catch (IllegalArgumentException exception) {
            // A second thread may insert the same handler after our get()
            // check. Suppress only that duplicate-name race; preserve unrelated
            // pipeline errors such as a missing packet_handler.
            if (pipeline.get(handlerName) != null) {
                OFFLIMITS_LOGGER.debug(
                    "[NETWORK FILTER] skipped concurrent Forge handler={}",
                    handlerName
                );
                return pipeline;
            }
            throw exception;
        }
    }
}
