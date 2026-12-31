/*
 * Memory Leak Fix Continued
 * Unofficial fork of Memory Leak Fix by FxMorin (https://github.com/fxmorin/memoryLeakFix).
 * Licensed under LGPL-2.1-only; see LICENSE. Added for the Forge build in 2026 by Fall1ar.
 */
package dev.fall1ar.mlfcontinued.forge;

import dev.fall1ar.mlfcontinued.command.MlfCommand;
import dev.fall1ar.mlfcontinued.config.MlfConfig;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.RegisterCommandsEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.loading.FMLEnvironment;
import net.minecraftforge.fml.loading.FMLPaths;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Forge entry point. The fixes are mixins in {@code dev.fall1ar.mlfcontinued.forge.mixin}, which use
 * the SRG member names of the Forge 1.20.1 runtime directly (see the Forge section of
 * docs/BACKPORTS.md), so no refmap is needed. Unlike the other builds, the {@code /mlf} command is
 * registered from {@code RegisterCommandsEvent}; on a client the settings screen is added to the mods
 * screen.
 */
@Mod(MemoryLeakFixContinuedForge.MOD_ID)
public final class MemoryLeakFixContinuedForge {
    public static final String MOD_ID = "memoryleakfixcontinued";
    private static final Logger LOGGER = LoggerFactory.getLogger("Memory Leak Fix Continued");

    public MemoryLeakFixContinuedForge() {
        MlfConfig.load(FMLPaths.CONFIGDIR.get());
        MinecraftForge.EVENT_BUS.addListener((RegisterCommandsEvent event) ->
                MlfCommand.register(event.getDispatcher()));
        if (FMLEnvironment.dist == Dist.CLIENT) {
            ForgeClientSetup.registerConfigScreen();
        }
        LOGGER.info("Memory Leak Fix Continued is active (unofficial fork of Memory Leak Fix by FxMorin).");
    }
}
