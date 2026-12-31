package com.blackgear.offlimits.core.mixin.common.level.chunk;

import com.blackgear.offlimits.Offlimits;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.LevelChunkSection;
import org.objectweb.asm.Opcodes;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Constant;
import org.spongepowered.asm.mixin.injection.ModifyArg;
import org.spongepowered.asm.mixin.injection.ModifyConstant;
import org.spongepowered.asm.mixin.injection.Redirect;

@Mixin(LevelChunk.class)
public class LevelChunkMixin {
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

    @Redirect(
        method = {"getBlockState", "getFluidState", "setBlockState"},
        at = @At(value = "ARRAY", opcode = Opcodes.AALOAD),
        require = 0
    )
    private LevelChunkSection offlimits$getSection(LevelChunkSection[] sections, int sectionY) {
        int index = Offlimits.INSTANCE.getSectionIndexFromSectionY(sectionY);
        return index >= 0 && index < sections.length ? sections[index] : LevelChunk.EMPTY_SECTION;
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

    @Redirect(
        method = "setBlockState",
        at = @At(value = "ARRAY", opcode = Opcodes.AASTORE),
        require = 0
    )
    private void offlimits$setSection(LevelChunkSection[] sections, int sectionY, LevelChunkSection section) {
        int index = Offlimits.INSTANCE.getSectionIndexFromSectionY(sectionY);
        if (index >= 0 && index < sections.length) {
            sections[index] = section;
        }
    }
}
