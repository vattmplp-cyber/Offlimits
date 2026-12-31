package com.blackgear.offlimits.core.mixin.server.level;

import com.blackgear.offlimits.Offlimits;
import net.minecraft.server.level.ChunkMap;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.Constant;
import org.spongepowered.asm.mixin.injection.ModifyConstant;

@Mixin(ChunkMap.class)
public class ChunkMapMixin {
    @ModifyConstant(
        method = "playerLoadedChunk",
        constant = @Constant(intValue = 0x0000_FFFF)
    )
    private int offlimits$playerLoadedChunk(int original) {
        int count = Math.min(Offlimits.INSTANCE.getSectionsCount(), 32);
        return count == 32 ? -1 : (1 << count) - 1;
    }
}
