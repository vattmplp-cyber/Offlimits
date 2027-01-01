package com.blackgear.offlimits.core.forge.compat.via;

import java.lang.reflect.Field;
import java.util.List;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;
import org.objectweb.asm.tree.ClassNode;
import org.spongepowered.asm.mixin.extensibility.IMixinConfigPlugin;
import org.spongepowered.asm.mixin.extensibility.IMixinInfo;

/**
 * ViaForge is optional. The protocol classes are detected as resources so this
 * plugin never defines a target class before Mixin has a chance to transform it.
 *
 * ViaBackwards before 5.12.0 uses a repeating platform task for PLAYER_INPUT
 * and CLIENT_TICK_END. That implementation is not synchronized with the
 * Minecraft client tick, so the movement compatibility mixins replace it.
 */
public final class ViaBridgeMixinPlugin implements IMixinConfigPlugin {
    private static final Logger LOGGER = LogManager.getLogger("offlimits");
    private static final String VIA_BACKWARDS_TARGET_RESOURCE =
        "com/viaversion/viabackwards/protocol/v1_17to1_16_4/rewriter/BlockItemPacketRewriter1_17.class";
    private static final String VIAFORGE_TARGET_RESOURCE =
        "com/viaversion/viaforge/common/ViaForgeCommon.class";
    private static final String VIA_BACKWARDS_VERSION_CLASS =
        "com.viaversion.viabackwards.utils.VersionInfo";

    private boolean viaBackwardsPresent;
    private boolean legacyMovementFixRequired;

    @Override
    public void onLoad(String mixinPackage) {
        ClassLoader loader = ViaBridgeMixinPlugin.class.getClassLoader();
        this.viaBackwardsPresent = resourcePresent(loader, VIA_BACKWARDS_TARGET_RESOURCE)
            && resourcePresent(loader, VIAFORGE_TARGET_RESOURCE);

        if (!this.viaBackwardsPresent) {
            ClassLoader contextClassLoader = Thread.currentThread().getContextClassLoader();
            if (contextClassLoader != loader) {
                loader = contextClassLoader;
                this.viaBackwardsPresent = resourcePresent(loader, VIA_BACKWARDS_TARGET_RESOURCE)
                    && resourcePresent(loader, VIAFORGE_TARGET_RESOURCE);
            }
        }

        if (this.viaBackwardsPresent) {
            String version = readViaBackwardsVersion(loader);
            this.legacyMovementFixRequired = version == null || compareVersions(version, "5.12.0") < 0;
            LOGGER.info(
                "[VIA BRIDGE] ViaForge bridge active; ViaBackwards={} movementCompatibility={}",
                version == null ? "unknown" : version,
                this.legacyMovementFixRequired
            );
        }
    }

    @Override
    public String getRefMapperConfig() {
        return null;
    }

    @Override
    public boolean shouldApplyMixin(String targetClassName, String mixinClassName) {
        if (!this.viaBackwardsPresent) {
            return false;
        }
        return !isMovementFixMixin(mixinClassName) || this.legacyMovementFixRequired;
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

    private static boolean isMovementFixMixin(String mixinClassName) {
        return mixinClassName.endsWith("ViaBridgePlayerMovementMixin")
            || mixinClassName.endsWith("ViaBridgeMinecraftTickMixin")
            || mixinClassName.endsWith("ViaBridgePlayerPacketsTickTaskMixin")
            || mixinClassName.endsWith("ViaBridgeEntityPacketRewriterMixin")
            || mixinClassName.endsWith("ViaBridgeClientPacketListenerAccessor")
            || mixinClassName.endsWith("ViaBridgeConnectionAccessor")
            || mixinClassName.endsWith("ViaBridgeLocalPlayerAccessor")
            || mixinClassName.endsWith("ViaBridgeEntityAccessor");
    }

    private static boolean resourcePresent(ClassLoader classLoader, String resource) {
        return classLoader != null && classLoader.getResource(resource) != null;
    }

    private static String readViaBackwardsVersion(ClassLoader classLoader) {
        if (classLoader == null) {
            return null;
        }
        try {
            Class<?> info = Class.forName(VIA_BACKWARDS_VERSION_CLASS, false, classLoader);
            Field field = info.getField("VERSION");
            Object value = field.get(null);
            return value == null ? null : value.toString();
        } catch (Throwable ignored) {
            return null;
        }
    }

    private static int compareVersions(String left, String right) {
        String[] a = left.split("[.-]");
        String[] b = right.split("[.-]");
        for (int i = 0; i < 3; i++) {
            int av = versionPart(a, i);
            int bv = versionPart(b, i);
            if (av != bv) {
                return av < bv ? -1 : 1;
            }
        }
        return 0;
    }

    private static int versionPart(String[] parts, int index) {
        if (index >= parts.length) {
            return 0;
        }
        String value = parts[index].replaceAll("[^0-9].*$", "");
        if (value.isEmpty()) {
            return 0;
        }
        try {
            return Integer.parseInt(value);
        } catch (NumberFormatException ignored) {
            return 0;
        }
    }
}
