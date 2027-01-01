package com.blackgear.offlimits.core.forge.compat.via;

import java.util.List;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;
import org.objectweb.asm.tree.ClassNode;
import org.spongepowered.asm.mixin.extensibility.IMixinConfigPlugin;
import org.spongepowered.asm.mixin.extensibility.IMixinInfo;

/**
 * ViaForge is optional. Detect its ViaBackwards target through resource
 * lookup only: resolving the target Class would define it in ModLauncher's
 * transforming classloader before Mixin has a chance to transform it.
 */
public final class ViaBridgeMixinPlugin implements IMixinConfigPlugin {
    private static final Logger LOGGER = LogManager.getLogger("offlimits");
    private static final String VIA_BACKWARDS_TARGET_RESOURCE =
        "com/viaversion/viabackwards/protocol/v1_17to1_16_4/rewriter/BlockItemPacketRewriter1_17.class";

    private boolean viaBackwardsPresent;

    @Override
    public void onLoad(String mixinPackage) {
        this.viaBackwardsPresent = resourcePresent(ViaBridgeMixinPlugin.class.getClassLoader());
        if (!this.viaBackwardsPresent) {
            ClassLoader contextClassLoader = Thread.currentThread().getContextClassLoader();
            if (contextClassLoader != ViaBridgeMixinPlugin.class.getClassLoader()) {
                this.viaBackwardsPresent = resourcePresent(contextClassLoader);
            }
        }

        if (this.viaBackwardsPresent) {
            LOGGER.info("[VIA BRIDGE] ViaForge bridge active");
        }
    }

    @Override
    public String getRefMapperConfig() {
        return null;
    }

    @Override
    public boolean shouldApplyMixin(String targetClassName, String mixinClassName) {
        return this.viaBackwardsPresent;
    }

    @Override
    public void acceptTargets(java.util.Set<String> myTargets, java.util.Set<String> otherTargets) {
    }

    @Override
    public List<String> getMixins() {
        return null;
    }

    @Override
    public void preApply(String targetClassName, ClassNode targetClass, String mixinClassName, IMixinInfo mixinInfo) {
    }

    @Override
    public void postApply(String targetClassName, ClassNode targetClass, String mixinClassName, IMixinInfo mixinInfo) {
    }

    private static boolean resourcePresent(ClassLoader classLoader) {
        return classLoader != null
            && classLoader.getResource(VIA_BACKWARDS_TARGET_RESOURCE) != null;
    }
}
