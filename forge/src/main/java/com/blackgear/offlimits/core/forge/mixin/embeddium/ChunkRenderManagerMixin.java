package com.blackgear.offlimits.core.forge.mixin.embeddium;

import com.blackgear.offlimits.Offlimits;
import me.jellysquid.mods.sodium.client.render.chunk.ChunkRenderManager;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Constant;
import org.spongepowered.asm.mixin.injection.ModifyConstant;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

@Pseudo
@Mixin(value = ChunkRenderManager.class, remap = false)
public class ChunkRenderManagerMixin {
    // Embeddium stores render sections by absolute section Y in its graph and
    // uses a zero-based slot only inside ChunkRenderColumn. Load/unload the
    // complete world interval, including negative section coordinates.
    @ModifyConstant(
        method = "loadSections",
        constant = @Constant(intValue = 0, ordinal = 0),
        remap = false
    )
    private int offlimits$loadStartSection(int original) {
        return Offlimits.INSTANCE.getMinSection();
    }

    @ModifyConstant(
        method = "loadSections",
        constant = @Constant(intValue = 16),
        remap = false
    )
    private int offlimits$loadEndSection(int original) {
        return Offlimits.INSTANCE.getMaxSection();
    }

    @ModifyConstant(
        method = "unloadSections",
        constant = @Constant(intValue = 0, ordinal = 0),
        remap = false
    )
    private int offlimits$unloadStartSection(int original) {
        return Offlimits.INSTANCE.getMinSection();
    }

    @ModifyConstant(
        method = "unloadSections",
        constant = @Constant(intValue = 16),
        remap = false
    )
    private int offlimits$unloadEndSection(int original) {
        return Offlimits.INSTANCE.getMaxSection();
    }

    // createChunkRender receives absolute section Y for its RenderContainer,
    // but its LevelChunk.getSections()[y] test needs a zero-based array slot.
    // Shift only the local argument after the container constructor used Y.
    @ModifyVariable(
        method = "createChunkRender",
        at = @At(
            value = "INVOKE",
            target = "Lnet/minecraft/world/level/chunk/LevelChunk;getSections()[Lnet/minecraft/world/level/chunk/LevelChunkSection;",
            shift = At.Shift.AFTER,
            remap = true
        ),
        index = 3,
        require = 1,
        remap = false
    )
    private int offlimits$sectionArrayIndex(int sectionY) {
        return Offlimits.INSTANCE.getSectionIndexFromSectionY(sectionY);
    }

    @ModifyConstant(
        method = "getTotalSections",
        constant = @Constant(intValue = 16),
        remap = false
    )
    private int offlimits$getTotalSections(int original) {
        return Offlimits.INSTANCE.getSectionsCount();
    }
}