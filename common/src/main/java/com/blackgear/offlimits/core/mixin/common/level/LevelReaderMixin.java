package com.blackgear.offlimits.core.mixin.common.level;

import com.blackgear.offlimits.Offlimits;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.LevelReader;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Overwrite;
import org.spongepowered.asm.mixin.Shadow;

@Mixin(LevelReader.class)
public interface LevelReaderMixin {
    @Shadow @Deprecated boolean hasChunk(int x, int z);

    /**
     * Treat negative-Y positions as loaded when their X/Z chunk is present,
     * while rejecting positions outside the configured vertical build range.
     *
     * @author Offlimits
     * @reason The vanilla point check has no configurable vertical interval.
     */
    @Overwrite @Deprecated
    default boolean hasChunkAt(BlockPos pos) {
        int y = pos.getY();
        return y >= Offlimits.INSTANCE.getMinBuildHeight()
            && y < Offlimits.INSTANCE.getMaxBuildHeight()
            && hasChunk(pos.getX() >> 4, pos.getZ() >> 4);
    }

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


}
