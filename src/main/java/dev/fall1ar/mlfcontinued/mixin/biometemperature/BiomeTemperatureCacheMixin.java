/*
 * Memory Leak Fix Continued
 * Ported from Memory Leak Fix (c) FxMorin, LGPL-2.1-only. Modified in 2026 by Fall1ar.
 */
package dev.fall1ar.mlfcontinued.mixin.biometemperature;

import it.unimi.dsi.fastutil.longs.Long2ObjectLinkedOpenHashMap;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.biome.Biome;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Vanilla gives every {@link Biome} its own {@code ThreadLocal} temperature cache. Every thread that
 * ever asks a biome for its temperature keeps that biome's 1024-entry map in its {@code ThreadLocalMap},
 * and because the key is a {@code ThreadLocal} held by the biome itself, those maps linger after the
 * biome (for example the dynamic biome registry of an unloaded world) is gone.
 *
 * <p>This replaces the per-biome {@code ThreadLocal} with a single bounded, per-thread cache shared by all
 * biomes. Unlike the original Memory Leak Fix 1.x fix, every entry remembers which biome it was computed
 * for and is only reused by that exact biome, so two biomes at the same coordinates (different dimensions,
 * or world generation) can never read each other's temperature.
 */
@Mixin(Biome.class)
public abstract class BiomeTemperatureCacheMixin {

    /** Same capacity as the vanilla per-biome cache ({@code Biome.TEMPERATURE_CACHE_SIZE}). */
    private static final int memoryLeakFix$MAX_CACHE_ENTRIES = 1024;

    private static final ThreadLocal<Long2ObjectLinkedOpenHashMap<CachedTemperature>> memoryLeakFix$TEMPERATURE_CACHE =
            ThreadLocal.withInitial(Long2ObjectLinkedOpenHashMap::new);

    @Inject(method = "getTemperature", at = @At("HEAD"), cancellable = true)
    private void memoryLeakFix$cachedTemperature(BlockPos pos, int seaLevel, CallbackInfoReturnable<Float> cir) {
        Long2ObjectLinkedOpenHashMap<CachedTemperature> cache = memoryLeakFix$TEMPERATURE_CACHE.get();
        long key = pos.asLong();
        CachedTemperature cached = cache.get(key);
        if (cached != null && cached.biome() == (Biome) (Object) this) {
            cir.setReturnValue(cached.temperature());
            return;
        }
        float temperature = ((BiomeTemperatureAccessor) this).memoryLeakFix$getHeightAdjustedTemperature(pos, seaLevel);
        if (cached == null && cache.size() >= memoryLeakFix$MAX_CACHE_ENTRIES) {
            // Same eviction order as the vanilla Long2FloatLinkedOpenHashMap cache (oldest entry first).
            cache.removeFirst();
        }
        cache.put(key, new CachedTemperature((Biome) (Object) this, temperature));
        cir.setReturnValue(temperature);
    }

    private record CachedTemperature(Biome biome, float temperature) {
    }
}
