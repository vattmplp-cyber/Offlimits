package com.blackgear.offlimits.core.forge.compat.via;

import com.blackgear.offlimits.Offlimits;
import com.viaversion.viabackwards.protocol.v1_17to1_16_4.Protocol1_17To1_16_4;
import com.viaversion.viaversion.api.connection.UserConnection;
import java.util.concurrent.atomic.AtomicLong;
import com.viaversion.viabackwards.protocol.v1_21_2to1_21.storage.PlayerStorage;
import com.viaversion.viaversion.exception.InformativeException;
import com.viaversion.viaversion.api.protocol.Protocol;
import com.viaversion.viaversion.api.data.entity.EntityTracker;
import com.viaversion.viaversion.api.minecraft.BlockChangeRecord;
import com.viaversion.viaversion.api.minecraft.chunks.Chunk;
import com.viaversion.viaversion.api.minecraft.chunks.ChunkSection;
import com.viaversion.viaversion.api.minecraft.chunks.ChunkSectionLight;
import com.viaversion.viaversion.api.minecraft.chunks.DataPalette;
import com.viaversion.viaversion.api.minecraft.chunks.PaletteType;
import com.viaversion.viaversion.api.protocol.packet.PacketWrapper;
import com.viaversion.viaversion.api.type.Types;
import com.viaversion.viaversion.api.protocol.packet.State;
import com.viaversion.viaversion.protocols.v1_21to1_21_2.packet.ServerboundPackets1_21_2;
import com.viaversion.viabackwards.protocol.v1_21_2to1_21.Protocol1_21_2To1_21;
import com.viaversion.viaforge.common.ViaForgeCommon;
import com.blackgear.offlimits.core.forge.mixin.via.ViaBridgeClientPacketListenerAccessor;
import com.blackgear.offlimits.core.forge.mixin.via.ViaBridgeConnectionAccessor;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.network.Connection;
import com.blackgear.offlimits.core.forge.mixin.via.ViaBridgeEntityAccessor;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.network.protocol.game.ClientboundPlayerPositionPacket;
import net.minecraft.network.protocol.game.ServerboundMovePlayerPacket;
import net.minecraft.network.protocol.Packet;
import io.netty.channel.Channel;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.Collections;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.ThreadFactory;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.WeakHashMap;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.core.SectionPos;
import net.minecraft.world.level.LightLayer;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.chunk.ChunkStatus;
import net.minecraft.world.level.chunk.DataLayer;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.LevelChunkSection;
import net.minecraft.world.level.lighting.LevelLightEngine;
import net.minecraft.world.level.block.state.BlockState;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

/**
 * Sidecar for data that ViaBackwards 5.8.0 removes while converting 1.17 chunks
 * and update packets to the 1.16.4 format. Network-thread entry points only
 * copy immutable data; all Minecraft world mutations happen on the client thread.
 */
public final class ViaForgeBridge {
    private static final Logger LOGGER = LogManager.getLogger("offlimits");
    private static final Object LOCK = new Object();
    private static final AtomicInteger NETTY_GENERATION = new AtomicInteger();
    private static final AtomicInteger RENDER_GENERATION = new AtomicInteger();
    private static final AtomicBoolean EMBEDDIUM_FAILURE_LOGGED = new AtomicBoolean();
    private static final AtomicBoolean PENDING_APPLY_SCHEDULED = new AtomicBoolean();
    private static final ConcurrentLinkedQueue<QueuedPendingApply> PENDING_APPLY_QUEUE =
        new ConcurrentLinkedQueue<QueuedPendingApply>();
    private static final Map<PendingChunkKey, QueuedPendingApply> QUEUED_PENDING_APPLIES =
        new ConcurrentHashMap<PendingChunkKey, QueuedPendingApply>();
    private static final ScheduledExecutorService PENDING_APPLY_SCHEDULER =
        Executors.newSingleThreadScheduledExecutor(new ThreadFactory() {
            @Override
            public Thread newThread(Runnable runnable) {
                Thread thread = new Thread(runnable, "Offlimits-ViaBridge-Apply");
                thread.setDaemon(true);
                return thread;
            }
        });
    private static final Map<PendingChunkKey, PendingExtraChunk> PENDING =
        new HashMap<PendingChunkKey, PendingExtraChunk>();
    private static final Map<Object, Long> TRANSITION_GENERATIONS =
        new IdentityHashMap<Object, Long>();
    private static boolean loggedFirstNegativeApply;

    private static final int PROTOCOL_1_21_2 = 768;
    private static final int MAX_MOVE_TRACE_LINES = 20;
    private static final long CUSTOM_TICK_END_MIN_INTERVAL_NANOS = 50_000_000L;

    // SAFE defaults: keep ViaBackwards' own PLAY-guarded 50 ms task and input emulation.
    private static final boolean CUSTOM_TICK_END =
        Boolean.parseBoolean(System.getProperty("offlimits.viaCustomTickEnd", "false"));
    private static final boolean CUSTOM_PLAYER_INPUT =
        Boolean.parseBoolean(System.getProperty("offlimits.viaCustomPlayerInput", "false"));
    private static final boolean CUSTOM_HORIZONTAL_COLLISION =
        Boolean.parseBoolean(System.getProperty("offlimits.viaCustomHorizCol", "true"));

    private static final Map<UserConnection, Integer> LAST_PLAYER_INPUT =
        Collections.synchronizedMap(new WeakHashMap<UserConnection, Integer>());
    private static final Map<UserConnection, Boolean> HORIZONTAL_COLLISION =
        Collections.synchronizedMap(new WeakHashMap<UserConnection, Boolean>());
    private static final Map<UserConnection, ConcurrentLinkedQueue<Boolean>> HORIZONTAL_COLLISION_PACKETS =
        Collections.synchronizedMap(new WeakHashMap<UserConnection, ConcurrentLinkedQueue<Boolean>>());
    private static final AtomicBoolean MOVEMENT_WORLD_READY = new AtomicBoolean(false);
    private static final AtomicBoolean MOVE_TRACE_ACTIVE = new AtomicBoolean(false);
    private static final AtomicInteger MOVE_TRACE_LINES = new AtomicInteger();
    private static final AtomicInteger MOVE_TRACE_TELEPORTS = new AtomicInteger();
    private static final AtomicInteger MOVE_TRACE_OUTGOING = new AtomicInteger();
    private static final AtomicInteger MOVE_TRACE_TICK_END_COUNT = new AtomicInteger();
    private static final AtomicBoolean MOVEMENT_FAILURE_LOGGED = new AtomicBoolean();
    private static final AtomicLong LAST_CUSTOM_TICK_END_NANOS = new AtomicLong();

