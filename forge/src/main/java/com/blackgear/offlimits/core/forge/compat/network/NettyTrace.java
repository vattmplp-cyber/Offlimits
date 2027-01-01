package com.blackgear.offlimits.core.forge.compat.network;

import io.netty.buffer.ByteBuf;
import io.netty.channel.Channel;
import io.netty.channel.ChannelHandlerContext;
import io.netty.channel.ChannelInboundHandlerAdapter;
import io.netty.channel.ChannelOutboundHandlerAdapter;
import io.netty.channel.ChannelPipeline;
import io.netty.channel.ChannelPromise;
import io.netty.util.AttributeKey;
import java.lang.reflect.Method;
import java.util.ArrayDeque;
import java.util.Collections;
import java.util.Deque;
import java.util.Map;
import java.util.WeakHashMap;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.PacketFlow;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

/**
 * Opt-in packet ring for diagnosing proxy/ViaForge disconnects. It is disabled
 * by default; enable it with -Dofflimits.nettyTrace=true. Every observer is
 * fail-open so diagnostics can never interrupt packet forwarding or encoding.
 */
public final class NettyTrace {
    private static final Logger LOGGER = LogManager.getLogger("offlimits");
    private static final boolean ENABLED = Boolean.getBoolean("offlimits.nettyTrace");
    private static final int HISTORY_LIMIT = 25;
    private static final String RAW_IN_HANDLER_NAME = "offlimits_netty_trace_raw_in";
    private static final String RAW_OUT_HANDLER_NAME = "offlimits_netty_trace_raw_out";
    private static final AttributeKey<Object> PROTOCOL_KEY = AttributeKey.valueOf("protocol");
    private static final Map<Object, TraceState> STATES =
        Collections.synchronizedMap(new WeakHashMap<Object, TraceState>());

    private NettyTrace() {
    }

    public static boolean isEnabled() {
        return ENABLED;
    }

    public static void install(Channel channel) {
        if (!ENABLED || channel == null || !channel.isOpen()) {
            return;
        }

        try {
            ChannelPipeline pipeline = channel.pipeline();
            if (pipeline.get(RAW_IN_HANDLER_NAME) == null) {
                String inboundTarget = null;
                for (String name : pipeline.names()) {
                    Object handler = pipeline.get(name);
                    if (handler != null && handler.getClass().getName().contains("ViaDecodeHandler")) {
                        inboundTarget = name;
                        break;
                    }
                }
                if (inboundTarget == null && pipeline.context("decoder") != null) {
                    inboundTarget = "decoder";
                }
                if (inboundTarget != null) {
                    pipeline.addBefore(inboundTarget, RAW_IN_HANDLER_NAME, new RawInboundObserver());
                }
            }

            if (pipeline.get(RAW_OUT_HANDLER_NAME) == null && pipeline.context("encoder") != null) {
                // Outbound events travel tail-to-head. Placing this before the
                // packet encoder observes the encoded ByteBuf before framing.
                pipeline.addBefore("encoder", RAW_OUT_HANDLER_NAME, new RawOutboundObserver());
            }
        } catch (Throwable ignored) {
            // Instrumentation is optional. Never let a pipeline race or missing
            // handler prevent the connection from becoming usable.
        }
    }

    public static void inbound(Object connection, Channel channel, Packet<?> packet) {
        try {
            record(connection, channel, "S2C", packet, PacketFlow.CLIENTBOUND);
        } catch (Throwable ignored) {
            // Packet tracing must never escape into Netty's packet dispatch.
        }
    }

    public static void outbound(Object connection, Channel channel, Packet<?> packet) {
        try {
            record(connection, channel, "C2S", packet, PacketFlow.SERVERBOUND);
        } catch (Throwable ignored) {
            // Packet tracing must never escape into Netty's packet dispatch.
        }
    }

    public static void exception(Object connection, Channel channel, Throwable throwable) {
        if (!ENABLED) {
            return;
        }

        try {
            boolean quietDecoder = containsQuietDecoderException(throwable);
            String reason = throwable == null
                ? "unknown"
                : throwable.getClass().getName() + ": " + throwable.getMessage();

            // Passing the throwable itself is intentional: Log4j writes the complete
            // exception chain and stack trace, unlike logging only its message.
            LOGGER.error("[NETTY TRACE] pipeline exception quietDecoder={} reason={}", quietDecoder, reason, throwable);
            dump(channel == null ? connection : channel, "exception");
        } catch (Throwable ignored) {
            // Exception reporting must not replace or mask the original failure.
        }
    }

    private static void record(
        Object connection,
        Channel channel,
        String direction,
        Packet<?> packet,
        PacketFlow packetFlow
    ) {
        if (!ENABLED || packet == null) {
            return;
        }

        String packetName = packet.getClass().getName();
        String event = direction
            + " state=" + protocolState(channel)
            + " id=" + packetId(channel, packetFlow, packet)
            + " packet=" + packetName
            + " bytes=?";

        synchronized (STATES) {
            TraceState trace = stateFor(channel == null ? connection : channel);
            trace.add(event);
            if ("S2C".equals(direction) && isTransitionPacket(packet.getClass().getSimpleName())) {
                dumpLocked(trace, "transition " + packet.getClass().getSimpleName());
            }
        }
    }

