package com.blackgear.offlimits;

import com.blackgear.offlimits.common.utils.HeightLimitAccess;
import com.blackgear.offlimits.common.utils.LightLimitAccess;
import com.blackgear.platform.core.Environment;
import com.blackgear.platform.core.util.config.ModConfig;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

public class Offlimits {
    public static final String MOD_ID = "offlimits";
    public static final Logger LOGGER = LogManager.getLogger(MOD_ID);
    public static final OfflimitsConfig CONFIG = Environment.registerUnsafeConfig(MOD_ID, ModConfig.Type.COMMON, OfflimitsConfig::new);

    // Chunk section coordinates are integral multiples of 16. Normalize the configured
    // value once so every subsystem uses the same lower section boundary.
    public static final int MIN_BUILD_HEIGHT = Math.floorDiv(CONFIG.minBuildHeight.get(), 16) * 16;
    public static final HeightLimitAccess INSTANCE = HeightLimitAccess.of(
        CONFIG.maxBuildHeight.get() - MIN_BUILD_HEIGHT,
        MIN_BUILD_HEIGHT
    );
    public static final LightLimitAccess LIGHT = new LightLimitAccess(INSTANCE);

    public static void bootstrap() {
    }
}
