# Backports: 1.21.1 and 1.20.1

Memory Leak Fix Continued builds one jar per Minecraft version and loader. All targets fix the same two leaks; what differs is the vanilla method that is hooked and the loader plumbing around it.

## What applies where

| Fix | 26.4.1 | 1.21.1 | 1.20.1 |
| --- | --- | --- | --- |
| Biome temperature cache | `Biome#getTemperature(BlockPos, int)` reads the per-biome `ThreadLocal` map; the hook calls `Biome#getHeightAdjustedTemperature(BlockPos, int)` | `Biome#getTemperature(BlockPos)` reads the same `ThreadLocal` map; the hook calls `Biome#getHeightAdjustedTemperature(BlockPos)` | Same as 1.21.1 |
| Crosshair target | `Minecraft#pick(float)` (the fields live in `Minecraft`) | `GameRenderer#pick(float)` (the fields still live in `Minecraft`, reached through `GameRenderer.minecraft`) | Same as 1.21.1 |
| Screenshot buffer, `TextureUtil.readResource`, `TagKey` interner, entity memories, drowned navigation | Not present (fixed by Mojang or out of range) | Not present | Not present |

The original mod's other five fixes were already gone in 1.20.4 or earlier, so they do not come back in the backports. The per-version reasoning is the same as in [AUDIT.md](AUDIT.md).

Both leaks are still in 1.21.1 and 1.20.1 vanilla: `Biome` creates `ThreadLocal.withInitial(() -> new Long2FloatLinkedOpenHashMap(1024))` per biome, and `GameRenderer#pick(float)` returns early (no camera entity, or no level/player) without overwriting `crosshairPickEntity` and `hitResult`.

## Targets

| Project | Minecraft | Loader | Build system | Mappings | Java | Jar |
| --- | --- | --- | --- | --- | --- | --- |
| `fabric-1.21.1/` | 1.21.1 | Fabric Loader 0.16.14+ | Fabric Loom 1.11.8 | Mojang official | 21 | `memoryleakfix-continued-2.1.0-fabric-1.21.1.jar` |
| `neoforge-1.21.1/` | 1.21.1 | NeoForge 21.1.269+ | ModDevGradle 2.0.152 | Mojang official | 21 | `memoryleakfix-continued-2.1.0-neoforge-1.21.1.jar` |
| `fabric-1.20.1/` | 1.20.1 | Fabric Loader 0.16.14+ | Fabric Loom 1.11.8 | Mojang official | 17 | `memoryleakfix-continued-2.1.0-fabric-1.20.1.jar` |
| `forge-1.20.1/` | 1.20.1 | Forge 47.4.32+ | ForgeGradle 7 + renamer 1.1.8 | Official, re-obfuscated to SRG | 17 | `memoryleakfix-continued-2.1.0-forge-1.20.1.jar` |

Each project has its own Gradle wrapper, `build.gradle`, `gradle.properties` and `settings.gradle`, so it can be built and released on its own. The shared code (config, cache, entry point) lives in `fabric-1.21.1/src/main/java` and is pulled into the other three projects through `sourceSets`; `fabric-1.20.1` also reuses the 1.21.1 mixins, which compile unchanged against 1.20.1 because the hooked methods have the same names and descriptors. The mixin code for 1.21.1 and 1.20.1 is identical, only the mixin config's `compatibilityLevel` differs (`JAVA_21` vs `JAVA_17`).

Loom remaps the mixin annotations of the Fabric jars from official names to intermediary when building the jar, which is why the same named mixin source works at runtime.

## The Forge 1.20.1 mixins

Forge 1.20.1 runs on SRG names, so the Forge project cannot reuse the named mixins. It has its own small set:

- `forge/mixin/BiomeTemperatureAccessor` — `@Invoker("m_47528_")` for `getHeightAdjustedTemperature(BlockPos)`.
- `forge/mixin/BiomeTemperatureCacheMixin` — `@Inject(method = "m_47505_(Lnet/minecraft/core/BlockPos;)F", at = @At("HEAD"), cancellable = true)` for `getTemperature(BlockPos)`.
- `forge/mixin/GameRendererCrosshairTargetMixin` — `@Inject(method = "m_109087_(F)V", ...)` for `pick(float)`, using `Minecraft.getInstance()` directly instead of `@Shadow`.

All three use `remap = false` and the mixin config `memoryleakfixcontinued.forge.mixins.json` is declared in the jar manifest as `MixinConfigs`. The ForgeGradle renamer then maps the compiled jar from official to SRG, and only that SRG jar (`memoryleakfix-continued-2.1.0-forge-1.20.1.jar`) is meant for players; the `-unobfuscated` jar is a build intermediate and `-sources` is the source jar.

## Verification

| Target | Build | Runtime check |
| --- | --- | --- |
| Fabric 26.4.1 | `./gradlew build` OK | `scripts/smoke-test.sh`: dedicated server reaches `Done`, mod listed, active line and config line logged, no mixin errors; mixin export shows the `Biome` and `Minecraft` handlers; cache benchmark on a real world (see [CACHE.md](CACHE.md)); run with Sodium, Lithium and FerriteCore (see [COMPATIBILITY.md](COMPATIBILITY.md)) |
| NeoForge 26.4.1 | `./gradlew build` OK | `scripts/smoke-test.sh neoforge`: dedicated server reaches `Done`, active line and config line logged, no mixin errors |
| Fabric 1.21.1 | `./gradlew build` OK | `scripts/smoke-test.sh fabric-1.21.1`: dedicated server reaches `Done`, active line and config line logged, no mixin errors |
| NeoForge 1.21.1 | `./gradlew build` OK | `scripts/smoke-test.sh neoforge-1.21.1`: dedicated server reaches `Done`, active line and config line logged, no mixin errors |
| Fabric 1.20.1 | `./gradlew build` OK | `scripts/smoke-test.sh fabric-1.20.1`: dedicated server reaches `Done`, active line and config line logged, no mixin errors |
| Forge 1.20.1 | `./gradlew build` OK with a Java 17 toolchain | Production Forge 47.4.32 server (not the dev server): reaches `Done`, logs the active line and `Config .../config/memoryleakfix-continued.json`, creates the default config, registers `memoryleakfixcontinued.forge.mixins.json`, and with `-Dmixin.debug.export=true` the exported `net.minecraft.world.level.biome.Biome` class contains the injected `handler$zza000$memoryLeakFix$cachedTemperature` called from `m_47505_` and the invoker `memoryLeakFix$getHeightAdjustedTemperature` calling `m_47528_` |

Notes on the Forge run: the mixin log contains an informational line saying the mixin config's compatibility level `JAVA_17` is higher than the maximum the mixin subsystem assumes (`JAVA_13`). That is the usual Mixin message on Forge 1.20.1 and does not prevent application; the exported class above shows the handlers present. The Forge target is not smoke-tested by the GitHub Actions workflow because its mixins only apply on a production server (SRG names); the workflow builds it and checks the jar contents instead.

## What was not verified here

- **Client runtime** for the backports: the test machine has no working graphics backend, so a client cannot reach the title screen. The 1.21.1 and 1.20.1 client mixins were compiled, remapped into the jars and their target methods checked against the named jars of those versions, but not run in a live client.
- **In-game long-running behaviour** on 1.21.1 and 1.20.1: the dedicated server runs show the mixins apply and the mod starts; no multi-hour session was measured on those versions. The cache design is the same code as on 26.4.1, where it was measured on a real world.
