package com.blackgear.offlimits.core.forge.mixin.via;

import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(Entity.class)
public interface ViaBridgeEntityAccessor {
    @Accessor("horizontalCollision")
    boolean offlimits$isHorizontalCollision();
}
