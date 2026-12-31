/*
 * Memory Leak Fix Continued
 * Licensed under LGPL-2.1-only; see LICENSE. Added for the Forge build in 2026 by Fall1ar.
 */
package dev.fall1ar.mlfcontinued.forge;

import dev.fall1ar.mlfcontinued.client.MlfConfigScreen;
import net.minecraftforge.client.ConfigScreenHandler;
import net.minecraftforge.fml.ModLoadingContext;

/**
 * Client-only registration, kept in its own class so the dedicated server never touches client
 * classes: adds the settings screen to the mods screen on Forge.
 */
final class ForgeClientSetup {
    private ForgeClientSetup() {
    }

    static void registerConfigScreen() {
        ModLoadingContext.get().<ConfigScreenHandler.ConfigScreenFactory>registerExtensionPoint(
                ConfigScreenHandler.ConfigScreenFactory.class,
                () -> new ConfigScreenHandler.ConfigScreenFactory(parent -> new MlfConfigScreen(parent)));
    }
}
