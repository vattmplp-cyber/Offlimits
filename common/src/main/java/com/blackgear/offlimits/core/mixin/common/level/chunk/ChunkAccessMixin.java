package com.blackgear.offlimits.core.mixin.common.level.chunk;

import com.blackgear.offlimits.Offlimits;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.LevelChunkSection;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Overwrite;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyArg;

@Mixin(ChunkAccess.class)
public interface ChunkAccessMixin {
    @Shadow LevelChunkSection[] getSections();

    /**
     * @author ItsBlackGear
     * @reason The vanilla default assumes a zero-based section array.
     */
    @Overwrite
    default boolean isYSpaceEmpty(int minY, int maxY) {
        int bottom = Offlimits.INSTANCE.getMinBuildHeight();
        int top = Offlimits.INSTANCE.getMaxBuildHeight();

        minY = Math.max(minY, bottom);
        maxY = Math.min(maxY, top - 1);
        if (minY > maxY) {
            return true;
        }

        int minIndex = Offlimits.INSTANCE.getSectionIndex(minY);
        int maxIndex = Offlimits.INSTANCE.getSectionIndex(maxY);
        LevelChunkSection[] sections = this.getSections();

        for (int index = minIndex; index <= maxIndex && index < sections.length; ++index) {
            if (index >= 0 && !LevelChunkSection.isEmpty(sections[index])) {
                return false;
            }
        }
        return true;
    }
    @ModifyArg(
        method = "markPosForPostprocessing",
        at = @At(
            value = "INVOKE",
            target = "Lnet/minecraft/world/level/chunk/ChunkAccess;getOrCreateOffsetList([Lit/unimi/dsi/fastutil/shorts/ShortList;I)Lit/unimi/dsi/fastutil/shorts/ShortList;"
        ),
        index = 1,
        require = 0
    )
    private int offlimits$postProcessingSection(int sectionY) {
        return sectionY - Offlimits.INSTANCE.getMinSection();
    }

    @ModifyArg(
        method = "addPackedPostProcess",
        at = @At(
            value = "INVOKE",
            target = "Lnet/minecraft/world/level/chunk/ChunkAccess;getOrCreateOffsetList([Lit/unimi/dsi/fastutil/shorts/ShortList;I)Lit/unimi/dsi/fastutil/shorts/ShortList;"
        ),
        index = 1,
        require = 0
    )
    private int offlimits$packedPostProcessingSection(int sectionY) {
        return sectionY - Offlimits.INSTANCE.getMinSection();
    }

}
