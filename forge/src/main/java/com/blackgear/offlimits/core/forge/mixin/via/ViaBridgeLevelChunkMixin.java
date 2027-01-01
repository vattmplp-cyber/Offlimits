package com.blackgear.offlimits.core.forge.mixin.via;

import com.blackgear.offlimits.core.forge.compat.via.ViaForgeBridge;

import net.minecraft.world.level.chunk.LevelChunk;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * The chunk is fully decoded and installed by Offlimits' replaceWithPacketData
 * overwrite at this point; this injection therefore runs on the client thread.
 */
@Mixin(LevelChunk.class)
public abstract class ViaBridgeLevelChunkMixin {
    @Inject(
        method = "replaceWithPacketData(Lnet/minecraft/world/level/chunk/ChunkBiomeContainer;Lnet/minecraft/network/FriendlyByteBuf;Lnet/minecraft/nbt/CompoundTag;I)V",
        at = @At("TAIL")
    )
    private void offlimits$applyExtraSections(
        net.minecraft.world.level.chunk.ChunkBiomeContainer biomes,
        net.minecraft.network.FriendlyByteBuf buffer,
        net.minecraft.nbt.CompoundTag tag,
        int sectionMask,
        CallbackInfo ci
    ) {
        ViaForgeBridge.queuePendingChunkApply((LevelChunk) (Object) this, sectionMask);
    }
}
