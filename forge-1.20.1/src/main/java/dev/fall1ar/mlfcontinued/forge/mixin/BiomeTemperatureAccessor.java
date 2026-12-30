/*
 * Memory Leak Fix Continued
 * Licensed under LGPL-2.1-only; see LICENSE. Added in 2026 by Fall1ar.
 */
package dev.fall1ar.mlfcontinued.forge.mixin;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.biome.Biome;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;

/**
 * Calls the private {@code Biome#getHeightAdjustedTemperature(BlockPos)} from the cache mixin.
 * The name is the SRG name used by the Forge 1.20.1 runtime ({@code getHeightAdjustedTemperature}).
 */
@Mixin(value = Biome.class, remap = false)
public interface BiomeTemperatureAccessor {
    @Invoker(value = "m_47528_", remap = false)
    float memoryLeakFix$getHeightAdjustedTemperature(BlockPos pos);
}
