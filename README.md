# Memory Leak Fix Continued

**Unofficial fork of [Memory Leak Fix](https://github.com/fxmorin/memoryLeakFix) by FxMorin, ported to Minecraft 26.4.1 (Fabric and NeoForge).**
This project is not affiliated with, sponsored by or endorsed by the original author. The original mod is archived and was last updated for Minecraft 1.20.4; this fork keeps the fixes that are still needed on current Minecraft versions.

## What this mod fixes

Memory Leak Fix contained seven fixes. On Minecraft 26.4.1 only two of the original leaks are still there, and those are the two this fork implements:

| Leak | In 26.4.1 | In this fork |
| --- | --- | --- |
| Per-biome temperature cache (a `ThreadLocal` map held by every `Biome` instance) | Still present | Fixed, reimplemented (see below) |
| Stale crosshair target entity / hit result kept in `Minecraft` after the target is gone | Still present | Fixed, adapted to `runTick` |
| Huge screenshot buffer never freed | Fixed by Mojang (new screenshot code) | Removed |
| `TextureUtil.readResource` buffer leak on exception | Fixed upstream | Removed |
| `TagKey` strong interner (1.18.2 only) | Fixed upstream (weak interner) | Removed |
| Entity memory leak (MC-260605, up to 1.19.3) | Fixed in 1.19.4 | Removed |
| Drowned navigation leak (1.16.3 – 1.16.5 only) | Not applicable since 1.16.5 | Removed |

A per-fix audit with the classes and methods that were checked is in [docs/AUDIT.md](docs/AUDIT.md).

## What changed compared with the original

- **Minecraft 26.4.1, Java 25, Fabric and NeoForge.** The Architectury 11 build (common / fabric / forge) was replaced with two plain projects that share the same mixin sources: a Fabric project in the repository root (Fabric Loom 1.20, Fabric Loader 0.20.1) and a NeoForge project in `neoforge/` (ModDevGradle 2.0, NeoForge 26.4.1.7-beta).
- **The custom mixin config plugin is gone.** The original decided at runtime which mixins to enable (with `@Remap`, `@MinecraftRequirement`, version ranges and reflective `MixinInternals`). All of that was version-specific glue for 1.14 – 1.20.4. The mixins here are plain, always-applied Mixin annotations.
- **Biome temperature cache rewritten.** The original replaced the per-biome `ThreadLocal` map with one shared per-thread cache keyed by block position only, which could hand out the temperature of a different biome at the same coordinates. This fork keeps one bounded per-thread cache (1024 entries, oldest evicted first, same capacity and order as vanilla) but every entry also stores the biome it was computed for and is only reused by that exact biome.
- **Crosshair target fix adapted.** `Minecraft.updateScreenAndTick` no longer exists; the stale `crosshairPickEntity` and `hitResult` are now cleared at the start of `runTick(boolean)`.
- **New identity.** New mod id `memoryleakfixcontinued`, new package `dev.fall1ar.mlfcontinued`, new icon and new description, so it is clear this is a continuation and not the original mod.
- **No Fabric API dependency.** The Fabric jar only needs Fabric Loader; it was tested together with Fabric API 0.170.1+26.4.1. The NeoForge jar needs nothing besides NeoForge.

## Requirements

- Minecraft 26.4.1
- Java 25
- Fabric Loader 0.20.1 or newer, or NeoForge 26.4.1.7-beta or newer

## Installation

Download the jar for your loader from [Releases](https://github.com/Fall1ar/memoryleakfix-continued/releases/latest) — `memoryleakfix-continued-<version>-fabric-26.4.1.jar` for Fabric or `memoryleakfix-continued-<version>-neoforge-26.4.1.jar` for NeoForge — and put it in your `mods` folder. Both work on the client and on a dedicated server.

## Building from source

```bash
./gradlew build                 # Fabric jar
cd neoforge && ./gradlew build  # NeoForge jar
```

The jars are written to `build/libs/memoryleakfix-continued-<version>-fabric-26.4.1.jar` and `neoforge/build/libs/memoryleakfix-continued-<version>-neoforge-26.4.1.jar`. To run a development client or server use `./gradlew runClient` or `./gradlew runServer` (the NeoForge project has `runServer`).

## Credits and license

- Original mod and fix ideas: [FxMorin](https://github.com/fxmorin) — [fxmorin/memoryLeakFix](https://github.com/fxmorin/memoryLeakFix), licensed under LGPL-2.1-only.
- Port to Minecraft 26.4.1, rewritten biome cache, audit and new files: Fall1ar, 2026.

This fork is licensed under the GNU Lesser General Public License 2.1 only, the same license as the original. The original `LICENSE` file is kept unchanged. Files that contain code derived from the original carry a header stating that they were modified in 2026 by Fall1ar. The full source of this fork is public in this repository.
