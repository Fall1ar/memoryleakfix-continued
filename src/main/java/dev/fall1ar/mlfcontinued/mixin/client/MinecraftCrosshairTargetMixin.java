/*
 * Memory Leak Fix Continued
 * Ported from Memory Leak Fix (c) FxMorin, LGPL-2.1-only. Modified in 2026 by Fall1ar.
 */
package dev.fall1ar.mlfcontinued.mixin.client;

import dev.fall1ar.mlfcontinued.config.MlfConfig;
import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.HitResult;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * {@code Minecraft#crosshairPickEntity} and {@code Minecraft#hitResult} keep pointing at whatever the
 * player looked at last, even after the level is closed or the camera entity is gone: {@code pick(float)}
 * returns early in those cases and never overwrites the two fields, so the last entity (and through it
 * the old {@code ClientLevel}) stays pinned for as long as the client stays open.
 *
 * <p>The original mod cleared both fields in {@code updateScreenAndTick} right before {@code runTick},
 * which no longer exists. Clearing them at the head of {@code pick(float)} instead is the narrowest
 * possible hook: on every path where {@code pick} does its job it immediately overwrites both fields, so
 * during normal gameplay the values are exactly what vanilla produces (mods that read
 * {@code crosshairPickEntity} or {@code hitResult} at any point of the tick still see the last picked
 * target, unlike a clear at the head of {@code runTick}), and on the early-return paths, where vanilla
 * would leave stale references behind, the fields are reset to {@code null}.
 */
@Mixin(Minecraft.class)
public abstract class MinecraftCrosshairTargetMixin {

    @Shadow
    public Entity crosshairPickEntity;

    @Shadow
    public HitResult hitResult;

    @Inject(method = "pick", at = @At("HEAD"))
    private void memoryLeakFix$clearStaleTarget(float partialTick, CallbackInfo ci) {
        if (!MlfConfig.get().fixCrosshairTarget) {
            return;
        }
        this.crosshairPickEntity = null;
        this.hitResult = null;
    }
}
