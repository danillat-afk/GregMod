package com.danil.gregmod.mixin;

import com.danil.gregmod.GregMod;
import net.minecraft.advancements.AdvancementHolder;
import net.minecraft.advancements.AdvancementProgress;
import net.minecraft.server.PlayerAdvancements;
import net.minecraft.server.level.ServerPlayer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(PlayerAdvancements.class)
public class PlayerAdvancementsMixin {

    @Shadow
    private ServerPlayer player;

    @Inject(method = "award", at = @At("RETURN"))
    private void gregmod$onAward(AdvancementHolder holder, String criterionKey, CallbackInfoReturnable<Boolean> cir) {
        if (!cir.getReturnValue() || this.player == null || holder == null) {
            return;
        }
        AdvancementProgress progress = ((PlayerAdvancements) (Object) this).getOrStartProgress(holder);
        if (!progress.isDone()) {
            return;
        }
        holder.value().display().ifPresent(display -> {
            if (display.shouldAnnounceChat()) {
                GregMod.onPlayerAdvancement(
                        this.player,
                        holder.id().toString(),
                        display.getTitle().getString(),
                        display.getType().name()
                );
            }
        });
    }
}
