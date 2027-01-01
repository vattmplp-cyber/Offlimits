package com.blackgear.offlimits.core.forge.mixin.via;

import net.minecraft.client.player.Input;
import net.minecraft.client.player.LocalPlayer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(LocalPlayer.class)
public interface ViaBridgeLocalPlayerAccessor {
    @Accessor("input")
    Input offlimits$getInput();
}
