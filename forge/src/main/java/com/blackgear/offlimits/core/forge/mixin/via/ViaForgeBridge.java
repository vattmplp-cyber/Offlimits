package com.blackgear.offlimits.core.forge.mixin.via;

import com.blackgear.offlimits.Offlimits;
import com.viaversion.viabackwards.protocol.v1_17to1_16_4.Protocol1_17To1_16_4;
import com.viaversion.viaversion.api.connection.UserConnection;
import com.viaversion.viaversion.api.data.entity.EntityTracker;
import com.viaversion.viaversion.api.minecraft.BlockChangeRecord;
import com.viaversion.viaversion.api.minecraft.chunks.Chunk;
import com.viaversion.viaversion.api.minecraft.chunks.ChunkSection;
import com.viaversion.viaversion.api.minecraft.chunks.ChunkSectionLight;
import com.viaversion.viaversion.api.minecraft.chunks.DataPalette;
import com.viaversion.viaversion.api.minecraft.chunks.PaletteType;
import com.viaversion.viaversion.api.protocol.packet.PacketWrapper;
import com.viaversion.viaversion.api.type.Types;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicLong;
import java.util.concurrent.atomic.AtomicBoolean;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.core.SectionPos;
import net.minecraft.world.level.LightLayer;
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
    private static final AtomicLong WORLD_GENERATION = new AtomicLong();
    private static final AtomicBoolean EMBEDDIUM_FAILURE_LOGGED = new AtomicBoolean();
    private static final Map<Long, PendingExtraChunk> PENDING = new ConcurrentHashMap<Long, PendingExtraChunk>();
    private static boolean loggedFirstNegativeApply;

    private ViaForgeBridge() {
    }

    public static long generation() {
        return WORLD_GENERATION.get();
    }

    public static void resetWorld(String reason) {
        synchronized (LOCK) {
            long next = WORLD_GENERATION.incrementAndGet();
            PENDING.clear();
            loggedFirstNegativeApply = false;
            LOGGER.info("[VIA BRIDGE] world generation reset gen={} reason={}", next, reason);
        }
    }

    public static void captureChunk(Chunk chunk, EntityTracker tracker, int worldSectionHeight, int startSectionIndex) {
        if (chunk == null || tracker == null) {
            return;
        }

        final long generation = WORLD_GENERATION.get();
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

        long key = ChunkPos.asLong(chunk.getX(), chunk.getZ());
        synchronized (LOCK) {
            if (generation != WORLD_GENERATION.get()) {
                return;
            }
            PendingExtraChunk pending = PENDING.get(key);
            if (pending == null || pending.generation != generation) {
                pending = new PendingExtraChunk(generation);
                PENDING.put(key, pending);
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
                "[VIA BRIDGE] captured chunk={},{} gen={} minY={} totalSections={} extraSections={}",
                chunk.getX(),
                chunk.getZ(),
                generation,
                minY,
                worldSectionHeight,
                detail
            );
        }
    }

    public static void captureLight(PacketWrapper wrapper, int sourceBitIndex, byte[] bytes, boolean sky) {
        captureLight(wrapper, sourceBitIndex, bytes, sky, WORLD_GENERATION.get());
    }

    private static void captureLight(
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
        long generation = WORLD_GENERATION.get();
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
        long generation = WORLD_GENERATION.get();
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
        final long key = ChunkPos.asLong(chunkX, chunkZ);
        synchronized (LOCK) {
            if (generation != WORLD_GENERATION.get()) {
                return;
            }
            PendingExtraChunk pending = PENDING.get(key);
            if (pending == null || pending.generation != generation) {
                pending = new PendingExtraChunk(generation);
                PENDING.put(key, pending);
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

    public static void captureEmptyLight(PacketWrapper wrapper, long[] emptyMask, boolean sky) {
        if (emptyMask == null) {
            return;
        }
        long generation = WORLD_GENERATION.get();
        java.util.BitSet bits = java.util.BitSet.valueOf(emptyMask);
        for (int bit = bits.nextSetBit(0); bit >= 0; bit = bits.nextSetBit(bit + 1)) {
            captureLight(wrapper, bit, null, sky, generation);
        }
    }

    private static void appendOperation(int chunkX, int chunkZ, PendingOperation operation, long generation) {
        final long key = ChunkPos.asLong(chunkX, chunkZ);
        synchronized (LOCK) {
            if (generation != WORLD_GENERATION.get()) {
                return;
            }
            PendingExtraChunk pending = PENDING.get(key);
            if (pending == null || pending.generation != generation) {
                pending = new PendingExtraChunk(generation);
                PENDING.put(key, pending);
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
                    if (generation != WORLD_GENERATION.get()) {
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
            applyPendingChunk(chunk, generation);
        }
    }

    public static void applyPendingChunk(LevelChunk chunk) {
        applyPendingChunk(chunk, WORLD_GENERATION.get());
    }

    private static void applyPendingChunk(LevelChunk chunk, long generation) {
        if (chunk == null || generation != WORLD_GENERATION.get()) {
            return;
        }
        long key = chunk.getPos().toLong();
        PendingExtraChunk pending;
        synchronized (LOCK) {
            pending = PENDING.get(key);
            if (pending == null || pending.generation != generation) {
                if (pending != null) {
                    PENDING.remove(key, pending);
                }
                return;
            }
            PENDING.remove(key, pending);
        }

        try {
            for (SectionSnapshot snapshot : pending.sections.values()) {
                applySection(chunk, snapshot);
            }
            for (PendingOperation operation : pending.operations) {
                operation.apply(chunk);
            }
            for (LightSnapshot light : pending.lights) {
                applyLight(chunk, light);
            }
        } catch (Throwable throwable) {
            LOGGER.error("[VIA BRIDGE] apply failed for chunk {},{}", chunk.getPos().x, chunk.getPos().z, throwable);
        }
    }

    private static void applySection(LevelChunk chunk, SectionSnapshot snapshot) {
        int sectionIndex = snapshot.sectionY - Offlimits.INSTANCE.getMinSection();
        LevelChunkSection[] sections = chunk.getSections();
        if (sectionIndex < 0 || sectionIndex >= sections.length) {
            return;
        }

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