    private static void recordRaw(Channel channel, String direction, ByteBuf buffer) {
        if (!ENABLED || buffer == null || !buffer.isReadable()) {
            return;
        }

        // Work from a duplicate view. Absolute reads do not advance either
        // readerIndex or writerIndex on the live packet buffer.
        ByteBuf view = buffer.duplicate();
        int bytes = view.readableBytes();
        int id = readVarInt(view);
        String event = direction
            + " state=" + protocolState(channel)
            + " packet=raw#" + (id < 0 ? "?" : String.format("0x%02X", id))
            + " bytes=" + bytes;

        synchronized (STATES) {
            stateFor(channel).add(event);
        }
    }

    private static int readVarInt(ByteBuf buffer) {
        int result = 0;
        int shift = 0;
        int index = buffer.readerIndex();
        int limit = Math.min(buffer.readableBytes(), 5);
        for (int i = 0; i < limit; i++) {
            int value = buffer.getUnsignedByte(index + i);
            result |= (value & 0x7F) << shift;
            if ((value & 0x80) == 0) {
                return result;
            }
            shift += 7;
        }
        return -1;
    }

    private static boolean isTransitionPacket(String name) {
        return name.contains("JoinGame")
            || name.contains("Login")
            || name.contains("Respawn")
            || name.contains("Disconnect");
    }

    private static boolean containsQuietDecoderException(Throwable throwable) {
        Throwable current = throwable;
        int depth = 0;
        while (current != null && depth++ < 16) {
            if (current.getClass().getSimpleName().contains("QuietDecoderException")
                || String.valueOf(current.getMessage()).contains("QuietDecoderException")) {
                return true;
            }
            current = current.getCause();
        }
        return false;
    }

    private static String protocolState(Channel channel) {
        if (channel == null) {
            return "unavailable";
        }
        try {
            Object protocol = channel.attr(PROTOCOL_KEY).get();
            return protocol == null ? "unset" : protocol.toString();
        } catch (Throwable ignored) {
            return "unavailable";
        }
    }

    private static String packetId(Channel channel, PacketFlow flow, Packet<?> packet) {
        if (channel == null) {
            return "?";
        }
        try {
            Object protocol = channel.attr(PROTOCOL_KEY).get();
            if (protocol == null) {
                return "?";
            }
            for (Method method : protocol.getClass().getMethods()) {
                if (!"getPacketId".equals(method.getName()) || method.getParameterTypes().length != 2) {
                    continue;
                }
                Class<?>[] parameters = method.getParameterTypes();
                if (parameters[0].isAssignableFrom(flow.getClass())
                    && parameters[1].isAssignableFrom(packet.getClass())) {
                    Object id = method.invoke(protocol, flow, packet);
                    return id == null ? "?" : String.format("0x%02X", ((Number) id).intValue());
                }
            }
        } catch (Throwable ignored) {
            // ViaForge may expose a protocol wrapper without the vanilla registry API.
        }
        return "?";
    }

    private static TraceState stateFor(Object key) {
        TraceState state = STATES.get(key);
        if (state == null) {
            state = new TraceState();
            STATES.put(key, state);
        }
        return state;
    }

    private static void dump(Object key, String reason) {
        if (!ENABLED || key == null) {
            return;
        }
        synchronized (STATES) {
            TraceState trace = STATES.get(key);
            if (trace != null) {
                dumpLocked(trace, reason);
            }
        }
    }

    private static void dumpLocked(TraceState trace, String reason) {
        LOGGER.info("[NETTY TRACE] {}: last {} inbound/outbound events", reason, trace.events.size());
        for (String event : trace.events) {
            LOGGER.info("[NETTY TRACE] {}", event);
        }
    }

    private static final class TraceState {
        private final Deque<String> events = new ArrayDeque<String>(HISTORY_LIMIT);

        private void add(String event) {
            while (this.events.size() >= HISTORY_LIMIT) {
                this.events.removeFirst();
            }
            this.events.addLast(event);
        }
    }

    private static final class RawInboundObserver extends ChannelInboundHandlerAdapter {
        @Override
        public void channelRead(ChannelHandlerContext context, Object message) throws Exception {
            try {
                if (message instanceof ByteBuf) {
                    recordRaw(context.channel(), "S2C", (ByteBuf) message);
                }
            } catch (Throwable ignored) {
                // The original ByteBuf is always forwarded untouched.
            }
            context.fireChannelRead(message);
        }
    }

    private static final class RawOutboundObserver extends ChannelOutboundHandlerAdapter {
        @Override
        public void write(ChannelHandlerContext context, Object message, ChannelPromise promise) throws Exception {
            try {
                if (message instanceof ByteBuf) {
                    recordRaw(context.channel(), "C2S", (ByteBuf) message);
                }
            } catch (Throwable ignored) {
                // The original ByteBuf and promise are always forwarded untouched.
            }
            context.write(message, promise);
        }
    }
}
