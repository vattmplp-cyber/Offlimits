package com.blackgear.offlimits.core.mixin.client;

import com.blackgear.offlimits.Offlimits;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;

/**
 * One-shot, opt-in diagnostics for negative-Y client block and collision reads.
 * Enable with -Dofflimits.heightTrace=true. Normal gameplay stays silent.
 */
public final class HeightCollisionTrace {
    private static final boolean ENABLED = Boolean.getBoolean("offlimits.heightTrace");
    private static final BlockPos CONFIGURED_PROBE = new BlockPos(-37, -52, 46);

    private HeightCollisionTrace() {
    }

    public static void inspect(String phase) {
        if (!ENABLED) {
            return;
        }

        Minecraft minecraft = Minecraft.getInstance();
        Level level = minecraft.level;
        Entity player = minecraft.player;
        if (level == null || player == null) {
            Offlimits.LOGGER.info(
                "[HEIGHT TRACE] phase={} unavailable level={} player={}",
                phase,
                level != null,
                player != null
            );
            return;
        }

        inspectBlock(level, player, phase, CONFIGURED_PROBE, "configured-probe");

        if (player.getY() < 0.0D) {
            AABB bounds = player.getBoundingBox();
            BlockPos support = new BlockPos(
                Mth.floor(player.getX()),
                Mth.floor(bounds.minY - 1.0E-3D),
                Mth.floor(player.getZ())
            );
            if (!support.equals(CONFIGURED_PROBE)) {
                inspectBlock(level, player, phase, support, "player-support");
            }

            long collisionShapes = level.getBlockCollisions(player, bounds.inflate(1.0E-3D)).count();
            boolean noCollision = level.noCollision(player, bounds);
            Offlimits.LOGGER.info(
                "[HEIGHT TRACE] phase={} player=({}, {}, {}) bounds={} blockCollisionShapes={} noCollision={}",
                phase,
                player.getX(),
                player.getY(),
                player.getZ(),
                bounds,
                collisionShapes,
                noCollision
            );
        }
    }

    private static void inspectBlock(
        Level level,
        Entity player,
        String phase,
        BlockPos pos,
        String label
    ) {
        BlockState state = level.getBlockState(pos);
        VoxelShape shape = state.getCollisionShape(level, pos, CollisionContext.of(player));
        boolean insideBuildHeight = pos.getY() >= Offlimits.INSTANCE.getMinBuildHeight()
            && pos.getY() < Offlimits.INSTANCE.getMaxBuildHeight();
        boolean loaded = level.hasChunkAt(pos);
        boolean areaLoaded = level.isAreaLoaded(
            pos.getX(), pos.getY(), pos.getZ(),
            pos.getX(), pos.getY(), pos.getZ()
        );

        Offlimits.LOGGER.info(
            "[HEIGHT TRACE] phase={} probe={} pos={} state={} air={} insideBuildHeight={} hasChunkAt={} isAreaLoaded={} shapeEmpty={} shape={}",
            phase,
            label,
            pos,
            state,
            state.isAir(),
            insideBuildHeight,
            loaded,
            areaLoaded,
            shape.isEmpty(),
            shape
        );
    }
}