    public static boolean customTickEndEnabled() {
        return CUSTOM_TICK_END;
    }

    public static boolean customPlayerInputEnabled() {
        return CUSTOM_PLAYER_INPUT;
    }

    public static boolean customHorizColEnabled() {
        return CUSTOM_HORIZONTAL_COLLISION;
    }

    public static UserConnection currentViaUserConnection() {
        try {
            ClientPacketListener listener = Minecraft.getInstance().getConnection();
            if (listener == null) {
                return null;
            }
            Connection connection = ((ViaBridgeClientPacketListenerAccessor) listener).offlimits$getConnection();
            return userConnection(connection);
        } catch (Throwable throwable) {
            logMovementFailure("could not resolve ViaForge connection", throwable);
            return null;
        }
    }

    private static UserConnection userConnection(Connection connection) {
        if (connection == null) {
            return null;
        }
        Channel channel = ((ViaBridgeConnectionAccessor) connection).offlimits$getChannel();
        return channel == null ? null : channel.attr(ViaForgeCommon.VF_VIA_USER).get();
    }

    private static boolean isModernProtocolTarget(UserConnection user) {
        if (user == null || !user.isActive()) {
            return false;
        }
        try {
            return user.getProtocolInfo() != null
                && user.getProtocolInfo().getServerProtocolVersion() >= PROTOCOL_1_21_2;
        } catch (Throwable throwable) {
            logMovementFailure("could not read ViaForge target protocol", throwable);
            return false;
        }
    }

    public static boolean isModernTarget(UserConnection user) {
        if (!isModernProtocolTarget(user)) {
            return false;
        }
        try {
            return user.getProtocolInfo().getClientState() == State.PLAY
                && user.getProtocolInfo().getServerState() == State.PLAY;
        } catch (Throwable throwable) {
            logMovementFailure("could not read ViaForge protocol state", throwable);
            return false;
        }
    }

    private static boolean hasClientEntityId(UserConnection user) {
        if (user == null) {
            return false;
        }
        try {
            EntityTracker tracker = user.getEntityTracker(Protocol1_21_2To1_21.class);
            return tracker != null && tracker.hasClientEntityId();
        } catch (Throwable throwable) {
            logMovementFailure("could not read ViaBackwards client entity tracker", throwable);
            return false;
        }
    }

    private static boolean isMovementBridgeReady(UserConnection user) {
        return MOVEMENT_WORLD_READY.get() && isModernTarget(user) && hasClientEntityId(user);
    }

    public static boolean shouldUseCustomPlayerInput(UserConnection user) {
        return CUSTOM_PLAYER_INPUT && isMovementBridgeReady(user);
    }

    public static boolean shouldUseCustomTickEnd(UserConnection user) {
        return CUSTOM_TICK_END && isMovementBridgeReady(user);
    }

    public static void onRenderWorldReady(String reason) {
        Minecraft minecraft = Minecraft.getInstance();
        if (!minecraft.isSameThread()) {
            logMovementFailure("world-ready callback ran off render thread (" + reason + ")", null);
            return;
        }
        boolean ready = minecraft.level != null && minecraft.player != null;
        MOVEMENT_WORLD_READY.set(ready);
        LOGGER.info("[VIA BRIDGE] world-ready={} level={} player={} reason={}",
            ready, minecraft.level != null, minecraft.player != null, reason);
    }

    private static void resetMovementTraceForWorld() {
        MOVEMENT_WORLD_READY.set(false);
        MOVE_TRACE_ACTIVE.set(true);
        MOVE_TRACE_LINES.set(0);
        MOVE_TRACE_TELEPORTS.set(0);
        MOVE_TRACE_OUTGOING.set(0);
        MOVE_TRACE_TICK_END_COUNT.set(0);
        MOVEMENT_FAILURE_LOGGED.set(false);
        LAST_CUSTOM_TICK_END_NANOS.set(0L);
        LAST_PLAYER_INPUT.clear();
        HORIZONTAL_COLLISION.clear();
        HORIZONTAL_COLLISION_PACKETS.clear();
        traceMove("flags: tickEnd=" + CUSTOM_TICK_END
            + " playerInput=" + CUSTOM_PLAYER_INPUT
            + " horizCol=" + CUSTOM_HORIZONTAL_COLLISION);
    }

    private static void traceMove(String message) {
        if (!MOVE_TRACE_ACTIVE.get()) {
            return;
        }
        int line = MOVE_TRACE_LINES.incrementAndGet();
        if (line <= MAX_MOVE_TRACE_LINES) {
            LOGGER.info("[MOVE TRACE] {}", message);
        }
    }

    private static String position(double x, double y, double z) {
        return "(" + x + "," + y + "," + z + ")";
    }

    private static int lastInputFlags(UserConnection user) {
        Integer value = user == null ? null : LAST_PLAYER_INPUT.get(user);
        return value == null ? -1 : value.intValue();
    }

    private static String protocolState(UserConnection user) {
        if (user == null || user.getProtocolInfo() == null) {
            return "unbound";
        }
        return user.getProtocolInfo().getClientState() + "/" + user.getProtocolInfo().getServerState();
    }

    private static void traceOutgoing(
        UserConnection user, String type, double x, double y, double z, int flags, int input, int tickEndCount
    ) {
        if (MOVE_TRACE_OUTGOING.incrementAndGet() > 10) {
            return;
        }
        String inputValue = input < 0 ? "n/a" : Integer.toString(input & 0xFF);
        traceMove("C2S " + type
            + " state=" + protocolState(user)
            + " pos=" + position(x, y, z)
            + " flags=" + (flags & 0xFF)
            + " input=" + inputValue
            + " tickEndCount=" + tickEndCount);
    }

    public static void traceServerTeleport(ClientboundPlayerPositionPacket packet) {
        if (packet == null || !MOVE_TRACE_ACTIVE.get() || MOVE_TRACE_TELEPORTS.incrementAndGet() > 5) {
            return;
        }
        try {
            Minecraft minecraft = Minecraft.getInstance();
            LocalPlayer player = minecraft.player;
            String before = player == null ? "(none)" : position(player.getX(), player.getY(), player.getZ());
            int flags = 0;
            for (Object relative : packet.getRelativeArguments()) {
                if (relative instanceof Enum<?>) {
                    flags |= 1 << ((Enum<?>) relative).ordinal();
                }
            }
            traceMove("S2C tp id=" + packet.getId()
                + " pos=" + position(packet.getX(), packet.getY(), packet.getZ())
                + " flags=" + flags
                + " relative=" + packet.getRelativeArguments()
                + " clientPosBefore=" + before);
        } catch (Throwable throwable) {
            logMovementFailure("could not trace inbound player teleport", throwable);
        }
    }

