package com.blackgear.offlimits.core.mixin.common.level.chunk;

import com.blackgear.offlimits.Offlimits;
import net.minecraft.core.SectionPos;
import net.minecraft.world.level.chunk.storage.SectionStorage;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Constant;
import org.spongepowered.asm.mixin.injection.ModifyConstant;
import org.spongepowered.asm.mixin.injection.Redirect;

@Mixin(SectionStorage.class)
public class SectionStorageMixin {
    @ModifyConstant(
        method = "readColumn(Lnet/minecraft/world/level/ChunkPos;Lcom/mojang/serialization/DynamicOps;Ljava/lang/Object;)V",
        constant = @Constant(intValue = 16)
    )
    private int offlimits$readColumn(int original) {
        return Offlimits.INSTANCE.getSectionsCount();
    }

    @ModifyConstant(
        method = "writeColumn(Lnet/minecraft/world/level/ChunkPos;Lcom/mojang/serialization/DynamicOps;)Lcom/mojang/serialization/Dynamic;",
        constant = @Constant(intValue = 16)
    )
    private int offlimits$writeColumn(int original) {
        return Offlimits.INSTANCE.getSectionsCount();
    }

    @ModifyConstant(
        method = "flush",
        constant = @Constant(intValue = 16)
    )
    private int offlimits$flush(int original) {
        return Offlimits.INSTANCE.getSectionsCount();
    }

    @Redirect(
        method = {
            "readColumn(Lnet/minecraft/world/level/ChunkPos;Lcom/mojang/serialization/DynamicOps;Ljava/lang/Object;)V",
            "writeColumn(Lnet/minecraft/world/level/ChunkPos;Lcom/mojang/serialization/DynamicOps;)Lcom/mojang/serialization/Dynamic;",
            "flush"
        },
        at = @At(
            value = "INVOKE",
            target = "Lnet/minecraft/core/SectionPos;asLong(III)J"
        ),
        require = 0
    )
    private long offlimits$sectionPos(int x, int sectionY, int z) {
        return SectionPos.asLong(x, sectionY + Offlimits.INSTANCE.getMinSection(), z);
    }
}
