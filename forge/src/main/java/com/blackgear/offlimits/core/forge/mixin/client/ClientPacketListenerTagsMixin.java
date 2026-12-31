package com.blackgear.offlimits.core.forge.mixin.client;

import com.blackgear.offlimits.Offlimits;
import java.util.Collections;
import java.util.HashMap;
import java.util.Map;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.network.Connection;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.Tag;
import net.minecraft.tags.TagCollection;
import net.minecraft.tags.TagContainer;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.material.Fluid;
import net.minecraftforge.fml.network.NetworkHooks;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

@Mixin(ClientPacketListener.class)
public abstract class ClientPacketListenerTagsMixin {
    @Shadow @Final private Connection connection;

    /**
     * Vanilla/Paper servers do not know about the Platform API's client-side
     * block tag wrappers. Supply empty collections only for missing platform
     * block tags before Forge validates and binds the server's tag packet.
     * Existing server data and every non-platform tag remain unchanged.
     */
    @ModifyVariable(
        method = "handleUpdateTags",
        at = @At("STORE"),
        ordinal = 0,
        require = 0
    )
    private TagContainer offlimits$fillMissingPlatformBlockTags(TagContainer supplied) {
        if (!NetworkHooks.isVanillaConnection(this.connection)) {
            return supplied;
        }

        Map<ResourceLocation, Tag<Block>> blocks = new HashMap<>(supplied.getBlocks().getAllTags());
        boolean changed = false;
        for (Tag.Named<Block> wrapper : BlockTags.getWrappers()) {
            ResourceLocation name = wrapper.getName();
            if ("platform".equals(name.getNamespace()) && !blocks.containsKey(name)) {
                blocks.put(name, Tag.fromSet(Collections.<Block>emptySet()));
                changed = true;
            }
        }
        if (!changed) {
            return supplied;
        }

        TagCollection<Block> blockTags = TagCollection.of(blocks);
        return TagContainer.of(
            blockTags,
            supplied.getItems(),
            supplied.getFluids(),
            supplied.getEntityTypes()
        );
    }
}