    private static ConcurrentLinkedQueue<Boolean> collisionQueue(UserConnection user, boolean create) {
        synchronized (HORIZONTAL_COLLISION_PACKETS) {
            ConcurrentLinkedQueue<Boolean> queue = HORIZONTAL_COLLISION_PACKETS.get(user);
            if (queue == null && create) {
                queue = new ConcurrentLinkedQueue<Boolean>();
                HORIZONTAL_COLLISION_PACKETS.put(user, queue);
            }
            return queue;
        }
    }

    /**
     * Capture the collision bit immediately before the real 1.16.5 movement
     * packet enters Connection.send(), preserving one FIFO snapshot per packet.
     */
    public static void traceClientPacket(Connection connection, Packet<?> packet) {
        if (!(packet instanceof ServerboundMovePlayerPacket)) {
            return;
        }
        try {
            UserConnection user = userConnection(connection);
            if (!isModernTarget(user)) {
                return;
            }

            LocalPlayer player = Minecraft.getInstance().player;
            double x = player == null ? 0.0D : player.getX();
            double y = player == null ? 0.0D : player.getY();
            double z = player == null ? 0.0D : player.getZ();
            boolean movementReady = isMovementBridgeReady(user);
            boolean collision = CUSTOM_HORIZONTAL_COLLISION && movementReady && player != null
                && ((ViaBridgeEntityAccessor) player).offlimits$isHorizontalCollision();

            // Do not enqueue a stale pre-world/transition snapshot for a later PLAY movement packet.
            if (CUSTOM_HORIZONTAL_COLLISION && movementReady) {
                HORIZONTAL_COLLISION.put(user, Boolean.valueOf(collision));
                ConcurrentLinkedQueue<Boolean> snapshots = collisionQueue(user, true);
                snapshots.add(Boolean.valueOf(collision));
                while (snapshots.size() > 64) {
                    snapshots.poll();
                }
            }

            ServerboundMovePlayerPacket movement = (ServerboundMovePlayerPacket) packet;
            if (player != null) {
                x = movement.getX(x);
                y = movement.getY(y);
                z = movement.getZ(z);
            }
            String packetType = packet.getClass().getSimpleName();
            if ("Pos".equals(packetType)) {
                packetType = "MOVE_PLAYER_POS";
            } else if ("PosRot".equals(packetType)) {
                packetType = "MOVE_PLAYER_POS_ROT";
            } else if ("Rot".equals(packetType)) {
                packetType = "MOVE_PLAYER_ROT";
            } else if ("StatusOnly".equals(packetType)) {
                packetType = "MOVE_PLAYER_STATUS_ONLY";
            }
            int flags = (movement.isOnGround() ? 1 : 0) | (collision ? 2 : 0);
            traceOutgoing(user, "move type=" + packetType, x, y, z, flags, lastInputFlags(user),
                MOVE_TRACE_TICK_END_COUNT.get());
        } catch (Throwable throwable) {
            logMovementFailure("could not inspect outgoing MOVE_PLAYER packet", throwable);
        }
    }

    /**
     * Send native-key PLAYER_INPUT immediately before LocalPlayer.sendPosition()
     * emits its movement packet. PacketWrapper.sendToServer uses ViaForge's
     * immediate client-side ChannelPipeline write, preserving call order with
     * Connection.send() on this same render thread.
     */
    public static void capturePlayerInput(final int flags, boolean horizontalCollision) {
        if (!CUSTOM_PLAYER_INPUT) {
            return;
        }
        Minecraft minecraft = Minecraft.getInstance();
        if (!minecraft.isSameThread()) {
            logMovementFailure("custom PLAYER_INPUT requested off the client thread", null);
            return;
        }
        final UserConnection user = currentViaUserConnection();
        if (!isMovementBridgeReady(user)) {
            return;
        }

        synchronized (LAST_PLAYER_INPUT) {
            Integer previous = LAST_PLAYER_INPUT.get(user);
            if (previous != null && previous.intValue() == flags) {
                return;
            }
            LAST_PLAYER_INPUT.put(user, Integer.valueOf(flags));
        }

        LocalPlayer player = minecraft.player;
        double x = player == null ? 0.0D : player.getX();
        double y = player == null ? 0.0D : player.getY();
        double z = player == null ? 0.0D : player.getZ();
        try {
            PacketWrapper packet = PacketWrapper.create(ServerboundPackets1_21_2.PLAYER_INPUT, user);
            packet.write(Types.BYTE, Byte.valueOf((byte) flags));
            packet.sendToServer(Protocol1_21_2To1_21.class);
            traceOutgoing(user, "PLAYER_INPUT", x, y, z, flags, flags, MOVE_TRACE_TICK_END_COUNT.get());
        } catch (Throwable throwable) {
            LAST_PLAYER_INPUT.remove(user);
            logMovementFailure("could not send custom PLAYER_INPUT", throwable);
        }
    }

    public static void traceViaPlayerInput(UserConnection user, PacketWrapper packet, PlayerStorage storage) {
        try {
            Byte value = packet.get(Types.BYTE, 0);
            int flags = value == null ? 0 : value.byteValue() & 0xFF;
            LAST_PLAYER_INPUT.put(user, Integer.valueOf(flags));
            traceOutgoing(user, "PLAYER_INPUT", storage.x(), storage.y(), storage.z(),
                flags, flags, MOVE_TRACE_TICK_END_COUNT.get());
        } catch (Throwable throwable) {
            logMovementFailure("could not trace ViaBackwards PLAYER_INPUT", throwable);
        }
    }

    public static void traceViaPlayerTickEnd(UserConnection user, PlayerStorage storage) {
        int count = MOVE_TRACE_TICK_END_COUNT.incrementAndGet();
        traceOutgoing(user, "CLIENT_TICK_END", storage.x(), storage.y(), storage.z(),
            0, lastInputFlags(user), count);
    }

