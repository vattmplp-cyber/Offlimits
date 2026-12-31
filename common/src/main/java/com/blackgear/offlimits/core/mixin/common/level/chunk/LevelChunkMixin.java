package com.blackgear.offlimits.core.mixin.common.level.chunk;

import com.blackgear.offlimits.Offlimits;
import java.util.HashSet;
import java.util.Map;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.util.BitStorage;
import net.minecraft.util.Mth;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.ChunkBiomeContainer;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.ChunkAccess;
import it.unimi.dsi.fastutil.shorts.ShortList;
import net.minecraft.world.level.chunk.LevelChunkSection;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.chunk.ProtoChunk;
import net.minecraft.world.level.material.FluidState;
import net.minecraft.world.level.material.Fluids;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Overwrite;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Constant;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyArg;
import org.spongepowered.asm.mixin.injection.ModifyConstant;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(LevelChunk.class)
public abstract class LevelChunkMixin {
    @Shadow @Final private Level level;
    @Shadow @Final private LevelChunkSection[] sections;
    @Shadow @Final private Map<BlockPos, BlockEntity> blockEntities;
    @Shadow @Final private Map<Heightmap.Types, Heightmap> heightmaps;
    @Shadow private ChunkBiomeContainer biomes;
    @Shadow private boolean unsaved;

    @ModifyConstant(
        method = "<init>(Lnet/minecraft/world/level/Level;Lnet/minecraft/world/level/ChunkPos;Lnet/minecraft/world/level/chunk/ChunkBiomeContainer;Lnet/minecraft/world/level/chunk/UpgradeData;Lnet/minecraft/world/level/TickList;Lnet/minecraft/world/level/TickList;J[Lnet/minecraft/world/level/chunk/LevelChunkSection;Ljava/util/function/Consumer;)V",
        constant = @Constant(intValue = 16),
        expect = 3
    )
    private int offlimits$init(int original) {
        return Offlimits.INSTANCE.getSectionsCount();
    }

    @ModifyConstant(
        method = {"getBlockState", "getFluidState", "setBlockState"},
        constant = @Constant(intValue = 0, ordinal = 0),
        require = 0
    )
    private int offlimits$minimumY(int original) {
        return Offlimits.INSTANCE.getMinBuildHeight();
    }

    @ModifyConstant(
        method = {"getBlockState", "getFluidState", "setBlockState"},
        constant = @Constant(intValue = 256, ordinal = 0),
        require = 0
    )
    private int offlimits$maximumY(int original) {
        return Offlimits.INSTANCE.getMaxBuildHeight();
    }

    /**
     * The 1.16.x wire mask is in absolute world section coordinates: bit 0 is
     * section Y=0, bit 4 is section Y=4 (blocks 64..79). This chunk's sections
     * array is instead indexed relative to minSection. Translate only the
     * destination slot; never shift the packet bit index or the section bottom.
     *
     * @author Offlimits
     * @reason Map the vanilla 0..15 packet section coordinates into the expanded chunk array.
     */
    @Overwrite
    public void replaceWithPacketData(ChunkBiomeContainer packetBiomes, FriendlyByteBuf buffer, CompoundTag tag, int sectionMask) {
        boolean complete = packetBiomes != null;

        // A full packet invalidates every block entity in the chunk. A partial
        // packet invalidates only block entities in sections represented by
        // the absolute section-Y packet mask.
        for (BlockPos blockEntityPos : new HashSet<>(this.blockEntities.keySet())) {
            int packetSectionY = blockEntityPos.getY() >> 4;
            boolean included = packetSectionY >= 0 && packetSectionY < Integer.SIZE
                && (sectionMask & (1 << packetSectionY)) != 0;
            if (complete || included) {
                this.level.removeBlockEntity(blockEntityPos);
            }
        }

        for (int sectionIndex = 0; sectionIndex < this.sections.length; sectionIndex++) {
            int sectionY = Offlimits.INSTANCE.getSectionYFromSectionIndex(sectionIndex);
            boolean included = sectionY >= 0 && sectionY < Integer.SIZE
                && (sectionMask & (1 << sectionY)) != 0;
            LevelChunkSection section = this.sections[sectionIndex];

            if (!included) {
                if (complete && section != LevelChunk.EMPTY_SECTION) {
                    this.sections[sectionIndex] = LevelChunk.EMPTY_SECTION;
                }
                continue;
            }

            if (section == null || section == LevelChunk.EMPTY_SECTION) {
                // LevelChunkSection stores an absolute block-space bottom Y.
                section = new LevelChunkSection(sectionY << 4);
                this.sections[sectionIndex] = section;
            }
            section.read(buffer);
        }

        if (packetBiomes != null) {
            this.biomes = packetBiomes;
        }

        for (Heightmap.Types type : Heightmap.Types.values()) {
            String key = type.getSerializationKey();
            if (tag.contains(key, 12)) {
                ((LevelChunk) (Object) this).setHeightmap(type, this.offlimits$rebasePacketHeightmap(tag.getLongArray(key)));
            }
        }

        for (BlockEntity blockEntity : this.blockEntities.values()) {
            blockEntity.clearCache();
        }
    }

