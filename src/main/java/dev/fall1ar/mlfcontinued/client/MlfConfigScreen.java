/*
 * Memory Leak Fix Continued
 * Licensed under LGPL-2.1-only; see LICENSE. Added in 2026 by Fall1ar.
 */
package dev.fall1ar.mlfcontinued.client;

import dev.fall1ar.mlfcontinued.config.MlfConfig;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.StringWidget;
import net.minecraft.client.gui.layouts.FrameLayout;
import net.minecraft.client.gui.layouts.LinearLayout;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

/**
 * In-game settings screen for Memory Leak Fix Continued, opened from Mod Menu on Fabric and from the
 * mod list on NeoForge. Every click applies immediately (the mixins read the config on every call) and
 * writes {@code config/memoryleakfix-continued.json}, the same file the {@code /mlf} command edits.
 */
public class MlfConfigScreen extends Screen {
    private static final int BUTTON_WIDTH = 220;
    /** Values the entries button cycles through; the file can still hold any value in range. */
    private static final int[] ENTRIES_PRESETS = {64, 256, 1024, 4096, 16384};

    private final Screen parent;

    public MlfConfigScreen(Screen parent) {
        super(Component.literal("Memory Leak Fix Continued"));
        this.parent = parent;
    }

    @Override
    protected void init() {
        LinearLayout layout = LinearLayout.vertical().spacing(4);
        layout.defaultCellSetting().alignHorizontallyCenter();
        layout.addChild(new StringWidget(this.title, this.font));
        layout.addChild(this.fixButton(MlfConfig.FIX_BIOME_TEMPERATURE_CACHE, "Biome temperature cache fix"));
        layout.addChild(this.fixButton(MlfConfig.FIX_CROSSHAIR_TARGET, "Crosshair target fix"));
        layout.addChild(this.fixButton(MlfConfig.FIX_CHUNK_TYPE_CACHE, "Chunk type cache fix"));
        layout.addChild(this.modeButton());
        layout.addChild(this.evictionButton());
        layout.addChild(this.entriesButton());
        layout.addChild(this.doneButton());
        layout.addChild(new StringWidget(
                Component.literal("Saved to config/" + MlfConfig.FILE_NAME), this.font));
        layout.visitWidgets(this::addRenderableWidget);
        layout.arrangeElements();
        FrameLayout.centerInRectangle(layout, this.getRectangle());
    }

    @Override
    public void onClose() {
        this.minecraft.gui.setScreen(this.parent);
    }

    private Button fixButton(String fix, String label) {
        Button.Builder<?> builder = Button.builder(fixLabel(label, MlfConfig.get().isFixEnabled(fix)), button -> {
            boolean enabled = !MlfConfig.get().isFixEnabled(fix);
            MlfConfig.get().setFixEnabled(fix, enabled);
            MlfConfig.save();
            button.setMessage(fixLabel(label, enabled));
        });
        builder.width(BUTTON_WIDTH);
        return builder.build();
    }

    private Button modeButton() {
        Button.Builder<?> builder = Button.builder(modeLabel(MlfConfig.get().biomeTemperatureCacheMode), button -> {
            MlfConfig config = MlfConfig.get();
            config.biomeTemperatureCacheMode = config.isPerBiomeMode() ? MlfConfig.MODE_SHARED : MlfConfig.MODE_PER_BIOME;
            MlfConfig.save();
            button.setMessage(modeLabel(config.biomeTemperatureCacheMode));
        });
        builder.width(BUTTON_WIDTH);
        return builder.build();
    }

    private Button evictionButton() {
        Button.Builder<?> builder = Button.builder(evictionLabel(MlfConfig.get().biomeTemperatureCacheEviction), button -> {
            MlfConfig config = MlfConfig.get();
            config.biomeTemperatureCacheEviction = config.isLruEviction() ? MlfConfig.EVICTION_FIFO : MlfConfig.EVICTION_LRU;
            MlfConfig.save();
            button.setMessage(evictionLabel(config.biomeTemperatureCacheEviction));
        });
        builder.width(BUTTON_WIDTH);
        return builder.build();
    }

    private Button entriesButton() {
        Button.Builder<?> builder = Button.builder(entriesLabel(MlfConfig.get().biomeTemperatureCacheEntriesPerBiome), button -> {
            MlfConfig config = MlfConfig.get();
            config.biomeTemperatureCacheEntriesPerBiome = nextEntries(config.biomeTemperatureCacheEntriesPerBiome);
            MlfConfig.save();
            button.setMessage(entriesLabel(config.biomeTemperatureCacheEntriesPerBiome));
        });
        builder.width(BUTTON_WIDTH);
        return builder.build();
    }

    private Button doneButton() {
        Button.Builder<?> builder = Button.builder(Component.literal("Done"), button -> this.onClose());
        builder.width(BUTTON_WIDTH);
        return builder.build();
    }

    private static Component fixLabel(String label, boolean enabled) {
        return Component.literal(label + ": " + (enabled ? "ON" : "OFF"));
    }

    private static Component modeLabel(String mode) {
        return Component.literal("Cache mode: " + (MlfConfig.MODE_SHARED.equalsIgnoreCase(mode) ? "shared" : "per-biome"));
    }

    private static Component evictionLabel(String eviction) {
        return Component.literal("Eviction: " + (MlfConfig.EVICTION_LRU.equalsIgnoreCase(eviction) ? "LRU" : "FIFO"));
    }

    private static Component entriesLabel(int entries) {
        return Component.literal("Entries per biome: " + entries);
    }

    private static int nextEntries(int current) {
        for (int preset : ENTRIES_PRESETS) {
            if (preset > current) {
                return preset;
            }
        }
        return ENTRIES_PRESETS[0];
    }
}
