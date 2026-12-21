package com.danil.gregmod.voice;

import com.danil.gregmod.GregMod;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

public final class GregVoicePayloads {

    private GregVoicePayloads() {}

    public record VoicePttC2S(boolean active) implements CustomPacketPayload {

        public static final Type<VoicePttC2S> TYPE = new Type<>(
                ResourceLocation.fromNamespaceAndPath(GregMod.MOD_ID, "voice_ptt")
        );

        public static final StreamCodec<RegistryFriendlyByteBuf, VoicePttC2S> CODEC = StreamCodec.composite(
                ByteBufCodecs.BOOL,
                VoicePttC2S::active,
                VoicePttC2S::new
        );

        @Override
        public Type<? extends CustomPacketPayload> type() {
            return TYPE;
        }
    }
}
