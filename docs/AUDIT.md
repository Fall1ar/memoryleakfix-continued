# Mixin audit for Minecraft 26.4.1

Every fix of the original Memory Leak Fix (1.20.4, `dev` branch) was checked against the Minecraft 26.4.1 code. The table lists what the original mixin targeted, what exists in 26.4.1 and what this fork does about it.

| Original fix (mixin) | What the original targeted | Finding in 26.4.1 | Decision |
| --- | --- | --- | --- |
| `biomeTemperatureLeak/Biome_threadLocalMixin` | `Biome.temperatureCache`, a `ThreadLocal<Long2FloatLinkedOpenHashMap>` created per biome instance, filled by `Biome.getTemperature(BlockPos, int)` | Still present: `Biome` still has `private final ThreadLocal<Long2FloatLinkedOpenHashMap> temperatureCache = ThreadLocal.withInitial(...)` in its constructor, and `getTemperature(BlockPos, int)` still caches by `pos.asLong()` | Ported and rewritten as `biometemperature/BiomeTemperatureCacheMixin` + `biometemperature/BiomeTemperatureAccessor` |
| `targetEntityLeak/Minecraft_targetClearMixin` | `Minecraft.updateScreenAndTick`, clearing `crosshairPickEntity` and `hitResult` every frame | `updateScreenAndTick` no longer exists. Both fields still exist (`crosshairPickEntity`, `hitResult`) and are still overwritten by `Minecraft.pick(float)`, which returns early without touching them when there is no camera entity or no level/player, so a stale reference can stay, the leak is still there. `pick` is called from `runTick(boolean)` and `tick()` | Ported and adapted as `client/MinecraftCrosshairTargetMixin`, which clears both fields at the head of `pick(float)` (2.0.0 cleared them at the head of `runTick(boolean)`) |
| `hugeScreenshotLeak/Minecraft_screenshotMixin` | `Minecraft.grabHugeScreenshot` and `GlUtil.allocateMemory` / `GlUtil.freeMemory` (direct buffer never released) | `grabHugeScreenshot` does not exist any more. `GlUtil` moved to `com.mojang.renderpearl.backend.opengl.GlUtil` and has no `allocateMemory` / `freeMemory`. Screenshots go through `net.minecraft.client.Screenshot` and use `GpuBuffer` / mapped views that are closed | Fixed by Mojang, removed |
| `readResourcesLeak/TextureUtil_freeBufferMixin` | `TextureUtil.readResource`, native buffer leaked when an `IOException` happened before the free | `com.mojang.blaze3d.platform.TextureUtil.readResource(ReadableByteChannel, int)` now frees the buffer in a catch block for `IOException` (`MemoryUtil.memFree(buffer)`) | Fixed upstream, removed |
| `tagKeyLeak/TagKey_internerMixin` | `TagKey` strong interner (1.18.2 only) | `TagKey` uses `Interners.newWeakInterner()` | Fixed upstream, removed |
| `entityMemoriesLeak/Brain_clearMemoriesMixin`, `Entity_clearMemoriesMixin`, `LivingEntity_clearMemoriesMixin` | Entity memories kept after death (MC-260605), only enabled up to 1.19.3 | Fixed in 1.19.4; the original itself did not apply it to newer versions | No longer applicable, removed |
| `drownedNavigationLeak/Drowned_navigationMixin`, `ServerLevel_navigationMixin` | Drowned path navigation memory leak, only enabled for 1.16.3 – 1.16.5 | Not applicable to 1.16.5 and newer; the original itself did not apply it there | No longer applicable, removed |

## Removed infrastructure

The original also shipped a lot of version-handling code that has no purpose on a single Minecraft version: `MemoryLeakFixMixinConfigPlugin` (runtime mixin selection by version), the `@Remap` / `@RemapTarget` / `@Remaps` annotations, `@MinecraftRequirement`, `VersionRange`, `@SilentClassNotFound`, `UnMixinExtension`, the reflective `MixinInternals`, the `MemoryLeakFixExpectPlatform` indirection and the Architectury `common` / `fabric` / `forge` split. All of it was removed; the fork is a plain Fabric project with plain Mixin annotations.

## Verification on 26.4.1

- `./gradlew build` succeeds against Minecraft 26.4.1 with Fabric Loom 1.20 and Java 25, and `cd neoforge && ./gradlew build` succeeds against NeoForge 26.4.1.7-beta with ModDevGradle 2.0.152.
- Dedicated server (`./gradlew runServer`, Fabric Loader 0.20.1, Fabric API 0.170.1+26.4.1, 45 mods loaded): both server-relevant mixins apply, no mixin errors, server reaches `Done`.
- With `-Dmixin.debug.export=true` the exported `net.minecraft.world.level.biome.Biome` class contains the injected `getTemperature` handler, the `BiomeTemperatureAccessor` invoker and the implemented interface; the exported `net.minecraft.client.Minecraft` class contains the `pick(float)` handler calling `memoryLeakFix$clearStaleTarget`.
- A temporary self-test (not shipped) ran on the dedicated server: for all 68 registered biomes and 300 shared positions in 4 rounds (81,600 checks, enough to force cross-biome key collisions and cache eviction) `warmEnoughToRain`, `coldEnoughToSnow` and `shouldMeltFrozenOceanIcebergSlightly` matched the uncached `getHeightAdjustedTemperature` value every time, 0 mismatches.
- NeoForge dedicated server (`neoforge/runServer`, NeoForge 26.4.1.7-beta, FancyModLoader 13.0.5): mod list shows Memory Leak Fix Continued 2.0.0, the mod logs its active line, the server reaches `Done`, no mixin errors; the exported `Biome` class contains the injected handler and accessor.
- Client: the client starts with the mod, applies the client mixin and loads the mod entry point. In the test sandbox the client cannot create a graphics backend (no Vulkan-capable device; Mesa llvmpipe GLX offers no sRGB-capable visual), so the title screen was not reached there. That is a limitation of the software-rendered test machine, not of the mod.

## 2.1.0 re-check on 26.4.1

- The crosshair mixin now targets `pick(float)` instead of `runTick(boolean)` (see [CONFIG.md](CONFIG.md#why-the-crosshair-fix-hooks-pickfloat)). The `pick(F)V` bytecode was checked: two early returns (`getCameraEntity()` null, level/player null) leave the fields untouched; the normal path sets `hitResult` from `player.raycastHitResult` and `crosshairPickEntity` from the entity hit result or null. The exported client `Minecraft` class shows the handler at the head of `pick(float)`.
- The biome mixin now calls `BiomeTemperatureCache` and the config. The exported `Biome` class still shows the handler at the head of `getTemperature` and the accessor invoker.
- The cache was measured on a real 26.4.1 overworld: see [CACHE.md](CACHE.md).
- `scripts/smoke-test.sh` runs the dedicated server for Fabric and NeoForge and checks the log for mixin errors, the mod startup line and the config file; it passed for both loaders and with Sodium, Lithium and FerriteCore installed (see [COMPATIBILITY.md](COMPATIBILITY.md)).
- The JSON config was tested with invalid values: they are rewritten to defaults and the server still starts; switching a fix off is respected.
