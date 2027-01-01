package com.blackgear.offlimits.core.forge.mixin.network;

import com.blackgear.offlimits.core.forge.compat.network.NettyTrace;
import io.netty.channel.Channel;
import io.netty.channel.ChannelHandlerContext;
import javax.annotation.Nullable;
import net.minecraft.network.Connection;
import net.minecraft.network.protocol.Packet;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(Connection.class)
public abstract class ConnectionTraceMixin {
    @Shadow @Final @Nullable private Channel channel;

    @Inject(
        method = "channelActive(Lio/netty/channel/ChannelHandlerContext;)V",
        at = @At("TAIL"),
        require = 0
    )
    private void offlimits$installRawTrace(ChannelHandlerContext context, CallbackInfo ci) {
        NettyTrace.install(this.channel);
    }

    @Inject(
        method = "channelRead0(Lio/netty/channel/ChannelHandlerContext;Lnet/minecraft/network/protocol/Packet;)V",
        at = @At("HEAD"),
        require = 0
    )
    private void offlimits$traceInbound(
        ChannelHandlerContext context,
        Packet<?> packet,
        CallbackInfo ci
    ) {
        NettyTrace.inbound(this, this.channel, packet);
    }

    @Inject(
        method = "send(Lnet/minecraft/network/protocol/Packet;)V",
        at = @At("HEAD"),
        require = 0
    )
    private void offlimits$traceOutbound(Packet<?> packet, CallbackInfo ci) {
        NettyTrace.outbound(this, this.channel, packet);
    }

    @Inject(
        method = "exceptionCaught(Lio/netty/channel/ChannelHandlerContext;Ljava/lang/Throwable;)V",
        at = @At("HEAD"),
        require = 0
    )
    private void offlimits$traceDecoderFailure(
        ChannelHandlerContext context,
        Throwable throwable,
        CallbackInfo ci
    ) {
        NettyTrace.exception(this, this.channel, throwable);
    }
}
