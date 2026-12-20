package com.danil.gregmod.mixin;

import com.danil.gregmod.GregMod;
import com.mojang.brigadier.ParseResults;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.server.level.ServerPlayer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(Commands.class)
public class CommandsMixin {

    @Inject(method = "performCommand", at = @At("TAIL"))
    private void gregmod$onPerformCommand(
            ParseResults<CommandSourceStack> parseResults,
            String command,
            CallbackInfo ci
    ) {
        if (parseResults == null || command == null || command.isBlank()) {
            return;
        }
        CommandSourceStack source = parseResults.getContext().getSource();
        if (source != null && source.getEntity() instanceof ServerPlayer player) {
            GregMod.onPlayerSlashCommand(player, command);
        }
    }
}
