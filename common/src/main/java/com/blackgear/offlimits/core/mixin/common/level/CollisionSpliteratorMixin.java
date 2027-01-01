package com.blackgear.offlimits.core.mixin.common.level;

import net.minecraft.world.level.CollisionSpliterator;
import org.spongepowered.asm.mixin.Mixin;

/**
 * Marker mixin for the 1.16.5 collision path.
 *
 * CollisionSpliterator constructs Cursor3D from the queried entity AABB:
 * floor(minY) - 1 through floor(maxY) + 1. Its collisionCheck method advances
 * that finite cursor until advance() returns false; it has no fixed 0/255/256
 * build-height sentinels. Negative-Y access is provided by Level/LevelReader,
 * so modifying arbitrary integer constants in collisionCheck is unnecessary
 * and risks changing cursor-control logic if the bytecode changes.
 */
@Mixin(CollisionSpliterator.class)
public abstract class CollisionSpliteratorMixin {
}
