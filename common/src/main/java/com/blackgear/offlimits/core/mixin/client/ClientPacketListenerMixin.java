package com.blackgear.offlimits.core.mixin.client;

import com.blackgear.offlimits.Offlimits;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.core.SectionPos;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Constant;
import org.spongepowered.asm.mixin.injection.ModifyConstant;
import org.spongepowered.asm.mixin.injection.Redirect;

@Mixin(ClientPacketListener.class)
public class ClientPacketListenerMixin {
    @ModifyConstant(
        method = "readSectionList",
        constant = @Constant(intValue = 18),
        require = 0
    )
    private int offlimits$lightSectionCount(int original) {
        return Offlimits.LIGHT.getLightSectionCount();
    }

    @Redirect(
        method = "readSectionList",
        at = @At(
            value = "INVOKE",
            target = "Lnet/minecraft/core/SectionPos;asLong(III)J"
        ),
        require = 0
    )
    private long offlimits$lightSectionPosition(int x, int sectionY, int z) {
        return SectionPos.asLong(x, sectionY + Offlimits.INSTANCE.getMinSection(), z);
    }
}
