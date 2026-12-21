package com.danil.gregmod.voice;

import com.danil.gregmod.GregMod;
import de.maxhenkel.voicechat.api.VoicechatConnection;
import de.maxhenkel.voicechat.api.VoicechatPlugin;
import de.maxhenkel.voicechat.api.events.EventRegistration;
import de.maxhenkel.voicechat.api.events.MicrophonePacketEvent;
import de.maxhenkel.voicechat.api.events.PlayerDisconnectedEvent;
import de.maxhenkel.voicechat.api.events.VoicechatServerStartedEvent;
import de.maxhenkel.voicechat.api.events.VoicechatServerStoppedEvent;

import java.util.UUID;

/**
 * Optional Simple Voice Chat plugin entrypoint.
 * Loaded ONLY when Simple Voice Chat is installed.
 */
public class GregVoicePlugin implements VoicechatPlugin {

    private volatile GregVoiceSessionManager manager;

    @Override
    public String getPluginId() {
        return GregMod.MOD_ID;
    }

    @Override
    public void registerEvents(EventRegistration registration) {
        registration.registerEvent(VoicechatServerStartedEvent.class, this::onServerStarted);
        registration.registerEvent(VoicechatServerStoppedEvent.class, this::onServerStopped);
        registration.registerEvent(MicrophonePacketEvent.class, this::onMicrophonePacket);
        registration.registerEvent(PlayerDisconnectedEvent.class, this::onPlayerDisconnected);
    }

    private void onServerStarted(VoicechatServerStartedEvent event) {
        GregVoiceSessionManager m = new GregVoiceSessionManager(event.getVoicechat());
        this.manager = m;
        GregVoiceBridge.register(m);
    }

    private void onServerStopped(VoicechatServerStoppedEvent event) {
        GregVoiceSessionManager m = this.manager;
        this.manager = null;
        if (m != null) {
            m.onServerStopping();
        }
    }

    private void onMicrophonePacket(MicrophonePacketEvent event) {
        GregVoiceSessionManager m = this.manager;
        if (m == null) {
            return;
        }
        VoicechatConnection conn = event.getSenderConnection();
        if (conn == null || conn.getPlayer() == null) {
            return;
        }
        UUID senderUuid = conn.getPlayer().getUuid();
        if (!m.isAcceptingMic(senderUuid)) {
            return;
        }
        byte[] opusData = event.getPacket().getOpusEncodedData();
        // Cancel proximity broadcast while player holds Greg's dedicated PTT button.
        event.cancel();
        if (opusData == null || opusData.length == 0) {
            return;
        }
        byte[] copy = opusData.clone();
        m.submitOpusPacket(senderUuid, copy);
    }

    private void onPlayerDisconnected(PlayerDisconnectedEvent event) {
        GregVoiceSessionManager m = this.manager;
        if (m != null && event.getPlayerUuid() != null) {
            m.onPlayerDisconnect(event.getPlayerUuid());
        }
    }
}
