package com.blackgear.offlimits.core.mixin.common.level.chunk;

import com.blackgear.offlimits.Offlimits;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.ChunkAccess;
import it.unimi.dsi.fastutil.shorts.ShortList;
import net.minecraft.world.level.chunk.LevelChunkSection;
import net.minecraft.world.level.chunk.ProtoChunk;
import net.minecraft.world.level.material.FluidState;
import net.minecraft.world.level.material.Fluids;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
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

    @ModifyConstant(
        method = "replaceWithPacketData",
        constant = @Constant(intValue = 16),
        require = 0
    )
    private int offlimits$packetSectionCount(int original) {
        return Offlimits.INSTANCE.getSectionsCount();
    }

    @ModifyArg(
        method = "replaceWithPacketData",
        at = @At(value = "INVOKE", target = "Lnet/minecraft/world/level/chunk/LevelChunkSection;<init>(I)V"),
        index = 0,
        require = 0
    )
    private int offlimits$packetSectionBottom(int y) {
        return y + Offlimits.INSTANCE.getMinBuildHeight();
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

    @ModifyVariable(
        method = "setBlockState",
        at = @At("STORE"),
        ordinal = 0,
        require = 0
    )
    private int offlimits$setBlockSectionIndex(int sectionY) {
        return sectionY - Offlimits.INSTANCE.getMinSection();
    }

    @ModifyArg(
        method = "setBlockState",
        at = @At(value = "INVOKE", target = "Lnet/minecraft/world/level/chunk/LevelChunkSection;<init>(I)V"),
        index = 0,
        require = 0
    )
    private int offlimits$createdSectionBottom(int y) {
        return y + Offlimits.INSTANCE.getMinBuildHeight();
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