    public static boolean horizontalCollision(UserConnection user) {
        if (!CUSTOM_HORIZONTAL_COLLISION || user == null) {
            return false;
        }
        ConcurrentLinkedQueue<Boolean> snapshots = collisionQueue(user, false);
        if (snapshots != null) {
            Boolean queued = snapshots.poll();
            if (queued != null) {
                return queued.booleanValue();
            }
        }
        Boolean value = HORIZONTAL_COLLISION.get(user);
        return value != null && value.booleanValue();
    }

    /**
     * Optional custom tick end runs from LocalPlayer.sendPosition() TAIL, after
     * the real movement packet has already been submitted on the same thread.
     * A monotonic 50 ms gate prevents client catch-up loops from flooding ticks.
     */
    public static void sendClientTickEnd() {
        if (!CUSTOM_TICK_END) {
            return;
        }
        Minecraft minecraft = Minecraft.getInstance();
        if (!minecraft.isSameThread()) {
            logMovementFailure("custom CLIENT_TICK_END requested off the client thread", null);
            return;
        }
        final UserConnection user = currentViaUserConnection();
        if (!isMovementBridgeReady(user)) {
            return;
        }

        long now = System.nanoTime();
        while (true) {
            long previous = LAST_CUSTOM_TICK_END_NANOS.get();
            if (previous != 0L && now - previous < CUSTOM_TICK_END_MIN_INTERVAL_NANOS) {
                return;
            }
            if (LAST_CUSTOM_TICK_END_NANOS.compareAndSet(previous, now)) {
                break;
            }
        }

        LocalPlayer player = minecraft.player;
        double x = player == null ? 0.0D : player.getX();
        double y = player == null ? 0.0D : player.getY();
        double z = player == null ? 0.0D : player.getZ();
        try {
            PacketWrapper packet = PacketWrapper.create(ServerboundPackets1_21_2.CLIENT_TICK_END, user);
            packet.sendToServer(Protocol1_21_2To1_21.class);
            int count = MOVE_TRACE_TICK_END_COUNT.incrementAndGet();
            traceOutgoing(user, "CLIENT_TICK_END", x, y, z, 0, lastInputFlags(user), count);
        } catch (Throwable throwable) {
            LAST_CUSTOM_TICK_END_NANOS.compareAndSet(now, 0L);
            logMovementFailure("could not send custom CLIENT_TICK_END", throwable);
        }
    }

    private static void logMovementFailure(String message, Throwable throwable) {
        String cause = throwable == null ? "unknown"
            : throwable.getClass().getSimpleName() + ": " + String.valueOf(throwable.getMessage());
        if (MOVE_TRACE_ACTIVE.get()) {
            traceMove("EXCEPTION " + message + " cause=" + cause);
        } else if (MOVEMENT_FAILURE_LOGGED.compareAndSet(false, true)) {
            LOGGER.error("[VIA MOVEMENT] " + message + " cause=" + cause, throwable);
        }
    }

    private ViaForgeBridge() {
    }

    /**
     * Generation captured while the translated login/respawn packet is first
     * dispatched from Netty. Packet identity pairs this pass with the later
     * render-thread re-dispatch performed by PacketUtils.
     */
    public static long generation() {
        return NETTY_GENERATION.get();
    }

    public static void onNettyWorldTransition(Object packet, String reason) {
        if (Minecraft.getInstance().isSameThread()) {
            LOGGER.error("[VIA BRIDGE] refused Netty transition on render thread reason={}", reason);
            return;
        }

        resetMovementTraceForWorld();

        long next = NETTY_GENERATION.incrementAndGet();
        synchronized (LOCK) {
            TRANSITION_GENERATIONS.put(packet, next);
            // A disconnected/replaced connection may never re-dispatch an old
            // packet to the render thread. Bound this identity table defensively.
            while (TRANSITION_GENERATIONS.size() > 32) {
                Iterator<Object> iterator = TRANSITION_GENERATIONS.keySet().iterator();
                if (!iterator.hasNext()) {
                    break;
                }
                iterator.next();
                iterator.remove();
            }
        }

        LOGGER.info(
            "[VIA BRIDGE] world generation stage=netty nettyGen={} renderGen={} reason={}",
            next,
            RENDER_GENERATION.get(),
            reason
        );
    }

    public static void onRenderWorldTransition(Object packet, String reason) {
        if (!Minecraft.getInstance().isSameThread()) {
            LOGGER.error("[VIA BRIDGE] refused render transition off render thread reason={}", reason);
            return;
        }

        long incremented = RENDER_GENERATION.incrementAndGet();
        Long pairedGeneration;
        long renderGeneration;
        int discarded;
        synchronized (LOCK) {
            pairedGeneration = TRANSITION_GENERATIONS.remove(packet);
            if (pairedGeneration == null) {
                LOGGER.warn(
                    "[VIA BRIDGE] render transition has no Netty packet pair nettyGen={} renderGen={} reason={}",
                    NETTY_GENERATION.get(),
                    incremented,
                    reason
                );
            } else if (pairedGeneration.longValue() != incremented) {
                LOGGER.warn(
                    "[VIA BRIDGE] Netty/Render transition mismatch nettyPacketGen={} nettyGenNow={} renderGen={} reason={}",
                    pairedGeneration,
                    NETTY_GENERATION.get(),
                    incremented,
                    reason
                );
            }

            // This counter is render-thread-owned and always advances exactly
            // once for each render-thread packet dispatch. Never roll it back
            // to compensate for a missing or extra Netty event.
            renderGeneration = incremented;
            discarded = discardPendingBefore(renderGeneration);
            loggedFirstNegativeApply = false;
        }

        LOGGER.info(
            "[VIA BRIDGE] world generation stage=render nettyGen={} renderGen={} paired={} discardedOlderChunks={} reason={}",
            NETTY_GENERATION.get(),
            renderGeneration,
            pairedGeneration != null,
            discarded,
            reason
        );
    }

    /**
     * Discard only entries from worlds which the render thread has passed.
     * The current generation is deliberately retained.
     */
    private static int discardPendingBefore(long generation) {
        int discarded = 0;
        Iterator<PendingChunkKey> iterator = PENDING.keySet().iterator();
        while (iterator.hasNext()) {
            if (iterator.next().generation < generation) {
                iterator.remove();
                discarded++;
            }
        }
        return discarded;
    }

    private static void discardPendingChunk(long generation, long chunkPos) {
        synchronized (LOCK) {
            PENDING.remove(new PendingChunkKey(generation, chunkPos));
        }
    }

