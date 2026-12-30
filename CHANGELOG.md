# Changelog

This project follows the versioning style of Nightfall: 2.0.0 is the first release of the continuation for a new Minecraft version.

## 2.0.0 — Minecraft 26.4.1 (Fabric) — 2026-12-30

First release of Memory Leak Fix Continued, an unofficial fork of Memory Leak Fix 1.1.5 by FxMorin ported to Minecraft 26.4.1.

### Ported

- Biome temperature cache leak: the per-biome `ThreadLocal` cache in `Biome` is replaced by one bounded per-thread cache (1024 entries) shared by all biomes. Entries remember the biome they were computed for, so two biomes at the same coordinates never share a temperature.
- Crosshair target leak: `Minecraft.crosshairPickEntity` and `Minecraft.hitResult` are cleared at the start of `runTick(boolean)`.

### Removed

- Huge screenshot leak: fixed by Mojang, the old code path no longer exists.
- `TextureUtil.readResource` buffer leak: fixed upstream.
- `TagKey` strong interner: fixed upstream.
- Entity memory leak (MC-260605): fixed in 1.19.4.
- Drowned navigation leak: only affected 1.16.3 – 1.16.5.
- Architectury multi-loader build, the custom mixin config plugin, version annotations and reflection helpers.

### Changed

- Two plain loader projects that share the same mixins: Fabric (root, Fabric Loom 1.20, Fabric Loader 0.20.1+) and NeoForge (`neoforge/`, ModDevGradle 2.0, NeoForge 26.4.1.7-beta). Minecraft 26.4.1, Java 25.
- Separate jars per loader: `memoryleakfix-continued-2.0.0-fabric-26.4.1.jar` and `memoryleakfix-continued-2.0.0-neoforge-26.4.1.jar`.
- New mod id `memoryleakfixcontinued`, new package `dev.fall1ar.mlfcontinued`, new icon and description; the original `LICENSE` (LGPL-2.1-only) is kept unchanged and modified files say so in their headers.
- No Fabric API dependency; tested with Fabric API 0.170.1+26.4.1.
