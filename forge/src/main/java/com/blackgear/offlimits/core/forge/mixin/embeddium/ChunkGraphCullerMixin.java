package com.blackgear.offlimits.core.forge.mixin.embeddium;

import com.blackgear.offlimits.Offlimits;
import me.jellysquid.mods.sodium.client.render.chunk.cull.graph.ChunkGraphCuller;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.Constant;
import org.spongepowered.asm.mixin.injection.ModifyConstant;

@Pseudo
@Mixin(value = ChunkGraphCuller.class, remap = false)
public abstract class ChunkGraphCullerMixin {
    // When the camera section has not been loaded yet, Embeddium searches the
    // nearest loaded nodes at a clamped Y. Vanilla's 0..15 clamp would exclude
    // every negative section, so use the full configured vertical interval.
    @ModifyConstant(
        method = "initSearch",
        constant = @Constant(intValue = 0, ordinal = 0),
        remap = false
    )
    private int offlimits$minimumFallbackSection(int original) {
        return Offlimits.INSTANCE.getMinSection();
    }

    @ModifyConstant(
        method = "initSearch",
        constant = @Constant(intValue = 15, ordinal = 0),
        remap = false
    )
    private int offlimits$maximumFallbackSection(int original) {
        return Offlimits.INSTANCE.getMaxSection() - 1;
    }
}