    /**
     * Retry data captured ahead of the render-thread packet dispatch. This is
     * called at handler TAIL, after Login/Respawn has installed the new level.
     */
    public static void flushReadyPendingChunks() {
        Minecraft minecraft = Minecraft.getInstance();
        if (!minecraft.isSameThread() || minecraft.level == null || minecraft.level.getChunkSource() == null) {
            return;
        }

        final long renderGeneration = RENDER_GENERATION.get();
        final List<PendingChunkKey> ready = new ArrayList<PendingChunkKey>();
        synchronized (LOCK) {
            for (PendingChunkKey key : PENDING.keySet()) {
                if (key.generation == renderGeneration) {
                    ready.add(key);
                }
            }
        }

        for (PendingChunkKey key : ready) {
            enqueuePendingApply(key, -1);
        }
        if (!ready.isEmpty()) {
            LOGGER.info("[JOIN TRACE] queued {} deferred Via chunk restores", ready.size());
        }
    }

    /**
     * Enqueue sidecar restoration after a chunk packet has been decoded. The
     * expensive section and heightmap work is deliberately not done in the
     * LevelChunk packet-handler callback.
     */
    public static void queuePendingChunkApply(LevelChunk chunk, int sectionMask) {
        if (chunk == null) {
            return;
        }
        PendingChunkKey key = new PendingChunkKey(
            NETTY_GENERATION.get(),
            chunk.getPos().toLong()
        );
        enqueuePendingApply(key, sectionMask);
    }

    private static void enqueuePendingApply(PendingChunkKey key, int sectionMask) {
        synchronized (LOCK) {
            if (!PENDING.containsKey(key)) {
                return;
            }
        }

        QueuedPendingApply candidate = new QueuedPendingApply(key, sectionMask);
        QueuedPendingApply existing = QUEUED_PENDING_APPLIES.putIfAbsent(key, candidate);
        if (existing == null) {
            PENDING_APPLY_QUEUE.add(candidate);
        } else if (existing.sectionMask < 0 && sectionMask >= 0) {
            existing.sectionMask = sectionMask;
        }
        scheduleNextPendingApply();
    }

    /**
     * One chunk is applied per scheduled client-thread task. rebuildHeightmaps
     * scans the entire configured Y range for each restored chunk; applying all
     * ready chunks synchronously from handleLogin TAIL can stall the join screen.
     */
    private static void scheduleNextPendingApply() {
        if (PENDING_APPLY_QUEUE.isEmpty()
            || !PENDING_APPLY_SCHEDULED.compareAndSet(false, true)) {
            return;
        }

        try {
            PENDING_APPLY_SCHEDULER.schedule(new Runnable() {
                @Override
                public void run() {
                    try {
                        final Minecraft minecraft = Minecraft.getInstance();
                        minecraft.execute(new Runnable() {
                            @Override
                            public void run() {
                                processNextPendingApply(minecraft);
                            }
                        });
                    } catch (Throwable throwable) {
                        PENDING_APPLY_SCHEDULED.set(false);
                        LOGGER.error("[VIA BRIDGE] could not schedule deferred chunk apply", throwable);
                        scheduleNextPendingApply();
                    }
                }
            }, 25L, TimeUnit.MILLISECONDS);
        } catch (Throwable throwable) {
            PENDING_APPLY_SCHEDULED.set(false);
            LOGGER.error("[VIA BRIDGE] could not start deferred chunk scheduler", throwable);
        }
    }

    private static void processNextPendingApply(Minecraft minecraft) {
        try {
            QueuedPendingApply queued = PENDING_APPLY_QUEUE.poll();
            if (queued == null) {
                return;
            }
            QUEUED_PENDING_APPLIES.remove(queued.key, queued);

            long renderGeneration = RENDER_GENERATION.get();
            if (queued.key.generation < renderGeneration) {
                discardPendingChunk(queued.key.generation, queued.key.chunkPos);
                return;
            }
            if (queued.key.generation != renderGeneration
                || minecraft.level == null
                || minecraft.level.getChunkSource() == null) {
                return;
            }

            ChunkPos pos = new ChunkPos(queued.key.chunkPos);
            LevelChunk chunk = minecraft.level.getChunkSource().getChunk(
                pos.x,
                pos.z,
                ChunkStatus.FULL,
                false
            );
            if (chunk != null) {
                applyPendingChunkNow(chunk, queued.key.generation, queued.sectionMask);
            }
        } catch (Throwable throwable) {
            LOGGER.error("[VIA BRIDGE] deferred chunk apply failed", throwable);
        } finally {
            PENDING_APPLY_SCHEDULED.set(false);
            scheduleNextPendingApply();
        }
    }

    public static void captureChunk(Chunk chunk, EntityTracker tracker, int worldSectionHeight, int startSectionIndex) {
        if (chunk == null || tracker == null) {
            return;
        }

        final long generation = NETTY_GENERATION.get();
        final int minY = tracker.currentMinY();
        final int minSectionY = minY >> 4;
        final ChunkSection[] sections = chunk.getSections();
        final List<SectionSnapshot> snapshots = new ArrayList<SectionSnapshot>();
        final List<LightSnapshot> lights = new ArrayList<LightSnapshot>();

        for (int index = 0; index < sections.length; index++) {
            int sectionY = minSectionY + index;
            if (sectionY >= 0 && sectionY < 16) {
                continue;
            }

            ChunkSection source = sections[index];
            if (source == null) {
                continue;
            }

            DataPalette palette = source.palette(PaletteType.BLOCKS);
            if (palette == null) {
                continue;
            }

            int[] states = new int[4096];
            for (int y = 0; y < 16; y++) {
                for (int z = 0; z < 16; z++) {
                    for (int x = 0; x < 16; x++) {
                        int modernId = palette.idAt(x, y, z);
                        int legacyId = mapBlockState(modernId);
                        states[(y << 8) | (z << 4) | x] = legacyId;
                    }
                }
            }

            snapshots.add(new SectionSnapshot(sectionY, states, source.getNonAirBlocksCount()));

            ChunkSectionLight sectionLight = source.getLight();
            if (sectionLight != null) {
                if (sectionLight.hasSkyLight()) {
                    byte[] sky = sectionLight.getSkyLight();
                    if (sky != null) {
                        lights.add(new LightSnapshot(sectionY, true, sky.clone(), false));
                    }
                }
                if (sectionLight.hasBlockLight()) {
                    byte[] block = sectionLight.getBlockLight();
                    if (block != null) {
                        lights.add(new LightSnapshot(sectionY, false, block.clone(), false));
                    }
                }
            }
        }

        long chunkPos = ChunkPos.asLong(chunk.getX(), chunk.getZ());
        PendingChunkKey pendingKey = new PendingChunkKey(generation, chunkPos);
        synchronized (LOCK) {
            PendingExtraChunk pending = PENDING.get(pendingKey);
            if (pending == null) {
                pending = new PendingExtraChunk(generation);
                PENDING.put(pendingKey, pending);
            }
            if (chunk.isFullChunk()) {
                // A new full chunk supersedes any queued partial data for this
                // coordinate. Updates received after this packet will be merged
                // back in before the client-thread chunk application.
                pending.sections.clear();
                pending.operations.clear();
                pending.lights.clear();
            }
            for (SectionSnapshot snapshot : snapshots) {
                pending.sections.put(snapshot.sectionY, snapshot);
            }
            pending.lights.addAll(lights);
        }

        if (chunk.getX() >= -4 && chunk.getX() <= -2 && chunk.getZ() >= 1 && chunk.getZ() <= 3) {
            List<String> detail = new ArrayList<String>();
            for (SectionSnapshot snapshot : snapshots) {
                detail.add(snapshot.sectionY + ":" + snapshot.nonEmptyBlocks);
            }
            LOGGER.info(
                "[VIA BRIDGE] captured chunk={},{} nettyGen={} renderGen={} minY={} totalSections={} extraSections={}",
                chunk.getX(),
                chunk.getZ(),
                generation,
                RENDER_GENERATION.get(),
                minY,
                worldSectionHeight,
                detail
            );
        }
    }

