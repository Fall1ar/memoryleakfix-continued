/*
 * Memory Leak Fix Continued
 * Licensed under LGPL-2.1-only; see LICENSE. Added for the NeoForge build in 2026 by Fall1ar.
 */
package dev.fall1ar.mlfcontinued.neoforge;

import dev.fall1ar.mlfcontinued.client.MlfConfigScreen;
import net.neoforged.fml.ModLoadingContext;
import net.neoforged.neoforge.client.gui.IConfigScreenFactory;

/**
 * Client-only registration, kept in its own class so the dedicated server never touches client
 * classes: adds the settings screen to the mod list on NeoForge.
 */
final class NeoForgeClientSetup {
    private NeoForgeClientSetup() {
    }

    static void registerConfigScreen() {
        ModLoadingContext.get().registerExtensionPoint(IConfigScreenFactory.class,
                () -> (container, parent) -> new MlfConfigScreen(parent));
    }
}
