package com.blackgear.offlimits.core.forge.mixin.client;

import com.google.common.collect.ImmutableMap;
import java.util.Collections;
import java.util.HashMap;
import java.util.Map;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.core.Registry;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.ITag;
import net.minecraft.tags.ITagCollection;
import net.minecraft.tags.ITagCollectionSupplier;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.material.Fluid;
import net.minecraftforge.fml.network.NetworkHooks;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

@Mixin(ClientPacketListener.class)
public abstract class ClientPacketListenerTagsMixin {
    /**
     * Vanilla/Paper servers do not know about the Platform API's client-side
     * block tag wrappers. Supply empty collections for only those missing
     * wrappers before Forge validates and binds the server's tags. Existing
     * server-supplied tag data and every non-platform tag remain untouched.
     */
    @ModifyVariable(
        method = "handleUpdateTags",
        at = @At("STORE"),
        ordinal = 0,
        require = 0
    )
    private ITagCollectionSupplier offlimits$fillMissingPlatformBlockTags(ITagCollectionSupplier supplied) {
        ClientPacketListener listener = (ClientPacketListener) (Object) this;
        if (!NetworkHooks.isVanillaConnection(listener.getConnection())) {
            return supplied;
        }

        Map<ResourceLocation, ITag<Block>> blocks = new HashMap<>(supplied.getBlocks().getAllTags());
        boolean changed = false;
        for (ITag.INamedTag<Block> wrapper : BlockTags.getWrappers()) {
            ResourceLocation name = wrapper.getName();
            if ("platform".equals(name.getNamespace()) && !blocks.containsKey(name)) {
                blocks.put(name, ITag.fromSet(Collections.<Block>emptySet()));
                changed = true;
            }
        }
        if (!changed) {
            return supplied;
        }

        ITagCollection<Block> blockTags = ITagCollection.of(blocks);
        return new ITagCollectionSupplier() {
            @Override
            public ITagCollection<Block> getBlocks() {
                return blockTags;
            }

            @Override
            public ITagCollection<Item> getItems() {
                return supplied.getItems();
            }

            @Override
            public ITagCollection<Fluid> getFluids() {
                return supplied.getFluids();
            }

            @Override
            public ITagCollection<EntityType<?>> getEntityTypes() {
                return supplied.getEntityTypes();
            }

            @Override
            public Map<ResourceLocation, ITagCollection<?>> getCustomTagTypes() {
                return supplied.getCustomTagTypes();
            }
        };
    }
}
