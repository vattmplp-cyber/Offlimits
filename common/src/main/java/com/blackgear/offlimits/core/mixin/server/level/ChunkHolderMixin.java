package com.blackgear.offlimits.core.mixin.server.level;

import com.blackgear.offlimits.Offlimits;
import it.unimi.dsi.fastutil.shorts.ShortSet;
import net.minecraft.core.SectionPos;
import net.minecraft.server.level.ChunkHolder;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.lighting.LevelLightEngine;
import org.objectweb.asm.Opcodes;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Mutable;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ChunkHolder.class)
public class ChunkHolderMixin {
    @Mutable @Shadow @Final private ShortSet[] changedBlocksPerSection;

    @org.spongepowered.asm.mixin.injection.Inject(
        method = "<init>",
        at = @At("TAIL")
    )
    public void offlimits$init(
        ChunkPos chunkPos,
        int ticketLevel,
        LevelLightEngine levelLightEngine,
        ChunkHolder.LevelChangeListener levelChangeListener,
        ChunkHolder.PlayerProvider playerProvider,
        CallbackInfo ci
    ) {
        this.changedBlocksPerSection = new ShortSet[Offlimits.INSTANCE.getSectionsCount()];
    }

    @Redirect(
        method = "blockChanged",
        at = @At(value = "ARRAY", opcode = Opcodes.AALOAD),
        require = 0
    )
    private ShortSet offlimits$getChangedSection(ShortSet[] sections, int sectionY) {
        int index = sectionY - Offlimits.INSTANCE.getMinSection();
        return index >= 0 && index < sections.length ? sections[index] : null;
    }

    @Redirect(
        method = "blockChanged",
        at = @At(value = "ARRAY", opcode = Opcodes.AASTORE),
        require = 0
    )
    private void offlimits$setChangedSection(ShortSet[] sections, int sectionY, ShortSet value) {
        int index = sectionY - Offlimits.INSTANCE.getMinSection();
        if (index >= 0 && index < sections.length) {
            sections[index] = value;
        }
    }

    @ModifyVariable(
        method = "sectionLightChanged",
        at = @At("HEAD"),
        argsOnly = true,
        ordinal = 0,
        require = 0
    )
    private int offlimits$lightSectionIndex(int sectionY) {
        return sectionY - Offlimits.INSTANCE.getMinSection();
    }

    @Redirect(
        method = "broadcastChanges",
        at = @At(
            value = "INVOKE",
            target = "Lnet/minecraft/core/SectionPos;of(Lnet/minecraft/world/level/ChunkPos;I)Lnet/minecraft/core/SectionPos;"
        ),
        require = 0
    )
    private SectionPos offlimits$packetSectionPos(ChunkPos chunkPos, int sectionIndex) {
        return SectionPos.of(chunkPos, sectionIndex + Offlimits.INSTANCE.getMinSection());
    }
}