    @Unique
    private long[] offlimits$rebasePacketHeightmap(long[] packetData) {
        // Vanilla 1.16 heightmaps are encoded relative to Y=0. This chunk's
        // Heightmap stores a height relative to minBuildHeight, so decode the
        // wire data and re-encode each column in the client's wider storage.
        BitStorage packetStorage = new BitStorage(Mth.ceillog2(256 + 1), 256, packetData);
        int localBits = Mth.ceillog2(Offlimits.INSTANCE.getHeight() + 1);
        BitStorage localStorage = new BitStorage(localBits, 256);
        int minBuildHeight = Offlimits.INSTANCE.getMinBuildHeight();
        int maxHeight = Offlimits.INSTANCE.getHeight();

        for (int column = 0; column < 256; column++) {
            int packetHeight = packetStorage.get(column);
            int localHeight = packetHeight == 0 ? 0 : packetHeight - minBuildHeight;
            localStorage.set(column, Mth.clamp(localHeight, 0, maxHeight));
        }

        return localStorage.getRaw();
    }

    /**
     * Mixin 0.8.4 has no ARRAY injection point. Handle reads before vanilla
     * indexes its zero-based section array so both negative and positive Y use
     * the same min-section-relative mapping.
     */
    @Inject(
        method = "getBlockState(Lnet/minecraft/core/BlockPos;)Lnet/minecraft/world/level/block/state/BlockState;",
        at = @At("HEAD"),
        cancellable = true
    )
    private void offlimits$getBlockState(BlockPos pos, CallbackInfoReturnable<net.minecraft.world.level.block.state.BlockState> cir) {
        if (this.level.isDebug()) {
            return;
        }
        int y = pos.getY();
        if (y < Offlimits.INSTANCE.getMinBuildHeight() || y >= Offlimits.INSTANCE.getMaxBuildHeight()) {
            cir.setReturnValue(Blocks.VOID_AIR.defaultBlockState());
            return;
        }
        int index = Offlimits.INSTANCE.getSectionIndex(y);
        if (index < 0 || index >= this.sections.length) {
            cir.setReturnValue(Blocks.VOID_AIR.defaultBlockState());
            return;
        }
        LevelChunkSection section = this.sections[index];
        cir.setReturnValue(section == null || LevelChunkSection.isEmpty(section)
            ? Blocks.AIR.defaultBlockState()
            : section.getBlockState(pos.getX() & 15, y & 15, pos.getZ() & 15));
    }

    @Inject(
        method = "getFluidState(Lnet/minecraft/core/BlockPos;)Lnet/minecraft/world/level/material/FluidState;",
        at = @At("HEAD"),
        cancellable = true
    )
    private void offlimits$getFluidState(BlockPos pos, CallbackInfoReturnable<FluidState> cir) {
        cir.setReturnValue(this.offlimits$fluidAt(pos.getX(), pos.getY(), pos.getZ()));
    }

    @Inject(
        method = "getFluidState(III)Lnet/minecraft/world/level/material/FluidState;",
        at = @At("HEAD"),
        cancellable = true,
        require = 0
    )
    private void offlimits$getFluidState(int x, int y, int z, CallbackInfoReturnable<FluidState> cir) {
        cir.setReturnValue(this.offlimits$fluidAt(x, y, z));
    }

    @Unique
    private FluidState offlimits$fluidAt(int x, int y, int z) {
        if (y < Offlimits.INSTANCE.getMinBuildHeight() || y >= Offlimits.INSTANCE.getMaxBuildHeight()) {
            return Fluids.EMPTY.defaultFluidState();
        }
        int index = Offlimits.INSTANCE.getSectionIndex(y);
        if (index < 0 || index >= this.sections.length) {
            return Fluids.EMPTY.defaultFluidState();
        }
        LevelChunkSection section = this.sections[index];
        return section == null || LevelChunkSection.isEmpty(section)
            ? Fluids.EMPTY.defaultFluidState()
            : section.getFluidState(x & 15, y & 15, z & 15);
    }

