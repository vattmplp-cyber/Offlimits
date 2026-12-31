package com.blackgear.offlimits.core.mixin.client;

import com.blackgear.offlimits.Offlimits;
import net.minecraft.client.renderer.ViewArea;
import net.minecraft.client.renderer.chunk.ChunkRenderDispatcher;
import net.minecraft.core.BlockPos;
import net.minecraft.util.Mth;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Constant;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyArg;
import org.spongepowered.asm.mixin.injection.ModifyConstant;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(ViewArea.class)
public abstract class ViewAreaMixin {
    @Shadow protected int chunkGridSizeY;
    @Shadow protected int chunkGridSizeX;
    @Shadow protected int chunkGridSizeZ;
    @Shadow public ChunkRenderDispatcher.RenderChunk[] chunks;
    @Shadow private int getChunkIndex(int x, int y, int z);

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
    private int offlimits$shiftInitialRenderSectionY(int y) {
        return y + Offlimits.INSTANCE.getMinBuildHeight();
    }

    @ModifyArg(
        method = "repositionCamera",
        at = @At(
            value = "INVOKE",
            target = "Lnet/minecraft/client/renderer/chunk/ChunkRenderDispatcher$RenderChunk;setOrigin(III)V"
        ),
        index = 1,
        require = 0
    )
    private int offlimits$shiftRepositionedRenderSectionY(int y) {
        return y + Offlimits.INSTANCE.getMinBuildHeight();
    }

    /**
     * Vanilla passes an absolute section Y here. Convert it to the view area's
     * zero-based slot; createChunks and repositionCamera already pass relative
     * slots and must not be shifted by getChunkIndex itself.
     */
    @Inject(
        method = "getRenderChunkAt(Lnet/minecraft/core/BlockPos;)Lnet/minecraft/client/renderer/chunk/ChunkRenderDispatcher$RenderChunk;",
        at = @At("HEAD"),
        cancellable = true
    )
    private void offlimits$getRenderChunkAt(BlockPos pos, CallbackInfoReturnable<ChunkRenderDispatcher.RenderChunk> cir) {
        int sectionIndex = Mth.intFloorDiv(pos.getY(), 16) - Offlimits.INSTANCE.getMinSection();
        if (sectionIndex < 0 || sectionIndex >= this.chunkGridSizeY) {
            cir.setReturnValue(null);
            return;
        }

        int x = Mth.positiveModulo(Mth.intFloorDiv(pos.getX(), 16), this.chunkGridSizeX);
        int z = Mth.positiveModulo(Mth.intFloorDiv(pos.getZ(), 16), this.chunkGridSizeZ);
        int index = this.getChunkIndex(x, sectionIndex, z);
        cir.setReturnValue(index >= 0 && index < this.chunks.length ? this.chunks[index] : null);
    }

    /**
     * The second coordinate is an absolute section Y, not a wrapped array index.
     * Out-of-world dirty notifications are ignored rather than folded into a
     * different vertical render section.
     */
    @Inject(
        method = "setDirty(IIIZ)V",
        at = @At("HEAD"),
        cancellable = true
    )
    private void offlimits$setDirty(int x, int sectionY, int z, boolean playerChanged, CallbackInfo ci) {
        int sectionIndex = sectionY - Offlimits.INSTANCE.getMinSection();
        if (sectionIndex < 0 || sectionIndex >= this.chunkGridSizeY) {
            ci.cancel();
            return;
        }

        int wrappedX = Mth.positiveModulo(x, this.chunkGridSizeX);
        int wrappedZ = Mth.positiveModulo(z, this.chunkGridSizeZ);
        int index = this.getChunkIndex(wrappedX, sectionIndex, wrappedZ);
        if (index >= 0 && index < this.chunks.length && this.chunks[index] != null) {
            this.chunks[index].setDirty(playerChanged);
        }
        ci.cancel();
    }
}
