package com.danil.gregmod;

import com.mojang.blaze3d.vertex.PoseStack;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.client.rendering.v1.EntityRendererRegistry;
import net.minecraft.client.gui.screens.MenuScreens;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.geom.ModelLayers;
import net.minecraft.client.renderer.entity.HumanoidMobRenderer;
import net.minecraft.client.renderer.entity.layers.HumanoidArmorLayer;
import net.minecraft.client.renderer.entity.layers.ItemInHandLayer;
import net.minecraft.resources.ResourceLocation;

public class GregModClient implements ClientModInitializer {

    private static final ResourceLocation GREG_SKIN =
            ResourceLocation.fromNamespaceAndPath(GregMod.MOD_ID, "textures/entity/greg.png");

    @Override
    public void onInitializeClient() {
        MenuScreens.register(GregMod.GREG_MENU, GregScreen::new);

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