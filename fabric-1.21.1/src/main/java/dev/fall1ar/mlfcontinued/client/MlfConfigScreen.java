/*
 * Memory Leak Fix Continued
 * Licensed under LGPL-2.1-only; see LICENSE. Added in 2026 by Fall1ar.
 */
package dev.fall1ar.mlfcontinued.client;

import dev.fall1ar.mlfcontinued.config.MlfConfig;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

/**
 * In-game settings screen for Memory Leak Fix Continued on 1.20.1 and 1.21.1, opened from Mod Menu
 * on Fabric, from the mod list on NeoForge 1.21.1 and from the mods screen on Forge 1.20.1. Every
 * click applies immediately (the mixins read the config on every call) and writes
 * {@code config/memoryleakfix-continued.json}, the same file the {@code /mlf} command edits.
 */
public class MlfConfigScreen extends Screen {
    private static final int BUTTON_WIDTH = 220;
    private static final int BUTTON_HEIGHT = 20;
    private static final int ROW_HEIGHT = 24;
    private static final int ROWS = 7;
    /** Values the entries button cycles through; the file can still hold any value in range. */
    private static final int[] ENTRIES_PRESETS = {64, 256, 1024, 4096, 16384};

    private final Screen parent;

    public MlfConfigScreen(Screen parent) {
        super(Component.literal("Memory Leak Fix Continued"));
        this.parent = parent;
    }

    @Override
    protected void init() {
        int x = (this.width - BUTTON_WIDTH) / 2;
        int y = Math.max(30, (this.height - ROWS * ROW_HEIGHT) / 2);
        this.addRenderableWidget(this.fixButton(MlfConfig.FIX_BIOME_TEMPERATURE_CACHE,
                "Biome temperature cache fix", x, y));
        y += ROW_HEIGHT;
        this.addRenderableWidget(this.fixButton(MlfConfig.FIX_CROSSHAIR_TARGET, "Crosshair target fix", x, y));
        y += ROW_HEIGHT;
        this.addRenderableWidget(this.fixButton(MlfConfig.FIX_CHUNK_TYPE_CACHE, "Chunk type cache fix", x, y));
        y += ROW_HEIGHT;
        this.addRenderableWidget(this.modeButton(x, y));
        y += ROW_HEIGHT;
        this.addRenderableWidget(this.evictionButton(x, y));
        y += ROW_HEIGHT;
        this.addRenderableWidget(this.entriesButton(x, y));
        y += ROW_HEIGHT;
        this.addRenderableWidget(Button.builder(Component.literal("Done"), button -> this.onClose())
                .bounds(x, y, BUTTON_WIDTH, BUTTON_HEIGHT).build());
    }

    @Override
    public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        super.render(graphics, mouseX, mouseY, partialTick);
        graphics.drawCenteredString(this.font, this.title, this.width / 2, 12, 0xFFFFFF);
        graphics.drawCenteredString(this.font, Component.literal("Saved to config/" + MlfConfig.FILE_NAME),
                this.width / 2, this.height - 16, 0xA0A0A0);
    }

    @Override
    public void onClose() {
        this.minecraft.setScreen(this.parent);
    }

    private Button fixButton(String fix, String label, int x, int y) {
        return Button.builder(fixLabel(label, MlfConfig.get().isFixEnabled(fix)), button -> {
            boolean enabled = !MlfConfig.get().isFixEnabled(fix);
            MlfConfig.get().setFixEnabled(fix, enabled);
            MlfConfig.save();
            button.setMessage(fixLabel(label, enabled));
        }).bounds(x, y, BUTTON_WIDTH, BUTTON_HEIGHT).build();
    }

    private Button modeButton(int x, int y) {
        return Button.builder(modeLabel(MlfConfig.get().biomeTemperatureCacheMode), button -> {
            MlfConfig config = MlfConfig.get();
            config.biomeTemperatureCacheMode = config.isPerBiomeMode() ? MlfConfig.MODE_SHARED : MlfConfig.MODE_PER_BIOME;
            MlfConfig.save();
            button.setMessage(modeLabel(config.biomeTemperatureCacheMode));
        }).bounds(x, y, BUTTON_WIDTH, BUTTON_HEIGHT).build();
    }

    private Button evictionButton(int x, int y) {
        return Button.builder(evictionLabel(MlfConfig.get().biomeTemperatureCacheEviction), button -> {
            MlfConfig config = MlfConfig.get();
            config.biomeTemperatureCacheEviction = config.isLruEviction() ? MlfConfig.EVICTION_FIFO : MlfConfig.EVICTION_LRU;
            MlfConfig.save();
            button.setMessage(evictionLabel(config.biomeTemperatureCacheEviction));
        }).bounds(x, y, BUTTON_WIDTH, BUTTON_HEIGHT).build();
    }

    private Button entriesButton(int x, int y) {
        return Button.builder(entriesLabel(MlfConfig.get().biomeTemperatureCacheEntriesPerBiome), button -> {
            MlfConfig config = MlfConfig.get();
            config.biomeTemperatureCacheEntriesPerBiome = nextEntries(config.biomeTemperatureCacheEntriesPerBiome);
            MlfConfig.save();
            button.setMessage(entriesLabel(config.biomeTemperatureCacheEntriesPerBiome));
        }).bounds(x, y, BUTTON_WIDTH, BUTTON_HEIGHT).build();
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
