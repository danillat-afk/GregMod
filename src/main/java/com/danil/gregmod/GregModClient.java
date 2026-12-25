package com.danil.gregmod;

import com.danil.gregmod.voice.GregVoicePayloads;
import com.mojang.blaze3d.platform.InputConstants;
import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.blaze3d.vertex.PoseStack;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.client.rendering.v1.EntityRendererRegistry;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Screenshot;
import net.minecraft.client.gui.screens.MenuScreens;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.geom.ModelLayers;
import net.minecraft.client.renderer.entity.HumanoidMobRenderer;
import net.minecraft.client.renderer.entity.layers.HumanoidArmorLayer;
import net.minecraft.client.renderer.entity.layers.ItemInHandLayer;
import net.minecraft.resources.ResourceLocation;
import org.lwjgl.glfw.GLFW;

import javax.imageio.IIOImage;
import javax.imageio.ImageIO;
import javax.imageio.ImageWriteParam;
import javax.imageio.ImageWriter;
import javax.imageio.stream.ImageOutputStream;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.util.Iterator;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public class GregModClient implements ClientModInitializer {

    private static final ResourceLocation GREG_SKIN =
            ResourceLocation.fromNamespaceAndPath(GregMod.MOD_ID, "textures/entity/greg.png");

    private static final long CLIENT_VISION_COOLDOWN_MS = 8_000L;
    private static final int VISION_MAX_W = 480;
    private static final int VISION_MAX_H = 270;
    private static final ExecutorService VISION_ENCODER = Executors.newSingleThreadExecutor(r -> {
        Thread t = new Thread(r, "GregMod-VisionEncode");
        t.setDaemon(true);
        return t;
    });

    private KeyMapping voicePttKey;
    private boolean lastVoicePttDown = false;
    private long lastVisionCaptureMs = 0L;

    @Override
    public void onInitializeClient() {
        MenuScreens.register(GregMod.GREG_MENU, GregScreen::new);

        voicePttKey = KeyBindingHelper.registerKeyBinding(new KeyMapping(
                "key.gregmod.voice_ptt",
                InputConstants.Type.KEYSYM,
                GLFW.GLFW_KEY_G,
                "key.categories.gregmod"
        ));

        ClientTickEvents.END_CLIENT_TICK.register(client -> {
            if (client.player == null || client.getConnection() == null) {
                lastVoicePttDown = false;
                return;
            }
            boolean down = client.screen == null && voicePttKey.isDown();
            if (down != lastVoicePttDown) {
                lastVoicePttDown = down;
                if (ClientPlayNetworking.canSend(GregVoicePayloads.VoicePttC2S.TYPE)) {
                    ClientPlayNetworking.send(new GregVoicePayloads.VoicePttC2S(down));
                }
            }
        });

        ClientPlayNetworking.registerGlobalReceiver(GregWandPayloads.WandStateS2C.TYPE, (payload, context) ->
                context.client().execute(() -> {
                    if (context.client().screen instanceof GregWandScreen wandScreen) {
                        wandScreen.updateState(payload);
                    } else {
                        context.client().setScreen(new GregWandScreen(payload));
                    }
                })
        );

        ClientPlayNetworking.registerGlobalReceiver(GregVoicePayloads.VisionRequestS2C.TYPE, (payload, context) -> {
            int reqId = payload.requestId();
            context.client().execute(() -> {
                var client = context.client();
                long now = System.currentTimeMillis();
                if (client.player == null || client.level == null || client.getMainRenderTarget() == null
                        || (now - lastVisionCaptureMs) < CLIENT_VISION_COOLDOWN_MS) {
                    sendVisionReply(client, reqId, new byte[0]);
                    return;
                }
                lastVisionCaptureMs = now;
                BufferedImage scaled;
                try (NativeImage img = Screenshot.takeScreenshot(client.getMainRenderTarget())) {
                    scaled = downsampleAbgrToRgb(img, VISION_MAX_W, VISION_MAX_H);
                } catch (Throwable t) {
                    sendVisionReply(client, reqId, new byte[0]);
                    return;
                }
                VISION_ENCODER.execute(() -> {
                    byte[] jpeg = encodeJpegSafe(scaled, GregVoicePayloads.MAX_VISION_JPEG_BYTES);
                    sendVisionReply(client, reqId, jpeg);
                });
            });
        });

        EntityRendererRegistry.register(GregMod.GREG, context ->
                new HumanoidMobRenderer<GregEntity, GregModel>(
                        context,
                        new GregModel(GregModel.createBodyLayer().bakeRoot()),
                        0.5f
                ) {
                    {
                        this.addLayer(new HumanoidArmorLayer<>(
                                this,
                                new HumanoidModel<>(context.bakeLayer(ModelLayers.PLAYER_INNER_ARMOR)),
                                new HumanoidModel<>(context.bakeLayer(ModelLayers.PLAYER_OUTER_ARMOR)),
                                context.getModelManager()
                        ));
                        this.addLayer(new ItemInHandLayer<>(this, context.getItemInHandRenderer()));
                    }

                    @Override
                    protected void scale(GregEntity entity, PoseStack poseStack, float partialTick) {
                        poseStack.scale(1.18f, 0.90f, 1.18f);
                    }

                    @Override
                    public ResourceLocation getTextureLocation(GregEntity entity) {
                        return GREG_SKIN;
                    }
                }
        );
    }

    private static void sendVisionReply(net.minecraft.client.Minecraft client, int reqId, byte[] jpegBytes) {
        client.execute(() -> {
            if (client.getConnection() != null && ClientPlayNetworking.canSend(GregVoicePayloads.VisionFrameC2S.TYPE)) {
                ClientPlayNetworking.send(new GregVoicePayloads.VisionFrameC2S(reqId, jpegBytes == null ? new byte[0] : jpegBytes));
            }
        });
    }

    private static BufferedImage downsampleAbgrToRgb(NativeImage img, int maxW, int maxH) {
        int srcW = Math.max(1, img.getWidth());
        int srcH = Math.max(1, img.getHeight());
        double scale = Math.min(1.0, Math.min(maxW / (double) srcW, maxH / (double) srcH));
        int dstW = Math.max(1, (int) Math.round(srcW * scale));
        int dstH = Math.max(1, (int) Math.round(srcH * scale));
        BufferedImage out = new BufferedImage(dstW, dstH, BufferedImage.TYPE_INT_RGB);
        for (int y = 0; y < dstH; y++) {
            int sy = Math.min(srcH - 1, (int) ((y + 0.5) * srcH / dstH));
            for (int x = 0; x < dstW; x++) {
                int sx = Math.min(srcW - 1, (int) ((x + 0.5) * srcW / dstW));
                int abgr = img.getPixelRGBA(sx, sy);
                int r = abgr & 0xFF;
                int g = (abgr >>> 8) & 0xFF;
                int b = (abgr >>> 16) & 0xFF;
                out.setRGB(x, y, (r << 16) | (g << 8) | b);
            }
        }
        return out;
    }

    private static byte[] encodeJpegSafe(BufferedImage img, int maxBytes) {
        try {
            byte[] q62 = writeJpeg(img, 0.62f);
            if (q62.length > 0 && q62.length <= maxBytes) {
                return q62;
            }
            byte[] q42 = writeJpeg(img, 0.42f);
            if (q42.length > 0 && q42.length <= maxBytes) {
                return q42;
            }
            return new byte[0];
        } catch (Throwable ignored) {
            return new byte[0];
        }
    }

    private static byte[] writeJpeg(BufferedImage img, float quality) throws Exception {
        Iterator<ImageWriter> writers = ImageIO.getImageWritersByFormatName("jpeg");
        if (!writers.hasNext()) {
            return new byte[0];
        }
        ImageWriter writer = writers.next();
        ByteArrayOutputStream baos = new ByteArrayOutputStream(16384);
        try (ImageOutputStream ios = ImageIO.createImageOutputStream(baos)) {
            writer.setOutput(ios);
            ImageWriteParam param = writer.getDefaultWriteParam();
            if (param.canWriteCompressed()) {
                param.setCompressionMode(ImageWriteParam.MODE_EXPLICIT);
                param.setCompressionQuality(quality);
            }
            writer.write(null, new IIOImage(img, null, null), param);
        } finally {
            writer.dispose();
        }
        return baos.toByteArray();
    }
}