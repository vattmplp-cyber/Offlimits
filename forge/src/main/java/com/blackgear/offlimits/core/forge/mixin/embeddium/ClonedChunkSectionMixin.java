package com.blackgear.offlimits.core.forge.mixin.embeddium;

import com.blackgear.offlimits.Offlimits;
import me.jellysquid.mods.sodium.client.world.cloned.ClonedChunkSection;
import net.minecraft.core.SectionPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.LevelChunkSection;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Overwrite;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

@Pseudo
@Mixin(value = ClonedChunkSection.class, remap = false)
public abstract class ClonedChunkSectionMixin {
    /**
     * Embeddium 0.3.18 stores world section coordinates in SectionPos, but its
     * chunk section array is indexed from zero. Keep the position absolute for
     * all light/block-entity lookups and translate only at this array boundary.
     * @author Offlimits
     * @reason Embeddium indexes section arrays with absolute section coordinates.
     */
    @Overwrite(remap = false)
    private static LevelChunkSection getChunkSection(ChunkAccess chunk, SectionPos pos) {
        int sectionY = pos.getY();
        if (Level.isOutsideBuildHeight(SectionPos.sectionToBlockCoord(sectionY))) {
            return null;
        }

        int sectionIndex = Offlimits.INSTANCE.getSectionIndexFromSectionY(sectionY);
        LevelChunkSection[] sections = chunk.getSections();
        if (sectionIndex < 0 || sectionIndex >= sections.length) {
            return null;
        }

        return sections[sectionIndex];
    }

    /**
     * init() expects the vanilla empty-section sentinel when getChunkSection
     * cannot produce a section. Convert the safe null result before the method
     * reaches its block-state and biome copies.
     * @author Offlimits
     * @reason A null section must be normalized to the empty-section sentinel.
     */
    @ModifyVariable(
        method = "init",
        at = @At("STORE"),
        ordinal = 0,
        require = 1,
        remap = false
    )
    private LevelChunkSection offlimits$guardMissingSection(LevelChunkSection section) {
        return section == null ? LevelChunk.EMPTY_SECTION : section;
    }
}