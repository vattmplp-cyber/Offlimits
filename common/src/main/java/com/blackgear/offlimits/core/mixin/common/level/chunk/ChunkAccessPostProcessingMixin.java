package com.blackgear.offlimits.core.mixin.common.level.chunk;

import com.blackgear.offlimits.Offlimits;
import net.minecraft.world.level.chunk.ChunkAccess;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyArg;

@Mixin(ChunkAccess.class)
public abstract class ChunkAccessPostProcessingMixin {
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
