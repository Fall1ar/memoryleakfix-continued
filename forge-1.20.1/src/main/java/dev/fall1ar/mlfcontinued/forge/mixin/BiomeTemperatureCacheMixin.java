/*
 * Memory Leak Fix Continued
 * Ported from Memory Leak Fix (c) FxMorin, LGPL-2.1-only. Modified in 2026 by Fall1ar.
 */
package dev.fall1ar.mlfcontinued.forge.mixin;

import dev.fall1ar.mlfcontinued.cache.BiomeTemperatureCache;
import dev.fall1ar.mlfcontinued.config.MlfConfig;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.biome.Biome;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Forge 1.20.1 build of the biome temperature cache fix. Same logic as the Fabric mixin, but the
 * target method is named with its SRG name ({@code getTemperature(BlockPos)}) because the Forge
 * production runtime uses SRG member names and this build ships no refmap.
 */
@Mixin(value = Biome.class, remap = false)
public abstract class BiomeTemperatureCacheMixin {
    @Inject(method = "m_47505_(Lnet/minecraft/core/BlockPos;)F", at = @At("HEAD"), cancellable = true, remap = false)
    private void memoryLeakFix$cachedTemperature(BlockPos pos, CallbackInfoReturnable<Float> cir) {
        if (!MlfConfig.get().fixBiomeTemperatureCache) {
            return;
        }
        Biome self = (Biome) (Object) this;
        long key = pos.asLong();
        float cached = BiomeTemperatureCache.get(self, key);
        if (!Float.isNaN(cached)) {
            cir.setReturnValue(cached);
            return;
        }
        float temperature = ((BiomeTemperatureAccessor) this).memoryLeakFix$getHeightAdjustedTemperature(pos);
        BiomeTemperatureCache.put(self, key, temperature);
        cir.setReturnValue(temperature);
    }
}
