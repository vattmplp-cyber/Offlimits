package com.blackgear.offlimits.core.forge.mixin.embeddium;

import com.blackgear.offlimits.Offlimits;
import me.jellysquid.mods.sodium.client.render.SodiumWorldRenderer;
import me.jellysquid.mods.sodium.client.render.chunk.ChunkRenderBackend;
import me.jellysquid.mods.sodium.client.render.chunk.ChunkRenderColumn;
import me.jellysquid.mods.sodium.client.render.chunk.ChunkRenderContainer;
import me.jellysquid.mods.sodium.client.render.chunk.ChunkRenderManager;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Constant;
import org.spongepowered.asm.mixin.injection.ModifyArg;
import org.spongepowered.asm.mixin.injection.ModifyConstant;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

@Pseudo
@Mixin(value = ChunkRenderManager.class, remap = false)
public abstract class ChunkRenderManagerMixin {
    @ModifyConstant(
        method = "loadSections",
        constant = @Constant(intValue = 0),
        remap = false,
        require = 0
    )
    private int offlimits$loadStart(int original) {
        return Offlimits.INSTANCE.getMinSection();
    }

    @ModifyConstant(
        method = "loadSections",
        constant = @Constant(intValue = 16),
        remap = false
    )
    private int offlimits$loadEnd(int original) {
        return Offlimits.INSTANCE.getMaxSection();
    }

    @ModifyConstant(
        method = "unloadSections",
        constant = @Constant(intValue = 0),
        remap = false,
        require = 0
    )
    private int offlimits$unloadStart(int original) {
        return Offlimits.INSTANCE.getMinSection();
    }

    @ModifyConstant(
        method = "unloadSections",
        constant = @Constant(intValue = 16),
        remap = false
    )
    private int offlimits$unloadEnd(int original) {
        return Offlimits.INSTANCE.getMaxSection();
    }

    @ModifyConstant(
        method = "getTotalSections",
        constant = @Constant(intValue = 16),
        remap = false
    )
    private int offlimits$getTotalSections(int original) {
        return Offlimits.INSTANCE.getSectionsCount();
    }

    /**
     * createChunkRender uses its Y argument as a LevelChunkSection array index,
     * while ChunkRenderContainer and the visibility graph need the absolute
     * section coordinate. Normalize the local argument, then restore world Y
     * only at the render-container constructor call.
     */
    @ModifyVariable(
        method = "createChunkRender",
        at = @At("HEAD"),
        argsOnly = true,
        ordinal = 1,
        remap = false,
        require = 0
    )
    private int offlimits$sectionArrayIndex(int sectionY) {
        return Offlimits.INSTANCE.getSectionIndexFromSectionY(sectionY);
    }

    @ModifyArg(
        method = "createChunkRender",
        at = @At(
            value = "INVOKE",
            target = "Lme/jellysquid/mods/sodium/client/render/chunk/ChunkRenderContainer;<init>(Lme/jellysquid/mods/sodium/client/render/chunk/ChunkRenderBackend;Lme/jellysquid/mods/sodium/client/render/SodiumWorldRenderer;IIILme/jellysquid/mods/sodium/client/render/chunk/ChunkRenderColumn;)V"
        ),
        index = 3,
        remap = false,
        require = 0
    )
    private int offlimits$restoreAbsoluteSectionY(int sectionIndex) {
        return Offlimits.INSTANCE.getSectionYFromSectionIndex(sectionIndex);
    }
}
