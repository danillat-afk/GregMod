package com.danil.gregmod;

import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

public final class GregWandPayloads {

    private GregWandPayloads() {}

    public record WandStateS2C(
            boolean hasGreg,
            String statusLine,
            String chestText,
            String furnaceText,
            String homeText,
            String zoneText,
            boolean autoTorches,
            String deliveryMode,
            boolean voiceSubtitles,
            int voiceLimitPercent,
            String voiceName
    ) implements CustomPacketPayload {

        public static final Type<WandStateS2C> TYPE = new Type<>(
                ResourceLocation.fromNamespaceAndPath(GregMod.MOD_ID, "wand_state")
        );

        public static final StreamCodec<RegistryFriendlyByteBuf, WandStateS2C> CODEC = StreamCodec.of(
                (buf, p) -> {
                    buf.writeBoolean(p.hasGreg);
                    buf.writeUtf(p.statusLine, 256);
                    buf.writeUtf(p.chestText, 128);
                    buf.writeUtf(p.furnaceText, 128);
                    buf.writeUtf(p.homeText, 128);
                    buf.writeUtf(p.zoneText, 128);
                    buf.writeBoolean(p.autoTorches);
                    buf.writeUtf(p.deliveryMode, 32);
                    buf.writeBoolean(p.voiceSubtitles);
                    buf.writeVarInt(p.voiceLimitPercent);
                    buf.writeUtf(p.voiceName, 32);
                },
                buf -> new WandStateS2C(
                        buf.readBoolean(),
                        buf.readUtf(256),
                        buf.readUtf(128),
                        buf.readUtf(128),
                        buf.readUtf(128),
                        buf.readUtf(128),
                        buf.readBoolean(),
                        buf.readUtf(32),
                        buf.readBoolean(),
                        buf.readVarInt(),
                        buf.readUtf(32)
                )
        );

        @Override
        public Type<? extends CustomPacketPayload> type() {
            return TYPE;
        }
    }

    public record WandActionC2S(String actionId) implements CustomPacketPayload {

        public static final Type<WandActionC2S> TYPE = new Type<>(
                ResourceLocation.fromNamespaceAndPath(GregMod.MOD_ID, "wand_action")
        );

        public static final StreamCodec<RegistryFriendlyByteBuf, WandActionC2S> CODEC = StreamCodec.composite(
                ByteBufCodecs.stringUtf8(64),
                WandActionC2S::actionId,
                WandActionC2S::new
        );

        @Override
        public Type<? extends CustomPacketPayload> type() {
            return TYPE;
        }
    }
}
