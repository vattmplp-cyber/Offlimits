package com.blackgear.offlimits.core.forge.compat.network;

import io.netty.buffer.ByteBuf;
import io.netty.channel.Channel;
import io.netty.channel.ChannelHandlerContext;
import io.netty.channel.ChannelInboundHandlerAdapter;
import io.netty.channel.ChannelPipeline;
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
 * Opt-in packet history for diagnosing ViaForge/proxy decoder failures.
 * Enable with -Dofflimits.nettyTrace=true. Normal gameplay is silent.
 */
public final class NettyTrace {
    private static final Logger LOGGER = LogManager.getLogger("offlimits");
    private static final boolean ENABLED = Boolean.getBoolean("offlimits.nettyTrace");
    private static final String RAW_HANDLER_NAME = "offlimits_netty_trace_raw";
    private static final AttributeKey<Object> PROTOCOL_KEY =
        AttributeKey.valueOf("protocol");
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

        ChannelPipeline pipeline = channel.pipeline();
        if (pipeline.get(RAW_HANDLER_NAME) != null) {
            return;
        }

        // Prefer the boundary before ViaForge translates an inbound packet.
        // Fall back to vanilla's decoder when ViaForge is not installed.
        String target = null;
        for (String name : pipeline.names()) {
            Object handler = pipeline.get(name);
            if (handler != null && handler.getClass().getName().contains("ViaDecodeHandler")) {
                target = name;
                break;
            }
        }
        if (target == null && pipeline.context("decoder") != null) {
            target = "decoder";
        }

        if (target == null) {
            LOGGER.warn("[NETTY TRACE] cannot install raw packet observer; decoder handler not found pipeline={}", pipeline.names());
            return;
        }

        pipeline.addBefore(target, RAW_HANDLER_NAME, new RawPacketObserver());
        LOGGER.info("[NETTY TRACE] raw packet observer installed before={} pipeline={}", target, pipeline.names());
    }

    public static void inbound(Object connection, Channel channel, Packet<?> packet) {
        record(connection, channel, "IN", packet, PacketFlow.CLIENTBOUND);
    }

    public static void outbound(Object connection, Channel channel, Packet<?> packet) {
        record(connection, channel, "OUT", packet, PacketFlow.SERVERBOUND);
    }

    public static void exception(Object connection, Channel channel, Throwable throwable) {
        if (!ENABLED) {
            return;
        }

        String reason = throwable == null ? "unknown" : throwable.getClass().getName() + ": " + throwable.getMessage();
        LOGGER.error("[NETTY TRACE] connection exception={}", reason);
        dump(channel == null ? connection : channel, "exception");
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

        String packetName = packet.getClass().getSimpleName();
        String state = protocolState(channel);
        String packetId = packetId(channel, packetFlow, packet);
        String event = direction + " state=" + state + " id=" + packetId + " packet=" + packetName;
        boolean trigger = isTransitionPacket(packetName);

        synchronized (STATES) {
            TraceState trace = stateFor(channel == null ? connection : channel);
            trace.addPacket(event);
            if (trigger) {
                LOGGER.info("[NETTY TRACE] transition packet observed; recent packet history follows");
                dumpLocked(trace, "transition " + packetName);
                trace.packetsAfterTrigger = 15;
                trace.rawAfterTrigger = 15;
            } else if (trace.packetsAfterTrigger > 0) {
                LOGGER.info("[NETTY TRACE] {}", event);
                trace.packetsAfterTrigger--;
            }
        }
    }

    private static void recordRaw(Channel channel, ByteBuf buffer) {
        if (!ENABLED || buffer == null || !buffer.isReadable()) {
            return;
        }

        int id = readVarInt(buffer);
        String event = "RAW-IN state=" + protocolState(channel)
            + " id=" + (id < 0 ? "?" : String.format("0x%02X", id))
            + " bytes=" + buffer.readableBytes();

        synchronized (STATES) {
            TraceState trace = stateFor(channel);
            trace.addRaw(event);
            if (trace.rawAfterTrigger > 0) {
                LOGGER.info("[NETTY TRACE] {}", event);
                trace.rawAfterTrigger--;
            }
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
            || name.contains("Disconnect")
            || name.contains("ResourcePack");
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
            // A ViaForge protocol wrapper may not expose the vanilla registry API.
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

    private static void dump(Object connection, String reason) {
        if (!ENABLED) {
            return;
        }
        synchronized (STATES) {
            TraceState trace = STATES.get(connection);
            if (trace != null) {
                dumpLocked(trace, reason);
            }
        }
    }

    private static void dumpLocked(TraceState trace, String reason) {
        LOGGER.info("[NETTY TRACE] {}: last {} decoded packet events", reason, trace.packets.size());
        for (String event : trace.packets) {
            LOGGER.info("[NETTY TRACE] packet {}", event);
        }
        LOGGER.info("[NETTY TRACE] {}: last {} raw inbound frame IDs", reason, trace.rawFrames.size());
        for (String event : trace.rawFrames) {
            LOGGER.info("[NETTY TRACE] raw {}", event);
        }
    }

    private static final class TraceState {
        private final Deque<String> packets = new ArrayDeque<String>(15);
        private final Deque<String> rawFrames = new ArrayDeque<String>(15);
        private int packetsAfterTrigger;
        private int rawAfterTrigger;

        private void addPacket(String event) {
            while (this.packets.size() >= 15) {
                this.packets.removeFirst();
            }
            this.packets.addLast(event);
        }

        private void addRaw(String event) {
            while (this.rawFrames.size() >= 15) {
                this.rawFrames.removeFirst();
            }
            this.rawFrames.addLast(event);
        }
    }

    private static final class RawPacketObserver extends ChannelInboundHandlerAdapter {
        @Override
        public void channelRead(ChannelHandlerContext context, Object message) throws Exception {
            if (message instanceof ByteBuf) {
                recordRaw(context.channel(), (ByteBuf) message);
            }
            context.fireChannelRead(message);
        }
    }
}
