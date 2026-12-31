package com.blackgear.offlimits.core.mixin.client;

import com.blackgear.offlimits.Offlimits;
import net.minecraft.client.multiplayer.ClientChunkCache;
import net.minecraft.core.SectionPos;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyArg;

/**
 * ClientChunkCache iterates the zero-based LevelChunk section array after a
 * chunk packet is read. The light engine, however, is keyed by absolute world
 * section coordinates. Convert the array slot back to section Y here.
 */
@Mixin(ClientChunkCache.class)
public abstract class ClientChunkCacheMixin {
    @ModifyArg(
        method = "replaceWithPacketData",
        at = @At(
            value = "INVOKE",
            target = "Lnet/minecraft/core/SectionPos;of(III)Lnet/minecraft/core/SectionPos;"
        ),
        index = 1
    )
    private int offlimits$lightSectionY(int sectionIndex) {
        return Offlimits.INSTANCE.getSectionYFromSectionIndex(sectionIndex);
    }
}
