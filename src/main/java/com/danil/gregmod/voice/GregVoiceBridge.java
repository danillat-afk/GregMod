package com.danil.gregmod.voice;

import net.minecraft.server.level.ServerPlayer;

import java.util.UUID;

/**
 * Decoupled bridge between core GregMod and the optional Simple Voice Chat plugin.
 * Contains ZERO Simple Voice Chat imports so GregMod loads cleanly without SVC installed.
 */
public final class GregVoiceBridge {

    public interface VoiceHooks {
        void onPttState(ServerPlayer player, boolean active);
        void onPlayerDisconnect(UUID playerId);
        void onServerStopping();
        void setPlayerVoiceEnabled(ServerPlayer player, boolean enabled);
        String getVoiceStatusLine(ServerPlayer player);
        int getApproxRemainingLimitPercent();
        boolean isVoiceInteractionActive(UUID playerId);
        boolean isVoiceSessionOpen(UUID playerId);
        boolean trySpeakInitiative(UUID playerId, String eventText);
    }

    private static volatile VoiceHooks hooks;

    private GregVoiceBridge() {}

    public static void register(VoiceHooks voiceHooks) {
        hooks = voiceHooks;
    }

    public static void unregister(VoiceHooks voiceHooks) {
        if (hooks == voiceHooks) {
            hooks = null;
        }
    }

    public static boolean isVoiceChatLoaded() {
        return hooks != null;
    }

    public static void onPttState(ServerPlayer player, boolean active) {
        VoiceHooks h = hooks;
        if (h != null && player != null) {
            h.onPttState(player, active);
        }
    }

    public static void onPlayerDisconnect(UUID playerId) {
        VoiceHooks h = hooks;
        if (h != null && playerId != null) {
            h.onPlayerDisconnect(playerId);
        }
    }

    public static void onServerStopping() {
        VoiceHooks h = hooks;
        if (h != null) {
            h.onServerStopping();
        }
    }

    public static boolean setPlayerVoiceEnabled(ServerPlayer player, boolean enabled) {
        VoiceHooks h = hooks;
        if (h == null || player == null) {
            return false;
        }
        h.setPlayerVoiceEnabled(player, enabled);
        return true;
    }

    public static String getVoiceStatusLine(ServerPlayer player) {
        VoiceHooks h = hooks;
        if (h == null) {
            return "Голос: Simple Voice Chat не установлен (опциональная зависимость).";
        }
        return h.getVoiceStatusLine(player);
    }

    public static int getApproxRemainingLimitPercent() {
        VoiceHooks h = hooks;
        if (h == null) {
            return -1;
        }
        return h.getApproxRemainingLimitPercent();
    }

    public static boolean isVoiceInteractionActive(UUID playerId) {
        VoiceHooks h = hooks;
        return h != null && playerId != null && h.isVoiceInteractionActive(playerId);
    }

    public static boolean isVoiceSessionOpen(UUID playerId) {
        VoiceHooks h = hooks;
        return h != null && playerId != null && h.isVoiceSessionOpen(playerId);
    }

    public static boolean trySpeakInitiative(UUID playerId, String eventText) {
        VoiceHooks h = hooks;
        return h != null && playerId != null && eventText != null && !eventText.isBlank()
                && h.trySpeakInitiative(playerId, eventText);
    }
}
