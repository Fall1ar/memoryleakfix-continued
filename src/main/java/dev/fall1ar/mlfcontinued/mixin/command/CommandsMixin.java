/*
 * Memory Leak Fix Continued
 * Licensed under LGPL-2.1-only; see LICENSE. Added in 2026 by Fall1ar.
 */
package dev.fall1ar.mlfcontinued.mixin.command;

import com.mojang.brigadier.CommandDispatcher;
import dev.fall1ar.mlfcontinued.command.MlfCommand;
import net.minecraft.commands.CommandBuildContext;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Registers the {@code /mlf} command without depending on a loader command event, so the mod keeps
 * working on a plain Fabric install. Every server builds its command tree through
 * {@code Commands.createVanilla}, which ends in {@code registerVanillaCommands}; the command is added
 * right after the vanilla ones, before the suggestion and parse trees are built from the dispatcher.
 */
@Mixin(Commands.class)
public abstract class CommandsMixin {
    @Inject(method = "registerVanillaCommands", at = @At("TAIL"))
    private static void memoryLeakFix$registerCommand(CommandDispatcher<CommandSourceStack> dispatcher,
            Commands.CommandSelection commandSelection, CommandBuildContext context, CallbackInfo ci) {
        MlfCommand.register(dispatcher);
    }
}
