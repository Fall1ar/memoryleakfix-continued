# Compatibility pass (2.1.0)

Goal: check that the two hooks of Memory Leak Fix Continued do not fight with the three mods most often installed next to it — Sodium, Lithium and FerriteCore. Versions tested are the current 26.4 releases on Modrinth: Sodium 0.9.4+mc26.4, Lithium 0.27.1+mc26.4, FerriteCore 9.0.0 (Fabric).

## Summary

| Mod | Runs on a dedicated server? | Touches the same methods as our hooks? | Result |
| --- | --- | --- | --- |
| Lithium 0.27.1+mc26.4 | Yes | It `@Overwrite`s `Biome.getTemperature(BlockPos, int)` | Compatible. Verified at runtime and in the exported bytecode: our handler runs in front of Lithium's body, both stay active |
| FerriteCore 9.0.0 | Yes | No — it only mixes into block state caches, `FastMap`, data components, voxel shapes and `PalettedContainer` | Compatible. Verified in a dedicated server run with both mods |
| Sodium 0.9.4+mc26.4 | No, client only | No — its `BiomeMixin` only touches grass/foliage colours and its `MinecraftMixin` only touches startup, resource reload, the mod icon and fullscreen | No conflict found in the bytecode. The client could not be driven to the title screen in the test sandbox (see below), so this is a static check plus a server-side load check |

## What was actually run

Fabric 26.4.1 dedicated server, Fabric Loader 0.20.1, Fabric API 0.170.1+26.4.1, Memory Leak Fix Continued 2.1.0, with all three jars dropped into `mods/` (`scripts/smoke-test.sh` with `SMOKE_EXTRA_MODS`):

- 47 mods loaded, including FerriteCore 9.0.0 and Lithium 0.27.1+mc26.4. Sodium is client-only and is skipped by the server loader.
- The mod's startup line and config creation appear in the log; no `Mixin apply failed`, no `Mixin transformation of` warnings, no dependency errors.
- Server reached `Done (1.377s)`.

### Lithium

Lithium's `world.temperature_cache.BiomeMixin` is an `@Overwrite` of `Biome.getTemperature(BlockPos, int)`. An overwrite would normally replace our `@Inject` handler, but the exported class (run with `-Dmixin.debug.export=true` and both mods installed) shows the merged result: our handler is injected at the head of the method and the body is Lithium's, which computes the height-adjusted temperature directly. So the temperature still goes through our cache first, misses fall through to Lithium's computation, and neither mod disables the other. Lithium does not cache temperatures itself, so it does not reintroduce the leak.

### FerriteCore

FerriteCore 9.0.0 ships five mixin configs: `accessors` (voxel shape and `StateHolder` accessors), `blockstatecache` (`BlockStateBaseMixin`, `BlockStateCacheMixin`), `fastmap` (`FastMapStateHolderMixin`, `StateDefinitionMixin`), `datacomponents` (`PatchedDataComponentMapMixin`) and `threaddetec` (`PalettedContainerMixin`). None of them target `Biome`, `Minecraft` or anything our mixins touch, and the server run with FerriteCore confirmed no interaction.

### Sodium

Sodium is client only and ships only client mixin configs. Two classes were checked because they are in the same area as our hooks:

- `features/world/biome/BiomeMixin` — adds `@Inject`s to grass/foliage colour methods and an `onInit` constructor hook. It does not touch `getTemperature` or the temperature cache.
- `core/MinecraftMixin` — hooks client startup (`postInit`), resource reload (`postResourceReload`), the mod icon (`registerSodiumIcon`) and fullscreen (`setFullscreen`). It does not touch `pick(float)`, `runTick`, `crosshairPickEntity` or `hitResult`.

On a dedicated server Sodium is skipped by Fabric Loader, and the run above shows it does not cause a dependency error. On the client the sandbox cannot create a graphics backend (no Vulkan-capable device; Mesa llvmpipe GLX has no sRGB-capable visual), so the title screen was not reached and Sodium's renderer was not exercised together with the mod. That part of the check is static only; the client mixin itself is applied and exported correctly (see [AUDIT.md](AUDIT.md)).

## Notes for future versions

- If Sodium or Lithium ever adds an `@Overwrite` or a redirect on `Minecraft.pick(float)` or on the temperature cache field, the mixin export is the quickest way to see the merged method: run with `-Dmixin.debug.export=true` and inspect `run/.mixin.out/class/`.
- The smoke script accepts extra mods: `SMOKE_EXTRA_MODS=/path/to/mods ./scripts/smoke-test.sh` copies every jar from that folder into the test server before starting it. That is how this pass was reproduced.

## 2.2.0 note

The 2.2.0 Fabric 26.4.1 jar was run again on a dedicated server together with Sodium 0.9.4+mc26.4, Lithium 0.27.1+mc26.4 and FerriteCore 9.0.0 (`scripts/smoke-test.sh` with `SMOKE_EXTRA_MODS`): 47 mods loaded, the mod's active line and config appear, no `Mixin apply failed` or `Mixin transformation of` warnings, `Done (1.366s)`. The new hooks of this release (`ChunkMap.chunkTypeCache`, `markPosition` / `markPositionReplaceable` / `scheduleUnload`, and the `Commands` registration) are not touched by any of the three mods' mixin configs. The client-side settings screen was not run in a live client, so a visual conflict with Sodium's UI code was not checked.
