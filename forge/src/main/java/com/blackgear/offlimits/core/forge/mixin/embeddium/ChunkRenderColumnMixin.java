package com.blackgear.offlimits.core.forge.mixin.embeddium;

import com.blackgear.offlimits.Offlimits;
import me.jellysquid.mods.sodium.client.render.chunk.ChunkRenderColumn;
import me.jellysquid.mods.sodium.client.render.chunk.ChunkRenderContainer;
import net.minecraft.core.SectionPos;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.LevelChunkSection;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Pseudo
@Mixin(value = ChunkRenderColumn.class, remap = false)
public abstract class ChunkRenderColumnMixin {
    @Shadow @Final private ChunkRenderContainer<?>[] renders;

    @org.spongepowered.asm.mixin.injection.ModifyConstant(
        method = "<init>",
        constant = @org.spongepowered.asm.mixin.injection.Constant(intValue = 16),
        remap = false
    )
    private int offlimits$init(int original) {
        return Offlimits.INSTANCE.getSectionsCount();
    }

    /**
     * Embeddium columns are indexed by absolute section Y in the renderer.
     * Their backing array, however, is zero-based from the configured minimum.
     */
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

/**
 * Embeddium stores section positions in world coordinates, but the LevelChunk
 * section array is indexed from zero. Keep the SectionPos intact for lighting
 * and other world-coordinate work; only translate its Y at the array lookup.
 */
@Pseudo
@Mixin(
    targets = "me.jellysquid.mods.sodium.client.world.cloned.ClonedChunkSection",
    remap = false
)
abstract class ClonedChunkSectionMixin {
    @Inject(
        method = "getChunkSection",
        at = @At("HEAD"),
        cancellable = true,
        remap = false,
        require = 0
    )
    private static void offlimits$getChunkSection(
        LevelChunk chunk,
        SectionPos pos,
        CallbackInfoReturnable<LevelChunkSection> cir
    ) {
        int sectionIndex = Offlimits.INSTANCE.getSectionIndexFromSectionY(pos.getY());
        LevelChunkSection[] sections = chunk.getSections();

        if (sectionIndex < 0 || sectionIndex >= sections.length) {
            cir.setReturnValue(null);
        } else {
            cir.setReturnValue(sections[sectionIndex]);
        }
    }
}

/**
 * prepare() also performs one direct section-array lookup using the absolute
 * origin section Y. Its first getY() call is that array index; subsequent
 * calls in the method must remain absolute for neighboring section positions.
 */
@Pseudo
@Mixin(
    targets = "me.jellysquid.mods.sodium.client.world.WorldSlice",
    remap = false
)
abstract class WorldSliceMixin {
    @Redirect(
        method = "prepare",
        at = @At(
            value = "INVOKE",
            target = "Lnet/minecraft/core/SectionPos;getY()I",
            ordinal = 0
        ),
        remap = false,
        require = 0
    )
    private static int offlimits$sectionArrayIndex(SectionPos origin) {
        int index = Offlimits.INSTANCE.getSectionIndexFromSectionY(origin.getY());
        int count = Offlimits.INSTANCE.getSectionsCount();
        return index < 0 ? 0 : (index >= count ? count - 1 : index);
    }
}
