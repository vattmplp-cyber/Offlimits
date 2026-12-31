package com.blackgear.offlimits.core.mixin.client;

import com.blackgear.offlimits.Offlimits;
import net.minecraft.client.renderer.ViewArea;
import net.minecraft.client.renderer.chunk.ChunkRenderDispatcher;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Constant;
import org.spongepowered.asm.mixin.injection.ModifyArg;
import org.spongepowered.asm.mixin.injection.ModifyConstant;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

@Mixin(ViewArea.class)
public class ViewAreaMixin {
    @ModifyConstant(
        method = "setViewDistance",
        constant = @Constant(intValue = 16)
    )
    private int offlimits$sectionCount(int original) {
        return Offlimits.INSTANCE.getSectionsCount();
    }

    @ModifyArg(
        method = "createChunks",
        at = @At(
            value = "INVOKE",
            target = "Lnet/minecraft/client/renderer/chunk/ChunkRenderDispatcher$RenderChunk;setOrigin(III)V"
        ),
        index = 1,
        require = 0
    )
    private int offlimits$shiftRenderSectionY(int y) {
        return y + Offlimits.INSTANCE.getMinBuildHeight();
    }

    @ModifyVariable(
        method = "getChunkIndex(III)I",
        at = @At("HEAD"),
        argsOnly = true,
        ordinal = 1,
        require = 0
    )
    private int offlimits$sectionIndex(int sectionY) {
        return sectionY - Offlimits.INSTANCE.getMinSection();
    }
}