    public static void captureLight(PacketWrapper wrapper, int sourceBitIndex, byte[] bytes, boolean sky) {
        captureLight(wrapper, sourceBitIndex, bytes, sky, NETTY_GENERATION.get());
    }

    public static void captureLight(
        PacketWrapper wrapper,
        int sourceBitIndex,
        byte[] bytes,
        boolean sky,
        long generation
    ) {
        if (wrapper == null) {
            return;
        }
        try {
            UserConnection user = wrapper.user();
            EntityTracker tracker = user == null ? null : user.getEntityTracker(Protocol1_17To1_16_4.class);
            if (tracker == null) {
                return;
            }
            int minLightSection = (tracker.currentMinY() >> 4) - 1;
            int sectionY = minLightSection + sourceBitIndex;
            if (sectionY >= -1 && sectionY <= 16) {
                return;
            }
            if (sectionY < Offlimits.LIGHT.getMinLightSection()
                || sectionY >= Offlimits.LIGHT.getMaxLightSection()) {
                return;
            }
            int chunkX = wrapper.get(Types.VAR_INT, 0);
            int chunkZ = wrapper.get(Types.VAR_INT, 1);
            boolean trustEdges = wrapper.get(Types.BOOLEAN, 0);
            appendLight(chunkX, chunkZ, sectionY, sky, bytes, trustEdges, generation);
        } catch (Throwable throwable) {
            LOGGER.error("[VIA BRIDGE] light capture failed", throwable);
        }
    }

    public static void captureBlockUpdate(int x, int y, int z, int modernBlockStateId) {
        long generation = NETTY_GENERATION.get();
        if (y < Offlimits.INSTANCE.getMinBuildHeight() || y >= Offlimits.INSTANCE.getMaxBuildHeight()) {
            return;
        }
        int stateId = mapBlockState(modernBlockStateId);
        appendOperation(x >> 4, z >> 4, new BlockSnapshot(x, y, z, stateId), generation);
    }

    public static void captureSectionBlockUpdates(PacketWrapper wrapper, long packedSectionPosition, BlockChangeRecord[] changes) {
        if (wrapper == null || changes == null) {
            return;
        }
        long generation = NETTY_GENERATION.get();
        int sectionY = (int) (packedSectionPosition << 44 >> 44);
        int chunkX = (int) (packedSectionPosition >> 42);
        int chunkZ = (int) (packedSectionPosition << 22 >> 42);
        for (BlockChangeRecord change : changes) {
            int x = (chunkX << 4) + (change.getSectionX() & 15);
            int y = (sectionY << 4) + (change.getSectionY() & 15);
            int z = (chunkZ << 4) + (change.getSectionZ() & 15);
            if (y >= Offlimits.INSTANCE.getMinBuildHeight() && y < Offlimits.INSTANCE.getMaxBuildHeight()) {
                appendOperation(chunkX, chunkZ, new BlockSnapshot(x, y, z, mapBlockState(change.getBlockId())), generation);
            }
        }
    }

    private static int mapBlockState(int modernId) {
        try {
            int mapped = Protocol1_17To1_16_4.MAPPINGS.getNewBlockStateId(modernId);
            return mapped < 0 ? 0 : mapped;
        } catch (Throwable ignored) {
            return 0;
        }
    }

    private static void appendLight(int chunkX, int chunkZ, int sectionY, boolean sky, byte[] bytes, boolean trustEdges, long generation) {
        final long chunkPos = ChunkPos.asLong(chunkX, chunkZ);
        final PendingChunkKey pendingKey = new PendingChunkKey(generation, chunkPos);
        synchronized (LOCK) {
            PendingExtraChunk pending = PENDING.get(pendingKey);
            if (pending == null) {
                pending = new PendingExtraChunk(generation);
                PENDING.put(pendingKey, pending);
            }
            pending.lights.add(new LightSnapshot(
                sectionY,
                sky,
                bytes == null ? null : bytes.clone(),
                trustEdges
            ));
        }
        scheduleFlush(chunkX, chunkZ, generation);
    }

    public static void captureEmptyLight(PacketWrapper wrapper, long[] emptyMask, boolean sky, long generation) {
        if (emptyMask == null) {
            return;
        }
        java.util.BitSet bits = java.util.BitSet.valueOf(emptyMask);
        for (int bit = bits.nextSetBit(0); bit >= 0; bit = bits.nextSetBit(bit + 1)) {
            captureLight(wrapper, bit, null, sky, generation);
        }
    }

    private static void appendOperation(int chunkX, int chunkZ, PendingOperation operation, long generation) {
        final long chunkPos = ChunkPos.asLong(chunkX, chunkZ);
        final PendingChunkKey pendingKey = new PendingChunkKey(generation, chunkPos);
        synchronized (LOCK) {
            PendingExtraChunk pending = PENDING.get(pendingKey);
            if (pending == null) {
                pending = new PendingExtraChunk(generation);
                PENDING.put(pendingKey, pending);
            }
            pending.operations.add(operation);
        }
        scheduleFlush(chunkX, chunkZ, generation);
    }

