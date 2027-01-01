package com.blackgear.offlimits.core.forge.mixin.network;

import io.netty.channel.ChannelHandler;
import io.netty.channel.ChannelPipeline;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

/**
 * Forge 1.16.5 may call injectIfNecessary more than once for the same channel
 * during proxy backend switches. Make each named filter insertion idempotent
 * without skipping other filters which may not yet have been installed.
 */
@Pseudo
@Mixin(targets = "net.minecraftforge.network.NetworkFilters", remap = false)
public abstract class NetworkFiltersMixin {
    private static final Logger OFFLIMITS_LOGGER = LogManager.getLogger("offlimits");

    @Redirect(
        method = {"injectIfNecessary", "lambda$injectIfNecessary$0", "lambda$injectIfNecessary$1"},
        at = @At(
            value = "INVOKE",
            target = "Lio/netty/channel/ChannelPipeline;addBefore(Ljava/lang/String;Ljava/lang/String;Lio/netty/channel/ChannelHandler;)Lio/netty/channel/ChannelPipeline;"
        ),
        remap = false,
        require = 0
    )
    private static ChannelPipeline offlimits$addFilterOnlyWhenMissing(
        ChannelPipeline pipeline,
        String baseName,
        String handlerName,
        ChannelHandler handler
    ) {
        if (pipeline.get(handlerName) == null) {
            return pipeline.addBefore(baseName, handlerName, handler);
        }

        OFFLIMITS_LOGGER.debug(
            "[NETWORK FILTER] skipped duplicate Forge handler={} pipeline={}",
            handlerName,
            pipeline.names()
        );
        return pipeline;
    }
}
