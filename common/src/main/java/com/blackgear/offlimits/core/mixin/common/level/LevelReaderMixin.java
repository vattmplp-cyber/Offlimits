package com.blackgear.offlimits.core.mixin.common.level;

import com.blackgear.offlimits.Offlimits;
import net.minecraft.world.level.LevelReader;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Overwrite;
import org.spongepowered.asm.mixin.Shadow;

@Mixin(LevelReader.class)
public interface LevelReaderMixin {
    @Shadow @Deprecated boolean hasChunk(int x, int z);
    
    /**
     * @author ItsBlackGear
     * @reason we cannot modify the constant in an interface.
     */
    @Overwrite @Deprecated
    default boolean hasChunksAt(int minX, int minY, int minZ, int maxX, int maxY, int maxZ) {
        if (maxY >= Offlimits.INSTANCE.getMinBuildHeight() && minY < Offlimits.INSTANCE.getMaxBuildHeight()) {
            minX >>= 4;
            minZ >>= 4;
            maxX >>= 4;
            maxZ >>= 4;
            
            for(int x = minX; x <= maxX; ++x) {
                for(int z = minZ; z <= maxZ; ++z) {
                    if (!hasChunk(x, z)) {
                        return false;
                    }
                }
            }
            
            return true;
        }
        
        return false;
    }

    /**
     * The vanilla area-loaded guard is still hard-coded to the old 0..256
     * interval. Entity block-collision callbacks use this path before they
     * enumerate the blocks intersecting an entity's bounding box.
     */
    @Overwrite @Deprecated
    default boolean isAreaLoaded(int fromX, int fromY, int fromZ, int toX, int toY, int toZ) {
        if (toY >= Offlimits.INSTANCE.getMinBuildHeight()
            && fromY < Offlimits.INSTANCE.getMaxBuildHeight()) {
            fromX >>= 4;
            fromZ >>= 4;
            toX >>= 4;
            toZ >>= 4;

            for (int x = fromX; x <= toX; ++x) {
                for (int z = fromZ; z <= toZ; ++z) {
                    if (!hasChunk(x, z)) {
                        return false;
                    }
                }
            }

            return true;
        }

        return false;
    }
}