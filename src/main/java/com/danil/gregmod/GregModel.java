package com.danil.gregmod;

import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.CubeDeformation;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.model.geom.builders.MeshDefinition;
import net.minecraft.client.model.geom.builders.PartDefinition;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.BowItem;
import net.minecraft.world.item.CrossbowItem;
import net.minecraft.world.item.Items;

public class GregModel extends HumanoidModel<GregEntity> {

    private final ModelPart belly;

    public GregModel(ModelPart root) {
        super(root);
        this.belly = this.body.getChild("belly");
    }

    public static LayerDefinition createBodyLayer() {
        MeshDefinition mesh = PlayerModel.createMesh(CubeDeformation.NONE, false);
        PartDefinition root = mesh.getRoot();
        PartDefinition body = root.getChild("body");
        PartDefinition head = root.getChild("head");

        PartDefinition belly = body.addOrReplaceChild(
                "belly",
                net.minecraft.client.model.geom.builders.CubeListBuilder.create()
                        // upper tank-top curve bulging past chestplate front (z = -3.0f)
                        .texOffs(0, 32).addBox(-4.2f, 4.8f, -3.6f, 8.4f, 5.2f, 2.0f)
                        // round protruding tip of the beer belly
                        .texOffs(20, 32).addBox(-3.2f, 6.2f, -4.9f, 6.4f, 4.6f, 1.8f)
                        // bare belly & waistband overhanging leggings (y = 12.0f)
                        .texOffs(0, 40).addBox(-4.0f, 9.2f, -4.5f, 8.0f, 3.2f, 2.8f),
                PartPose.ZERO
        );

        head.addOrReplaceChild(
                "mustache",
                net.minecraft.client.model.geom.builders.CubeListBuilder.create()
                        .texOffs(38, 32).addBox(-2.0f, -2.5f, -4.9f, 4.0f, 1.2f, 1.0f)
                        .texOffs(38, 32).addBox(-2.5f, -1.8f, -4.8f, 1.0f, 1.1f, 0.9f)
                        .texOffs(38, 32).addBox(1.5f, -1.8f, -4.8f, 1.0f, 1.1f, 0.9f),
                PartPose.ZERO
        );

        return LayerDefinition.create(mesh, 64, 64);
    }

    @Override
    public void prepareMobModel(GregEntity entity, float limbSwing, float limbSwingAmount, float partialTick) {
        super.prepareMobModel(entity, limbSwing, limbSwingAmount, partialTick);
        this.rightArmPose = entity.getMainHandItem().isEmpty() ? ArmPose.EMPTY : ArmPose.ITEM;
        this.leftArmPose = entity.getOffhandItem().isEmpty() ? ArmPose.EMPTY : ArmPose.ITEM;

        if (entity.isUsingItem()) {
            if (entity.getUsedItemHand() == InteractionHand.OFF_HAND && entity.getOffhandItem().is(Items.SHIELD)) {
                this.leftArmPose = ArmPose.BLOCK;
            } else if (entity.getUsedItemHand() == InteractionHand.MAIN_HAND
                    && entity.getMainHandItem().getItem() instanceof BowItem) {
                this.rightArmPose = ArmPose.BOW_AND_ARROW;
            } else if (entity.getUsedItemHand() == InteractionHand.MAIN_HAND
                    && entity.getMainHandItem().getItem() instanceof CrossbowItem) {
                this.rightArmPose = ArmPose.CROSSBOW_CHARGE;
            }
        } else if (entity.getMainHandItem().getItem() instanceof CrossbowItem
                && CrossbowItem.isCharged(entity.getMainHandItem())) {
            this.rightArmPose = ArmPose.CROSSBOW_HOLD;
        }
    }

    @Override
    public void setupAnim(GregEntity entity, float limbSwing, float limbSwingAmount, float ageInTicks, float netHeadYaw, float headPitch) {
        super.setupAnim(entity, limbSwing, limbSwingAmount, ageInTicks, netHeadYaw, headPitch);

        // Shift arms slightly outward so they clear the wider belly (armor sleeves follow via copyPropertiesTo)
        this.rightArm.x = -5.4f;
        this.leftArm.x = 5.4f;

        float walkBob = (float) Math.cos(limbSwing * 1.3f) * limbSwingAmount * 0.35f;
        float breath = (float) Math.sin(ageInTicks * 0.08f) * 0.12f;
        this.belly.y = walkBob;
        this.belly.z = breath;
    }
}
