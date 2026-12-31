package com.blackgear.offlimits.core.mixin.common.level.chunk;

import com.blackgear.offlimits.Offlimits;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.level.chunk.LevelChunkSection;
import net.minecraft.world.level.chunk.storage.ChunkSerializer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Constant;
import org.spongepowered.asm.mixin.injection.ModifyArg;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.ModifyConstant;
import org.spongepowered.asm.mixin.injection.Redirect;

@Mixin(ChunkSerializer.class)
public class ChunkSerializerMixin {
    @ModifyConstant(
        method = "read",
        constant = @Constant(intValue = 16)
    )
    private static int offlimits$read(int original) {
        return Offlimits.INSTANCE.getSectionsCount();
    }

    @ModifyConstant(
        method = "write",
        constant = @Constant(intValue = 17)
    )
    private static int offlimits$write(int original) {
        return Offlimits.LIGHT.getLightSectionCount();
    }

    // NBT section Y is a signed section coordinate. Convert it to the zero-based
    // array slot expected by the serializer, then restore the absolute Y for the
    // LevelChunkSection constructor.
    @Redirect(
        method = "read",
        at = @At(
            value = "INVOKE",
            target = "Lnet/minecraft/nbt/CompoundTag;getByte(Ljava/lang/String;)B"
        ),
        require = 0
    )
    private static byte offlimits$readSectionY(CompoundTag tag, String key) {
        byte sectionY = tag.getByte(key);
        return "Y".equals(key)
            ? (byte) (sectionY - Offlimits.INSTANCE.getMinSection())
            : sectionY;
    }


    @Redirect(
        method = "write",
        at = @At(
            value = "INVOKE",
            target = "Lnet/minecraft/nbt/CompoundTag;putByte(Ljava/lang/String;B)V"
        ),
        require = 0
    )
    private static void offlimits$writeSectionY(CompoundTag tag, String key, byte sectionY) {
        tag.putByte(key, "Y".equals(key)
            ? (byte) (sectionY + Offlimits.INSTANCE.getMinSection())
            : sectionY);
    }

    @ModifyArg(
        method = "read",
        at = @At(
            value = "INVOKE",
            target = "Lnet/minecraft/world/level/chunk/LevelChunkSection;<init>(I)V"
        ),
        index = 0,
        require = 0
    )
    private static int offlimits$sectionBottom(int y) {
        return y + Offlimits.INSTANCE.getMinBuildHeight();
    }
}
