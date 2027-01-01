package com.blackgear.offlimits.core.forge.mixin.via;

import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.network.Connection;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(ClientPacketListener.class)
public interface ViaBridgeClientPacketListenerAccessor {
    @Accessor("connection")
    Connection offlimits$getConnection();
}
