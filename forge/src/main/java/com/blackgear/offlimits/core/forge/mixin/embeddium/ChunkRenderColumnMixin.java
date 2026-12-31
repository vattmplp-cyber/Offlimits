package com.blackgear.offlimits.core.forge.mixin.embeddium;

import com.blackgear.offlimits.Offlimits;
import me.jellysquid.mods.sodium.client.render.chunk.ChunkRenderColumn;
import me.jellysquid.mods.sodium.client.render.chunk.ChunkRenderContainer;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Constant;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyConstant;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Pseudo
@Mixin(value = ChunkRenderColumn.class, remap = false)
public abstract class ChunkRenderColumnMixin {
    @Shadow @Final private ChunkRenderContainer[] renders;

    @ModifyConstant(
        method = "<init>",
        constant = @Constant(intValue = 16),
        remap = false
    )
    private int offlimits$init(int original) {
        return Offlimits.INSTANCE.getSectionsCount();
    }

    @Inject(method = "setRender", at = @At("HEAD"), cancellable = true, remap = false)
    private void offlimits$setRender(int sectionY, ChunkRenderContainer<?> render, CallbackInfo ci) {
        int index = Offlimits.INSTANCE.getSectionIndexFromSectionY(sectionY);
        if (index >= 0 && index < this.renders.length) {
            this.renders[index] = render;
        }
        ci.cancel();
    }

    @Inject(method = "getRender", at = @At("HEAD"), cancellable = true, remap = false)
    private void offlimits$getRender(int sectionY, CallbackInfoReturnable<ChunkRenderContainer<?>> cir) {
        int index = Offlimits.INSTANCE.getSectionIndexFromSectionY(sectionY);
        cir.setReturnValue(index >= 0 && index < this.renders.length ? this.renders[index] : null);
    }
}