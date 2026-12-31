# Backports: 1.21.1 and 1.20.1

Memory Leak Fix Continued builds one jar per Minecraft version and loader. All targets fix the same three leaks (biome temperature cache, crosshair target, `ChunkMap.chunkTypeCache`) and all of them carry the `/mlf` command and the in-game settings screen; what differs is the vanilla method that is hooked and the loader plumbing around it.

## What applies where

| Fix | 26.4.1 | 1.21.1 | 1.20.1 |
| --- | --- | --- | --- |
| Biome temperature cache | `Biome#getTemperature(BlockPos, int)` reads the per-biome `ThreadLocal` map; the hook calls `Biome#getHeightAdjustedTemperature(BlockPos, int)` | `Biome#getTemperature(BlockPos)` reads the same `ThreadLocal` map; the hook calls `Biome#getHeightAdjustedTemperature(BlockPos)` | Same as 1.21.1 |
| Crosshair target | `Minecraft#pick(float)` (the fields live in `Minecraft`) | `GameRenderer#pick(float)` (the fields still live in `Minecraft`, reached through `GameRenderer.minecraft`) | Same as 1.21.1 |
| `ChunkMap.chunkTypeCache` | `ChunkMap#scheduleUnload` (HEAD: drop the unloading chunk's entry) and `markPosition` / `markPositionReplaceable` (TAIL: drop the entry if the position is no longer tracked, clear the map above 65,536 entries) | Same as 26.4.1 on Fabric. On NeoForge the vanilla class is already patched by NeoForge itself (`scheduleUnload` removes the entry there), so the mixin's HEAD removal is a no-op and the TAIL prune and size cap do the remaining work | Same as 1.21.1 on Fabric (the mixin is a 1.20.1 copy, see below). Forge 1.20.1 vanilla has the leak; the Forge target fixes it with its own SRG mixin |
| `/mlf` command | `Commands#registerVanillaCommands` (TAIL) | `Commands` constructor (RETURN) | Same as 1.21.1; on Forge through `RegisterCommandsEvent` |
| Settings screen | Mod Menu entry point on Fabric; `IConfigScreenFactory` extension point on NeoForge | Same as 26.4.1 | Mod Menu on Fabric; `ConfigScreenHandler.ConfigScreenFactory` on Forge |
| Screenshot buffer, `TextureUtil.readResource`, `TagKey` interner, entity memories, drowned navigation | Not present (fixed by Mojang or out of range) | Not present | Not present |

The original mod's other five fixes were already gone in 1.20.4 or earlier, so they do not come back in the backports. The per-version reasoning is the same as in [AUDIT.md](AUDIT.md).

All three leaks are still in 1.21.1 and 1.20.1 Fabric vanilla: `Biome` creates `ThreadLocal.withInitial(() -> new Long2FloatLinkedOpenHashMap(1024))` per biome, `GameRenderer#pick(float)` returns early (no camera entity, or no level/player) without overwriting `crosshairPickEntity` and `hitResult`, and `ChunkMap.chunkTypeCache` is written by `markPosition` / `markPositionReplaceable` and never removed.

## Targets

| Project | Minecraft | Loader | Build system | Mappings | Java | Jar |
| --- | --- | --- | --- | --- | --- | --- |
| `fabric-1.21.1/` | 1.21.1 | Fabric Loader 0.16.14+ | Fabric Loom 1.11.8 | Mojang official | 21 | `memoryleakfix-continued-2.2.0-fabric-1.21.1.jar` |
| `neoforge-1.21.1/` | 1.21.1 | NeoForge 21.1.269+ | ModDevGradle 2.0.152 | Mojang official | 21 | `memoryleakfix-continued-2.2.0-neoforge-1.21.1.jar` |
| `fabric-1.20.1/` | 1.20.1 | Fabric Loader 0.16.14+ | Fabric Loom 1.11.8 | Mojang official | 17 | `memoryleakfix-continued-2.2.0-fabric-1.20.1.jar` |
| `forge-1.20.1/` | 1.20.1 | Forge 47.4.32+ | ForgeGradle 7 + renamer 1.1.8 | Official, re-obfuscated to SRG | 17 | `memoryleakfix-continued-2.2.0-forge-1.20.1.jar` |

Each project has its own Gradle wrapper, `build.gradle`, `gradle.properties` and `settings.gradle`, so it can be built and released on its own. The shared code (config, caches, `/mlf` command, settings screen, entry point) lives in `fabric-1.21.1/src/main/java` and is pulled into the other three projects through `sourceSets`; `fabric-1.20.1` also reuses the 1.21.1 mixins, which compile unchanged against 1.20.1 because the hooked methods have the same names and descriptors. The mixin code for 1.21.1 and 1.20.1 is identical, only the mixin config's `compatibilityLevel` differs (`JAVA_21` vs `JAVA_17`).

The one exception is the chunk cache mixin: in 1.20.1 the chunk type enum still lives inside `ChunkStatus` (`ChunkStatus.ChunkType`) instead of the separate `ChunkType` class of 1.21.1, so `fabric-1.20.1` has its own copy in `mixin/chunkmap/legacy/ChunkMapChunkTypeCacheMixin.java` and excludes the shared one from its build. The 1.20.1 mixin config points at the `legacy` entry.

Loom remaps the mixin annotations of the Fabric jars from official names to intermediary when building the jar, which is why the same named mixin source works at runtime.

## The Forge 1.20.1 mixins

Forge 1.20.1 runs on SRG names, so the Forge project cannot reuse the named mixins. It has its own small set:

- `forge/mixin/BiomeTemperatureAccessor` — `@Invoker("m_47528_")` for `getHeightAdjustedTemperature(BlockPos)`.
- `forge/mixin/BiomeTemperatureCacheMixin` — `@Inject(method = "m_47505_(Lnet/minecraft/core/BlockPos;)F", at = @At("HEAD"), cancellable = true)` for `getTemperature(BlockPos)`.
- `forge/mixin/GameRendererCrosshairTargetMixin` — `@Inject(method = "m_109087_(F)V", ...)` for `pick(float)`, using `Minecraft.getInstance()` directly instead of `@Shadow`.
- `forge/mixin/ChunkMapChunkTypeCacheMixin` — the chunk cache fix on SRG names: `scheduleUnload` (`m_140359_`), `markPosition` (`m_140229_`) and `markPositionReplaceable` (`m_140422_`), with the map field `f_140151_` and the tracked-chunk map `f_140129_` reached through `@Shadow`.
- `forge/mixin/ChunkTypeCacheAccessor` — `@Accessor("f_140151_")` so the command can report the cache size and the fix's size cap.

All five use `remap = false` and the mixin config `memoryleakfixcontinued.forge.mixins.json` is declared in the jar manifest as `MixinConfigs`. The ForgeGradle renamer then maps the compiled jar from official to SRG, and only that SRG jar (`memoryleakfix-continued-2.2.0-forge-1.20.1.jar`) is meant for players; the `-unobfuscated` jar is a build intermediate and `-sources` is the source jar.

On Forge, `/mlf` is registered from `RegisterCommandsEvent` in `MemoryLeakFixContinuedForge` rather than from a `Commands` mixin, and the settings screen is registered as a `ConfigScreenHandler.ConfigScreenFactory` extension point in `ForgeClientSetup`.

## Verification

| Target | Build | Runtime check |
| --- | --- | --- |
| Fabric 26.4.1 | `./gradlew build` OK | `scripts/smoke-test.sh`: dedicated server reaches `Done`, mod listed, active line and config line logged, no mixin errors; `/mlf` driven through the server console: `status`, `stats`, `stats reset`, `fix … on/off`, `cache mode/entries/eviction`, and rejected bad input all behave and rewrite the config file; chunk cache measurement on a dedicated server (see [CACHE.md](CACHE.md#chunkmapchunktypecache)); cache benchmark on a real world; run with Sodium, Lithium and FerriteCore (see [COMPATIBILITY.md](COMPATIBILITY.md)) |
| NeoForge 26.4.1 | `./gradlew build` OK | `scripts/smoke-test.sh neoforge`: dedicated server reaches `Done`, active line and config line logged, no mixin errors; `/mlf` driven over RCON with the same results as Fabric |
| Fabric 1.21.1 | `./gradlew build` OK | `scripts/smoke-test.sh fabric-1.21.1`: dedicated server reaches `Done`, active line and config line logged, no mixin errors; `/mlf` driven through the server console; chunk cache measurement on a dedicated server (numbers in [CACHE.md](CACHE.md#chunkmapchunktypecache)) |
| NeoForge 1.21.1 | `./gradlew build` OK | `scripts/smoke-test.sh neoforge-1.21.1`: dedicated server reaches `Done`, active line and config line logged, no mixin errors; `/mlf` driven over RCON (the NeoForge dev server does not forward stdin) |
| Fabric 1.20.1 | `./gradlew build` OK | `scripts/smoke-test.sh fabric-1.20.1`: dedicated server reaches `Done`, active line and config line logged, no mixin errors; `/mlf` driven through the server console; chunk cache measurement on a dedicated server (numbers in [CACHE.md](CACHE.md#chunkmapchunktypecache)) |
| Forge 1.20.1 | `./gradlew build` OK with a Java 17 toolchain | Production Forge 47.4.32 server (not the dev server): reaches `Done`, logs the active line and `Config .../config/memoryleakfix-continued.json`, creates the default config, registers `memoryleakfixcontinued.forge.mixins.json`; `/mlf` driven over RCON with the same results as the other targets (`status` reports the chunk type cache size, 2025 entries at start-up, so the `ChunkMap` accessor and mixin applied; every fix toggle and cache setting is saved and shown in `status`; bad input is rejected). The `Biome` handler and invoker were confirmed in the exported bytecode of the 2.1.0 jar, which uses the same SRG mixin |

Notes on the Forge run: the mixin log contains an informational line saying the mixin config's compatibility level `JAVA_17` is higher than the maximum the mixin subsystem assumes (`JAVA_13`). That is the usual Mixin message on Forge 1.20.1 and does not prevent application. The Forge target is not smoke-tested by the GitHub Actions workflow because its mixins only apply on a production server (SRG names); the workflow builds it and checks the jar contents instead.

## What was not verified here

- **Client runtime** for every target, including the new settings screen: the test machine has no working graphics backend, so a client cannot reach the title screen. The screen classes and the Mod Menu / NeoForge / Forge entry points compile and are packaged into the jars on all targets, and the client mixins were compiled and remapped, but no screen was opened in a live client. The screen only reads and writes the same config object as `/mlf`, which was tested on every target.
- **In-game long-running behaviour** on 1.21.1 and 1.20.1: the dedicated server runs show the mixins apply and the mod starts; no multi-hour session was measured on those versions. The cache design is the same code as on 26.4.1, where it was measured on a real world.
- **Chunk cache measurement on NeoForge and Forge 1.20.1**: the fix is active there (same mixin, `/mlf` reports the cache and its cap), but the before/after numbers were only collected on the Fabric targets.
