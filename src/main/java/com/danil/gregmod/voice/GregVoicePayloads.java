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

    public static final int MAX_VISION_JPEG_BYTES = 28_000;

    public record VisionRequestS2C(int requestId) implements CustomPacketPayload {

        public static final Type<VisionRequestS2C> TYPE = new Type<>(
                ResourceLocation.fromNamespaceAndPath(GregMod.MOD_ID, "vision_req")
        );

        public static final StreamCodec<RegistryFriendlyByteBuf, VisionRequestS2C> CODEC = StreamCodec.composite(
                ByteBufCodecs.VAR_INT,
                VisionRequestS2C::requestId,
                VisionRequestS2C::new
        );

        @Override
        public Type<? extends CustomPacketPayload> type() {
            return TYPE;
        }
    }

    public record VisionFrameC2S(int requestId, byte[] jpegBytes) implements CustomPacketPayload {

        public static final Type<VisionFrameC2S> TYPE = new Type<>(
                ResourceLocation.fromNamespaceAndPath(GregMod.MOD_ID, "vision_frame")
        );

        public static final StreamCodec<RegistryFriendlyByteBuf, VisionFrameC2S> CODEC = StreamCodec.of(
                (buf, p) -> {
                    buf.writeVarInt(p.requestId);
                    byte[] safe = (p.jpegBytes == null || p.jpegBytes.length > MAX_VISION_JPEG_BYTES)
                            ? new byte[0]
                            : p.jpegBytes;
                    buf.writeVarInt(safe.length);
                    if (safe.length > 0) {
                        buf.writeBytes(safe);
                    }
                },
                buf -> {
                    int reqId = buf.readVarInt();
                    int len = buf.readVarInt();
                    if (len <= 0 || len > MAX_VISION_JPEG_BYTES || len > buf.readableBytes()) {
                        if (len > 0 && len <= buf.readableBytes()) {
                            buf.skipBytes(len);
                        }
                        return new VisionFrameC2S(reqId, new byte[0]);
                    }
                    byte[] data = new byte[len];
                    buf.readBytes(data);
                    return new VisionFrameC2S(reqId, data);
                }
        );

        @Override
        public Type<? extends CustomPacketPayload> type() {
            return TYPE;
        }
    }
}
