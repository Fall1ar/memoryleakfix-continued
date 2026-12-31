/*
 * Memory Leak Fix Continued
 * Unofficial fork of Memory Leak Fix by FxMorin (https://github.com/fxmorin/memoryLeakFix).
 * Licensed under LGPL-2.1-only; see LICENSE. Added for the NeoForge build in 2026 by Fall1ar.
 */
package dev.fall1ar.mlfcontinued.neoforge;

import dev.fall1ar.mlfcontinued.config.MlfConfig;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.common.Mod;
import net.neoforged.fml.loading.FMLEnvironment;
import net.neoforged.fml.loading.FMLPaths;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * NeoForge entry point. The fixes themselves are plain mixins shared with the Fabric build, and the
 * {@code /mlf} command is registered by the same command mixin on every loader; this class only loads
 * the config and, on a client, adds the settings screen to the mod list.
 */
@Mod("memoryleakfixcontinued")
public final class NeoForgeEntrypoint {
    public static final String MOD_ID = "memoryleakfixcontinued";
    private static final Logger LOGGER = LoggerFactory.getLogger("Memory Leak Fix Continued");

    public NeoForgeEntrypoint(IEventBus modBus) {
        MlfConfig.load(FMLPaths.CONFIGDIR.get());
        if (FMLEnvironment.getDist() == Dist.CLIENT) {
            NeoForgeClientSetup.registerConfigScreen();
        }
        LOGGER.info("Memory Leak Fix Continued is active (unofficial fork of Memory Leak Fix by FxMorin).");
    }
}
