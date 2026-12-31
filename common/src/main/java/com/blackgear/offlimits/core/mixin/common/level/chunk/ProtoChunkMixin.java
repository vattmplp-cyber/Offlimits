package com.blackgear.offlimits.core.mixin.common.level.chunk;

import com.blackgear.offlimits.Offlimits;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.ChunkAccess;
import it.unimi.dsi.fastutil.shorts.ShortList;
import net.minecraft.world.level.chunk.LevelChunkSection;
import net.minecraft.world.level.chunk.ProtoChunk;
import net.minecraft.world.level.material.FluidState;
import net.minecraft.world.level.material.Fluids;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Overwrite;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Constant;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyArg;
import org.spongepowered.asm.mixin.injection.ModifyConstant;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(ProtoChunk.class)
public abstract class ProtoChunkMixin {
    @ModifyConstant(
        method = "<init>(Lnet/minecraft/world/level/ChunkPos;Lnet/minecraft/world/level/chunk/UpgradeData;[Lnet/minecraft/world/level/chunk/LevelChunkSection;Lnet/minecraft/world/level/chunk/ProtoTickList;Lnet/minecraft/world/level/chunk/ProtoTickList;)V",
        constant = @Constant(intValue = 16)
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

    @Inject(
        method = "getBlockState(Lnet/minecraft/core/BlockPos;)Lnet/minecraft/world/level/block/state/BlockState;",
        at = @At("HEAD"),
        cancellable = true
    )
    private void offlimits$getBlockState(BlockPos pos, CallbackInfoReturnable<net.minecraft.world.level.block.state.BlockState> cir) {
        int y = pos.getY();
        if (y < Offlimits.INSTANCE.getMinBuildHeight() || y >= Offlimits.INSTANCE.getMaxBuildHeight()) {
            cir.setReturnValue(Blocks.VOID_AIR.defaultBlockState());
            return;
        }
        int index = Offlimits.INSTANCE.getSectionIndex(y);
        LevelChunkSection[] sections = ((ProtoChunk) (Object) this).getSections();
        if (index < 0 || index >= sections.length) {
            cir.setReturnValue(Blocks.VOID_AIR.defaultBlockState());
            return;
        }
        LevelChunkSection section = sections[index];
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
        int y = pos.getY();
        if (y < Offlimits.INSTANCE.getMinBuildHeight() || y >= Offlimits.INSTANCE.getMaxBuildHeight()) {
            cir.setReturnValue(Fluids.EMPTY.defaultFluidState());
            return;
        }
        int index = Offlimits.INSTANCE.getSectionIndex(y);
        LevelChunkSection[] sections = ((ProtoChunk) (Object) this).getSections();
        if (index < 0 || index >= sections.length) {
            cir.setReturnValue(Fluids.EMPTY.defaultFluidState());
            return;
        }
        LevelChunkSection section = sections[index];
        cir.setReturnValue(section == null || LevelChunkSection.isEmpty(section)
            ? Fluids.EMPTY.defaultFluidState()
            : section.getFluidState(pos.getX() & 15, y & 15, pos.getZ() & 15));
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
        method = "getOrCreateSection",
        at = @At(value = "INVOKE", target = "Lnet/minecraft/world/level/chunk/LevelChunkSection;<init>(I)V"),
        index = 0,
        require = 0
    )
    private int offlimits$sectionBottom(int y) {
        return y + Offlimits.INSTANCE.getMinBuildHeight();
    }

    @ModifyVariable(
        method = "addLight(SI)V",
        at = @At("HEAD"),
        argsOnly = true,
        ordinal = 0,
        require = 0
    )
    private int offlimits$lightSectionIndex(int sectionY) {
        return sectionY - Offlimits.INSTANCE.getMinSection();
    }

    /**
     * Stores post-processing positions using the section array's minimum-relative index.
     * @author Offlimits
     * @reason Vanilla indexes this array using absolute section coordinates.
     */
    @Overwrite
    public void markPosForPostprocessing(BlockPos pos) {
        ShortList[] lists = ((ProtoChunk) (Object) this).getPostProcessing();
        int sectionIndex = Offlimits.INSTANCE.getSectionIndex(pos.getY());
        if (sectionIndex >= 0 && sectionIndex < lists.length) {
            ChunkAccess.getOrCreateOffsetList(lists, sectionIndex)
                .add(ProtoChunk.packOffsetCoordinates(pos));
        }
    }

    /**
     * Stores packed post-processing offsets in the minimum-relative section slot.
     * @author Offlimits
     * @reason Vanilla indexes this array using absolute section coordinates.
     */
    @Overwrite
    public void addPackedPostProcess(short packedPos, int sectionY) {
        ShortList[] lists = ((ProtoChunk) (Object) this).getPostProcessing();
        int sectionIndex = sectionY - Offlimits.INSTANCE.getMinSection();
        if (sectionIndex >= 0 && sectionIndex < lists.length) {
            ChunkAccess.getOrCreateOffsetList(lists, sectionIndex).add(packedPos);
        }
    }

}
