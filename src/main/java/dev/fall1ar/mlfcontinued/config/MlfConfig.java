/*
 * Memory Leak Fix Continued
 * Unofficial fork of Memory Leak Fix by FxMorin (https://github.com/fxmorin/memoryLeakFix).
 * Licensed under LGPL-2.1-only; see LICENSE. Added in 2026 by Fall1ar.
 */
package dev.fall1ar.mlfcontinued.config;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.IOException;
import java.io.Reader;
import java.io.Writer;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

/**
 * Configuration of Memory Leak Fix Continued, stored as {@code config/memoryleakfix-continued.json}.
 *
 * <p>The file is created with the defaults on first launch. Every fix can be switched off separately;
 * mixins read the values on every call, so a change takes effect after a game restart (the file is
 * read once when the mod is initialised).
 *
 * <p>Until {@link #load(Path)} runs, the defaults (all fixes on) are used, so a mixin that fires
 * before the mod entrypoint still behaves like the released defaults.
 */
public final class MlfConfig {
    public static final String FILE_NAME = "memoryleakfix-continued.json";
    private static final Logger LOGGER = LoggerFactory.getLogger("Memory Leak Fix Continued");
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().disableHtmlEscaping().create();
    private static final MlfConfig DEFAULTS = new MlfConfig();

    private static volatile MlfConfig instance = DEFAULTS;

    /** Turn the biome temperature cache fix on or off. */
    public boolean fixBiomeTemperatureCache = true;

    /** Turn the stale crosshair target fix on or off. */
    public boolean fixCrosshairTarget = true;

    /**
     * How cached biome temperatures are kept:
     * <ul>
     *   <li>{@code "per-biome"} (default) - a weak-keyed map per biome, so the cache of a biome is
     *       released as soon as the biome itself is unloaded; the hit rate matches vanilla because every
     *       biome keeps its own entries.</li>
     *   <li>{@code "shared"} - the 2.0.0 behaviour: one small map per thread shared by all biomes, with
     *       a biome identity check on every hit. Lowest memory, but biomes evict each other's entries.</li>
     * </ul>
     */
    public String biomeTemperatureCacheMode = "per-biome";

    /** Maximum number of cached positions per biome ({@code per-biome}) or in total ({@code shared}). */
    public int biomeTemperatureCacheEntriesPerBiome = 1024;

    /**
     * Eviction order inside a cache: {@code "fifo"} (default) drops the oldest inserted position like
     * vanilla, {@code "lru"} keeps recently reused positions and drops the least recently used one.
     * Measurements on a real 26.4.1 world (docs/CACHE.md) showed FIFO and LRU have the same hit rate
     * for random and local access; on a scan of more positions than the cache holds LRU thrashes (0 %
     * hits) while FIFO keeps some hits, so FIFO stays the default.
     */
    public String biomeTemperatureCacheEviction = "fifo";

    private MlfConfig() {
    }

    public static MlfConfig get() {
        return instance;
    }

    public boolean isPerBiomeMode() {
        return !"shared".equalsIgnoreCase(biomeTemperatureCacheMode);
    }

    public boolean isLruEviction() {
        return "lru".equalsIgnoreCase(biomeTemperatureCacheEviction);
    }

    public int cacheEntries() {
        return biomeTemperatureCacheEntriesPerBiome;
    }

    /**
     * Reads the config from {@code <configDir>/memoryleakfix-continued.json}, creating the file with
     * defaults when it does not exist yet. Broken files fall back to the defaults and are rewritten.
     */
    public static synchronized void load(Path configDir) {
        Path file = configDir.resolve(FILE_NAME);
        MlfConfig loaded = new MlfConfig();
        boolean rewrite = false;
        try {
            Files.createDirectories(configDir);
            if (Files.exists(file)) {
                try (Reader reader = Files.newBufferedReader(file, StandardCharsets.UTF_8)) {
                    MlfConfig parsed = GSON.fromJson(reader, MlfConfig.class);
                    if (parsed != null) {
                        loaded = parsed;
                    }
                } catch (Exception e) {
                    LOGGER.warn("Could not parse {}; rewriting it with defaults: {}", file, e.toString());
                    rewrite = true;
                }
            } else {
                rewrite = true;
            }
            if (loaded.sanitize()) {
                rewrite = true;
            }
            if (rewrite) {
                try (Writer writer = Files.newBufferedWriter(file, StandardCharsets.UTF_8)) {
                    GSON.toJson(loaded, writer);
                    writer.write(System.lineSeparator());
                }
            }
            instance = loaded;
            LOGGER.info("Config {}: {}", file, loaded.summary());
        } catch (IOException e) {
            LOGGER.warn("Could not read or write {}; using defaults ({}): {}", file, loaded.summary(), e.toString());
            loaded.sanitize();
            instance = loaded;
        }
    }

    /** Clamps values into their valid ranges. Returns {@code true} if anything had to be corrected. */
    private boolean sanitize() {
        boolean changed = false;
        if (biomeTemperatureCacheMode == null || !(biomeTemperatureCacheMode.equalsIgnoreCase("per-biome")
                || biomeTemperatureCacheMode.equalsIgnoreCase("shared"))) {
            biomeTemperatureCacheMode = "per-biome";
            changed = true;
        } else if (!biomeTemperatureCacheMode.equals(biomeTemperatureCacheMode.toLowerCase())) {
            biomeTemperatureCacheMode = biomeTemperatureCacheMode.toLowerCase();
            changed = true;
        }
        if (biomeTemperatureCacheEviction == null || !(biomeTemperatureCacheEviction.equalsIgnoreCase("lru")
                || biomeTemperatureCacheEviction.equalsIgnoreCase("fifo"))) {
            biomeTemperatureCacheEviction = "fifo";
            changed = true;
        } else if (!biomeTemperatureCacheEviction.equals(biomeTemperatureCacheEviction.toLowerCase())) {
            biomeTemperatureCacheEviction = biomeTemperatureCacheEviction.toLowerCase();
            changed = true;
        }
        int clamped = Math.max(16, Math.min(biomeTemperatureCacheEntriesPerBiome, 65536));
        if (clamped != biomeTemperatureCacheEntriesPerBiome) {
            biomeTemperatureCacheEntriesPerBiome = clamped;
            changed = true;
        }
        return changed;
    }

    public String summary() {
        return "fixBiomeTemperatureCache=" + fixBiomeTemperatureCache
                + ", fixCrosshairTarget=" + fixCrosshairTarget
                + ", biomeTemperatureCache=" + biomeTemperatureCacheMode
                + "(" + biomeTemperatureCacheEntriesPerBiome + ", " + biomeTemperatureCacheEviction + ")";
    }
}
