/*
 * Memory Leak Fix Continued
 * Unofficial fork of Memory Leak Fix by FxMorin (https://github.com/fxmorin/memoryLeakFix).
 * Licensed under LGPL-2.1-only; see LICENSE. Modified for Minecraft 26.4.1 in 2026 by Fall1ar.
 */
package dev.fall1ar.mlfcontinued;

import dev.fall1ar.mlfcontinued.config.MlfConfig;
import net.fabricmc.api.ModInitializer;
import net.fabricmc.loader.api.FabricLoader;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public final class MemoryLeakFixContinued implements ModInitializer {

    public static final String MOD_ID = "memoryleakfixcontinued";
    public static final Logger LOGGER = LoggerFactory.getLogger("Memory Leak Fix Continued");

    @Override
    public void onInitialize() {
        MlfConfig.load(FabricLoader.getInstance().getConfigDir());
        LOGGER.info("Memory Leak Fix Continued is active (unofficial fork of Memory Leak Fix by FxMorin).");
    }
}
