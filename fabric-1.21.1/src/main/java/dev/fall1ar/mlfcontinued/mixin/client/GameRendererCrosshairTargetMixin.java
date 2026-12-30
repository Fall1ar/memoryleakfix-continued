/*
 * Memory Leak Fix Continued
 * Ported from Memory Leak Fix (c) FxMorin, LGPL-2.1-only. Modified in 2026 by Fall1ar.
 */
package dev.fall1ar.mlfcontinued.mixin.client;

import dev.fall1ar.mlfcontinued.config.MlfConfig;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.GameRenderer;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * {@code Minecraft#crosshairPickEntity} and {@code Minecraft#hitResult} keep pointing at whatever the
 * player looked at last, even after the level is closed or the camera entity is gone.
 *
 * <p>In 1.20.1 and 1.21.1 the fields are written by {@code GameRenderer#pick(float)}, which is called
 * from {@code Minecraft#tick()} every frame. Like the 26.4.1 method it returns early (without touching
 * the fields) when there is no camera entity or no level/player, so the last entity, and through it
 * the old client level, stays pinned while the client is open.
 *
 * <p>The original mod cleared both fields in {@code updateScreenAndTick} right before {@code runTick}.
 * Clearing them at the head of {@code pick(float)} is narrower: on the normal path {@code pick}
 * immediately overwrites both fields, so the values other code reads during the tick are exactly what
 * vanilla produces; on the early-return paths, where vanilla leaves stale references behind, they are
 * reset to {@code null}.
 */
@Mixin(GameRenderer.class)
public abstract class GameRendererCrosshairTargetMixin {
    @Shadow
    @Final
    private Minecraft minecraft;

    @Inject(method = "pick(F)V", at = @At("HEAD"))
    private void memoryLeakFix$clearStaleTarget(float partialTick, CallbackInfo ci) {
        if (!MlfConfig.get().fixCrosshairTarget) {
            return;
        }
        this.minecraft.crosshairPickEntity = null;
        this.minecraft.hitResult = null;
    }
}
