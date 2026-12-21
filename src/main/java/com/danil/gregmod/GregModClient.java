package com.danil.gregmod;

import com.danil.gregmod.voice.GregVoicePayloads;
import com.mojang.blaze3d.platform.InputConstants;
import com.mojang.blaze3d.vertex.PoseStack;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.client.rendering.v1.EntityRendererRegistry;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.gui.screens.MenuScreens;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.geom.ModelLayers;
import net.minecraft.client.renderer.entity.HumanoidMobRenderer;
import net.minecraft.client.renderer.entity.layers.HumanoidArmorLayer;
import net.minecraft.client.renderer.entity.layers.ItemInHandLayer;
import net.minecraft.resources.ResourceLocation;
import org.lwjgl.glfw.GLFW;

public class GregModClient implements ClientModInitializer {

    private static final ResourceLocation GREG_SKIN =
            ResourceLocation.fromNamespaceAndPath(GregMod.MOD_ID, "textures/entity/greg.png");

    private KeyMapping voicePttKey;
    private boolean lastVoicePttDown = false;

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
}