    /**
     * Block positions and heightmap/light updates remain in absolute world Y;
     * only the section-array slot is relative to minSection.
     *
     * @author Offlimits
     * @reason Resolve block updates against the minSection-relative chunk array without altering world coordinates.
     */
    @Overwrite
    public BlockState setBlockState(BlockPos pos, BlockState newState, boolean isMoving) {
        int localX = pos.getX() & 15;
        int blockY = pos.getY();
        int localZ = pos.getZ() & 15;

        if (blockY < Offlimits.INSTANCE.getMinBuildHeight()
            || blockY >= Offlimits.INSTANCE.getMaxBuildHeight()) {
            return null;
        }

        int sectionIndex = Offlimits.INSTANCE.getSectionIndex(blockY);
        if (sectionIndex < 0 || sectionIndex >= this.sections.length) {
            return null;
        }

        LevelChunkSection section = this.sections[sectionIndex];
        if (section == LevelChunk.EMPTY_SECTION) {
            if (newState.isAir()) {
                return null;
            }

            int absoluteSectionY = blockY >> 4;
            section = new LevelChunkSection(absoluteSectionY << 4);
            this.sections[sectionIndex] = section;
        }

        boolean wasEmpty = section.isEmpty();
        BlockState oldState = section.setBlockState(localX, blockY & 15, localZ, newState);
        if (oldState == newState) {
            return null;
        }

        Block newBlock = newState.getBlock();
        Block oldBlock = oldState.getBlock();

        this.heightmaps.get(Heightmap.Types.MOTION_BLOCKING).update(localX, blockY, localZ, newState);
        this.heightmaps.get(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES).update(localX, blockY, localZ, newState);
        this.heightmaps.get(Heightmap.Types.OCEAN_FLOOR).update(localX, blockY, localZ, newState);
        this.heightmaps.get(Heightmap.Types.WORLD_SURFACE).update(localX, blockY, localZ, newState);

        boolean isEmpty = section.isEmpty();
        if (wasEmpty != isEmpty) {
            this.level.getChunkSource().getLightEngine().updateSectionStatus(pos, isEmpty);
        }

        if (!this.level.isClientSide) {
            oldState.onRemove(this.level, pos, newState, isMoving);
        } else if (oldBlock != newBlock && oldBlock instanceof EntityBlock) {
            this.level.removeBlockEntity(pos);
        }

        if (!section.getBlockState(localX, blockY & 15, localZ).is(newBlock)) {
            return null;
        }

        LevelChunk chunk = (LevelChunk) (Object) this;
        if (oldBlock instanceof EntityBlock) {
            BlockEntity blockEntity = chunk.getBlockEntity(pos, LevelChunk.EntityCreationType.CHECK);
            if (blockEntity != null) {
                blockEntity.clearCache();
            }
        }

        if (!this.level.isClientSide) {
            newState.onPlace(this.level, pos, oldState, isMoving);
        }

        if (newBlock instanceof EntityBlock) {
            BlockEntity blockEntity = chunk.getBlockEntity(pos, LevelChunk.EntityCreationType.CHECK);
            if (blockEntity == null) {
                blockEntity = ((EntityBlock) newBlock).newBlockEntity(this.level);
                this.level.setBlockEntity(pos, blockEntity);
            } else {
                blockEntity.clearCache();
            }
        }

        this.unsaved = true;
        return oldState;
    }

    /**
     * Concrete override of the IChunk default: its post-processing array is
     * indexed relative to the configured minimum section, not absolute section Y.
     */
    public void markPosForPostprocessing(BlockPos pos) {
        ShortList[] lists = ((LevelChunk) (Object) this).getPostProcessing();
        int sectionIndex = Offlimits.INSTANCE.getSectionIndex(pos.getY());
        if (sectionIndex >= 0 && sectionIndex < lists.length) {
            ChunkAccess.getOrCreateOffsetList(lists, sectionIndex)
                .add(ProtoChunk.packOffsetCoordinates(pos));
        }
    }

    /**
     * Concrete override of the IChunk default for already-packed block offsets.
     */
    public void addPackedPostProcess(short packedPos, int sectionY) {
        ShortList[] lists = ((LevelChunk) (Object) this).getPostProcessing();
        int sectionIndex = sectionY - Offlimits.INSTANCE.getMinSection();
        if (sectionIndex >= 0 && sectionIndex < lists.length) {
            ChunkAccess.getOrCreateOffsetList(lists, sectionIndex).add(packedPos);
        }
    }

}