    private static void scheduleFlush(final int chunkX, final int chunkZ, final long generation) {
        try {
            Minecraft.getInstance().execute(new Runnable() {
                @Override
                public void run() {
                    long renderGeneration = RENDER_GENERATION.get();
                    if (generation < renderGeneration) {
                        discardPendingChunk(generation, ChunkPos.asLong(chunkX, chunkZ));
                        return;
                    }
                    if (generation > renderGeneration) {
                        LOGGER.debug(
                            "[VIA BRIDGE] deferred queued update chunk={},{} nettyGen={} renderGen={}",
                            chunkX,
                            chunkZ,
                            generation,
                            renderGeneration
                        );
                        return;
                    }
                    flushIfLoaded(chunkX, chunkZ, generation);
                }
            });
        } catch (Throwable throwable) {
            LOGGER.error("[VIA BRIDGE] could not schedule client update", throwable);
        }
    }

    private static void flushIfLoaded(int chunkX, int chunkZ, long generation) {
        Minecraft minecraft = Minecraft.getInstance();
        if (minecraft.level == null || minecraft.level.getChunkSource() == null) {
            return;
        }
        LevelChunk chunk = minecraft.level.getChunkSource().getChunk(chunkX, chunkZ, ChunkStatus.FULL, false);
        if (chunk != null) {
            enqueuePendingApply(
                new PendingChunkKey(generation, ChunkPos.asLong(chunkX, chunkZ)),
                -1
            );
        }
    }

    public static void applyPendingChunk(LevelChunk chunk) {
        if (chunk != null) {
            enqueuePendingApply(
                new PendingChunkKey(RENDER_GENERATION.get(), chunk.getPos().toLong()),
                -1
            );
        }
    }

    public static void applyPendingChunk(LevelChunk chunk, int sectionMask) {
        queuePendingChunkApply(chunk, sectionMask);
    }

    private static void applyPendingChunkNow(LevelChunk chunk, long generation, int sectionMask) {
        if (chunk == null) {
            return;
        }

        long renderGeneration = RENDER_GENERATION.get();
        long chunkPos = chunk.getPos().toLong();
        if (generation < renderGeneration) {
            discardPendingChunk(generation, chunkPos);
            return;
        }
        if (generation > renderGeneration) {
            LOGGER.warn(
                "[VIA BRIDGE] chunk apply waiting for render transition chunk={},{} nettyGen={} renderGen={}",
                chunk.getPos().x,
                chunk.getPos().z,
                generation,
                renderGeneration
            );
            return;
        }

        PendingChunkKey pendingKey = new PendingChunkKey(generation, chunkPos);
        PendingExtraChunk pending;
        synchronized (LOCK) {
            pending = PENDING.get(pendingKey);
            if (pending == null) {
                return;
            }
            PENDING.remove(pendingKey);
        }

        List<Integer> restoredSections = new ArrayList<Integer>();
        try {
            for (SectionSnapshot snapshot : pending.sections.values()) {
                applySection(chunk, snapshot);
                restoredSections.add(snapshot.sectionY);
            }
            for (PendingOperation operation : pending.operations) {
                operation.apply(chunk);
            }

            if (!restoredSections.isEmpty()) {
                // Replace the packet's legacy-window heightmap values with freshly
                // computed maps spanning the complete expanded build-height range.
                rebuildHeightmaps(chunk);
            }

            if (sectionMask == 0 && !restoredSections.isEmpty()) {
                LOGGER.info(
                    "[VIA BRIDGE] restored negative-only chunk={},{} packetMask=0x0 nettyGen={} renderGen={} sections={} heightmapsPrimed=true",
                    chunk.getPos().x,
                    chunk.getPos().z,
                    generation,
                    renderGeneration,
                    restoredSections
                );
            }
        } catch (Throwable throwable) {
            LOGGER.error("[VIA BRIDGE] apply failed for chunk {},{}", chunk.getPos().x, chunk.getPos().z, throwable);
        }

        try {
            for (LightSnapshot light : pending.lights) {
                applyLight(chunk, light);
            }
        } catch (Throwable throwable) {
            LOGGER.error("[VIA BRIDGE] light apply failed for chunk {},{}", chunk.getPos().x, chunk.getPos().z, throwable);
        }
    }

    private static void rebuildHeightmaps(LevelChunk chunk) {
        Heightmap.Types[] types = new Heightmap.Types[] {
            Heightmap.Types.MOTION_BLOCKING,
            Heightmap.Types.MOTION_BLOCKING_NO_LEAVES,
            Heightmap.Types.OCEAN_FLOOR,
            Heightmap.Types.WORLD_SURFACE
        };

        Map<Heightmap.Types, Heightmap> rebuilt = new EnumMap<Heightmap.Types, Heightmap>(Heightmap.Types.class);
        for (Heightmap.Types type : types) {
            rebuilt.put(type, new Heightmap(chunk, type));
        }

        BlockPos.MutableBlockPos position = new BlockPos.MutableBlockPos();
        int minY = Offlimits.INSTANCE.getMinBuildHeight();
        int maxY = Offlimits.INSTANCE.getMaxBuildHeight();
        int minBlockX = chunk.getPos().getMinBlockX();
        int minBlockZ = chunk.getPos().getMinBlockZ();

        // A newly constructed map starts at minBuildHeight. Scan bottom-up so
        // every matching block raises the column to its actual highest surface.
        for (int x = 0; x < 16; x++) {
            for (int z = 0; z < 16; z++) {
                for (int y = minY; y < maxY; y++) {
                    position.set(minBlockX + x, y, minBlockZ + z);
                    BlockState state = chunk.getBlockState(position);
                    for (Heightmap map : rebuilt.values()) {
                        map.update(x, y, z, state);
                    }
                }
            }
        }

        for (Map.Entry<Heightmap.Types, Heightmap> entry : rebuilt.entrySet()) {
            chunk.setHeightmap(entry.getKey(), entry.getValue().getRawData());
        }
    }

