/*
 * Memory Leak Fix Continued
 * Licensed under LGPL-2.1-only; see LICENSE. Added in 2026 by Fall1ar.
 */
package dev.fall1ar.mlfcontinued.client;

import com.terraformersmc.modmenu.api.ConfigScreenFactory;
import com.terraformersmc.modmenu.api.ModMenuApi;

/**
 * Adds the settings button to the mod list when Mod Menu is installed. Listed under the
 * {@code modmenu} entrypoint in {@code fabric.mod.json}; nothing here is loaded without Mod Menu.
 * The NeoForge 1.21.1 and Forge 1.20.1 builds do not compile this class.
 */
public final class ModMenuIntegration implements ModMenuApi {
    @Override
    public ConfigScreenFactory<?> getModConfigScreenFactory() {
        return (ConfigScreenFactory<MlfConfigScreen>) parent -> new MlfConfigScreen(parent);
    }
}
