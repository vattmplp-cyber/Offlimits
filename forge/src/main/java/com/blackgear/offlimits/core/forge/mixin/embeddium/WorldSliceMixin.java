package com.blackgear.offlimits.core.forge.mixin.embeddium;

import com.blackgear.offlimits.Offlimits;
import me.jellysquid.mods.sodium.client.world.WorldSlice;
import me.jellysquid.mods.sodium.client.world.cloned.ChunkRenderContext;
import me.jellysquid.mods.sodium.client.world.cloned.ClonedChunkSection;
import me.jellysquid.mods.sodium.client.world.cloned.ClonedChunkSectionCache;
import net.minecraft.core.SectionPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.LevelChunkSection;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Overwrite;
import org.spongepowered.asm.mixin.Pseudo;

@Pseudo
@Mixin(value = WorldSlice.class, remap = false)
public abstract class WorldSliceMixin {
    /**
     * The origin is an absolute SectionPos. Only the origin chunk's backing
     * array lookup is converted to the zero-based section index; the neighbor
     * positions, bounding volume and cloned-cache keys remain absolute so
     * lighting data continues to use the correct negative section coordinates.
     * @author Offlimits
     * @reason The legacy prepare method indexes the chunk section array with absolute section Y.
     */
    @Overwrite(remap = false)
    public static ChunkRenderContext prepare(Level world, SectionPos origin, ClonedChunkSectionCache sectionCache) {
        LevelChunk chunk = world.getChunk(origin.getX(), origin.getZ());
        LevelChunkSection[] sectionArray = chunk.getSections();
        int originSectionIndex = Offlimits.INSTANCE.getSectionIndexFromSectionY(origin.getY());

        if (originSectionIndex < 0 || originSectionIndex >= sectionArray.length) {
            return null;
        }

        LevelChunkSection section = sectionArray[originSectionIndex];

        // Empty or out-of-range sections do not need a mesh build.
        if (LevelChunkSection.isEmpty(section)) {
            return null;
        }

        final int neighborBlockRadius = 2;
        final int neighborChunkRadius = 1;

        BoundingBox volume = new BoundingBox(
            origin.minBlockX() - neighborBlockRadius,
            origin.minBlockY() - neighborBlockRadius,
            origin.minBlockZ() - neighborBlockRadius,
            origin.maxBlockX() + neighborBlockRadius,
            origin.maxBlockY() + neighborBlockRadius,
            origin.maxBlockZ() + neighborBlockRadius
        );

        final int minChunkX = origin.getX() - neighborChunkRadius;
        final int minChunkY = origin.getY() - neighborChunkRadius;
        final int minChunkZ = origin.getZ() - neighborChunkRadius;

        final int maxChunkX = origin.getX() + neighborChunkRadius;
        final int maxChunkY = origin.getY() + neighborChunkRadius;
        final int maxChunkZ = origin.getZ() + neighborChunkRadius;

        // Embeddium 0.3.18 uses a power-of-two lookup table: 4x4x4 slots,
        // even though only a 3x3x3 neighborhood is populated.
        ClonedChunkSection[] sections = new ClonedChunkSection[64];

        for (int chunkX = minChunkX; chunkX <= maxChunkX; chunkX++) {
            for (int chunkZ = minChunkZ; chunkZ <= maxChunkZ; chunkZ++) {
                for (int chunkY = minChunkY; chunkY <= maxChunkY; chunkY++) {
                    int localX = chunkX - minChunkX;
                    int localY = chunkY - minChunkY;
                    int localZ = chunkZ - minChunkZ;
                    int localIndex = (localY << 4) | (localZ << 2) | localX;

                    sections[localIndex] = sectionCache.acquire(chunkX, chunkY, chunkZ);
                }
            }
        }

        return new ChunkRenderContext(origin, sections, volume);
    }
}