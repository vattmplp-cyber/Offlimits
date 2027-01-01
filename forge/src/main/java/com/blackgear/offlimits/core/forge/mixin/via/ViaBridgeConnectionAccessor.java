package com.blackgear.offlimits.core.forge.mixin.via;

import io.netty.channel.Channel;
import net.minecraft.network.Connection;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(Connection.class)
public interface ViaBridgeConnectionAccessor {
    @Accessor("channel")
    Channel offlimits$getChannel();
}
