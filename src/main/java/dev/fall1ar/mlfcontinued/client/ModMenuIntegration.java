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
 */
public final class ModMenuIntegration implements ModMenuApi {
    @Override
    public ConfigScreenFactory<?> getModConfigScreenFactory() {
        return (ConfigScreenFactory<MlfConfigScreen>) parent -> new MlfConfigScreen(parent);
    }
}