    private static void applySection(LevelChunk chunk, SectionSnapshot snapshot) {
        int sectionIndex = snapshot.sectionY - Offlimits.INSTANCE.getMinSection();
        LevelChunkSection[] sections = chunk.getSections();
        if (sectionIndex < 0 || sectionIndex >= sections.length) {
            return;
        }

        LevelChunkSection previousSection = sections[sectionIndex];
        boolean wasEmpty = previousSection == null || LevelChunkSection.isEmpty(previousSection);
        LevelChunkSection section = new LevelChunkSection(snapshot.sectionY << 4);
        for (int index = 0; index < snapshot.states.length; index++) {
            int x = index & 15;
            int z = (index >> 4) & 15;
            int y = (index >> 8) & 15;
            int stateId = snapshot.states[index];
            BlockState state = Block.stateById(stateId);
            if (state == null) {
                state = Blocks.AIR.defaultBlockState();
            }
            section.setBlockState(x, y, z, state);
        }
        section.recalcBlockCounts();
        sections[sectionIndex] = section;
        if (wasEmpty != section.isEmpty()) {
            chunk.getLightEngine().updateSectionStatus(
                SectionPos.of(chunk.getPos(), snapshot.sectionY),
                section.isEmpty()
            );
        }
        markSectionDirty(chunk.getPos().x, snapshot.sectionY, chunk.getPos().z);

        if (snapshot.sectionY < 0 && !loggedFirstNegativeApply) {
            loggedFirstNegativeApply = true;
            LOGGER.info(
                "[VIA BRIDGE] applied chunk={},{} sectionY={} arrayIdx={} nonEmpty={}",
                chunk.getPos().x,
                chunk.getPos().z,
                snapshot.sectionY,
                sectionIndex,
                snapshot.nonEmptyBlocks
            );
        }
    }

    private static void applyLight(LevelChunk chunk, LightSnapshot snapshot) {
        int sectionY = snapshot.sectionY;
        if (sectionY < Offlimits.LIGHT.getMinLightSection()
            || sectionY >= Offlimits.LIGHT.getMaxLightSection()) {
            return;
        }
        LevelLightEngine lightEngine = chunk.getLightEngine();
        DataLayer data = snapshot.bytes == null ? new DataLayer() : new DataLayer(snapshot.bytes.clone());
        lightEngine.queueSectionData(
            snapshot.sky ? LightLayer.SKY : LightLayer.BLOCK,
            SectionPos.of(chunk.getPos(), sectionY),
            data,
            snapshot.trustEdges
        );
        markSectionDirty(chunk.getPos().x, sectionY, chunk.getPos().z);
    }

    private static void markSectionDirty(int chunkX, int sectionY, int chunkZ) {
        Minecraft minecraft = Minecraft.getInstance();
        if (minecraft.levelRenderer != null) {
            minecraft.levelRenderer.setSectionDirty(chunkX, sectionY, chunkZ);
        }

        // Embeddium 0.3.18 keeps its own section render graph. Use its verified
        // public scheduling API without making it a hard runtime dependency.
        try {
            Class<?> rendererClass = Class.forName("me.jellysquid.mods.sodium.client.render.SodiumWorldRenderer");
            Object renderer = rendererClass.getMethod("getInstance").invoke(null);
            Method schedule = rendererClass.getMethod(
                "scheduleRebuildForChunk",
                Integer.TYPE,
                Integer.TYPE,
                Integer.TYPE,
                Boolean.TYPE
            );
            schedule.invoke(renderer, chunkX, sectionY, chunkZ, Boolean.TRUE);
        } catch (ClassNotFoundException ignored) {
            // Vanilla renderer only.
        } catch (Throwable throwable) {
            if (EMBEDDIUM_FAILURE_LOGGED.compareAndSet(false, true)) {
                LOGGER.error("[VIA BRIDGE] Embeddium section rebuild failed", throwable);
            }
        }
    }

    private static final class QueuedPendingApply {
        private final PendingChunkKey key;
        private volatile int sectionMask;

        private QueuedPendingApply(PendingChunkKey key, int sectionMask) {
            this.key = key;
            this.sectionMask = sectionMask;
        }
    }

    private static final class PendingChunkKey {
        private final long generation;
        private final long chunkPos;

        private PendingChunkKey(long generation, long chunkPos) {
            this.generation = generation;
            this.chunkPos = chunkPos;
        }

        @Override
        public int hashCode() {
            int result = (int) (this.generation ^ (this.generation >>> 32));
            result = 31 * result + (int) (this.chunkPos ^ (this.chunkPos >>> 32));
            return result;
        }

        @Override
        public boolean equals(Object other) {
            if (this == other) {
                return true;
            }
            if (!(other instanceof PendingChunkKey)) {
                return false;
            }
            PendingChunkKey that = (PendingChunkKey) other;
            return this.generation == that.generation && this.chunkPos == that.chunkPos;
        }
    }

    private interface PendingOperation {
        void apply(LevelChunk chunk);
    }

    private static final class PendingExtraChunk {
        private final long generation;
        private final Map<Integer, SectionSnapshot> sections = new ConcurrentHashMap<Integer, SectionSnapshot>();
        private final List<PendingOperation> operations = Collections.synchronizedList(new ArrayList<PendingOperation>());
        private final List<LightSnapshot> lights = Collections.synchronizedList(new ArrayList<LightSnapshot>());

        private PendingExtraChunk(long generation) {
            this.generation = generation;
        }
    }

    private static final class SectionSnapshot {
        private final int sectionY;
        private final int[] states;
        private final int nonEmptyBlocks;

        private SectionSnapshot(int sectionY, int[] states, int nonEmptyBlocks) {
            this.sectionY = sectionY;
            this.states = states;
            this.nonEmptyBlocks = nonEmptyBlocks;
        }
    }

    private static final class LightSnapshot {
        private final int sectionY;
        private final boolean sky;
        private final byte[] bytes;
        private final boolean trustEdges;

        private LightSnapshot(int sectionY, boolean sky, byte[] bytes, boolean trustEdges) {
            this.sectionY = sectionY;
            this.sky = sky;
            this.bytes = bytes;
            this.trustEdges = trustEdges;
        }
    }

    private static final class BlockSnapshot implements PendingOperation {
        private final int x;
        private final int y;
        private final int z;
        private final int stateId;

        private BlockSnapshot(int x, int y, int z, int stateId) {
            this.x = x;
            this.y = y;
            this.z = z;
            this.stateId = stateId;
        }

        @Override
        public void apply(LevelChunk chunk) {
            BlockState state = Block.stateById(this.stateId);
            if (state == null) {
                state = Blocks.AIR.defaultBlockState();
            }
            BlockPos pos = new BlockPos(this.x, this.y, this.z);
            chunk.setBlockState(pos, state, false);
            markSectionDirty(this.x >> 4, this.y >> 4, this.z >> 4);
        }
    }
}
