package com.example.stickmen.client;

import com.example.stickmen.StickmenMod;
import net.minecraft.client.model.EntityModel;
import net.minecraft.client.model.geom.ModelLayerLocation;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.*;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Mth;

public class StickmanModel extends EntityModel<StickmanState> {
    public static final ModelLayerLocation LAYER =
            new ModelLayerLocation(Identifier.fromNamespaceAndPath(StickmenMod.ID, "stickman"), "main");

    private final ModelPart head, body, rightArm, leftArm, rightLeg, leftLeg;

    public StickmanModel(ModelPart root) {
        super(root);
        head = root.getChild("head");
        body = root.getChild("body");
        rightArm = root.getChild("right_arm");
        leftArm = root.getChild("left_arm");
        rightLeg = root.getChild("right_leg");
        leftLeg = root.getChild("left_leg");
    }

    public ModelPart rightArm() {
        return rightArm;
    }

    public ModelPart leftArm() {
        return leftArm;
    }

    public static LayerDefinition createLayer() {
        MeshDefinition mesh = new MeshDefinition();
        PartDefinition p = mesh.getRoot();
        // Голова - кольцо
        p.addOrReplaceChild("head", CubeListBuilder.create()
                .addBox(-3, -8, -1, 6, 2, 2).addBox(-3, -2, -1, 6, 2, 2)
                .addBox(-4, -7, -1, 2, 6, 2).addBox(2, -7, -1, 2, 6, 2), PartPose.ZERO);
        p.addOrReplaceChild("body", CubeListBuilder.create().addBox(-1, 0, -1, 2, 12, 2), PartPose.ZERO);
        CubeListBuilder arm = CubeListBuilder.create().addBox(-1, 0, -1, 2, 11, 2);
        CubeListBuilder leg = CubeListBuilder.create().addBox(-1, 0, -1, 2, 12, 2);
        p.addOrReplaceChild("right_arm", arm, PartPose.offset(-1, 2, 0));
        p.addOrReplaceChild("left_arm", arm, PartPose.offset(1, 2, 0));
        p.addOrReplaceChild("right_leg", leg, PartPose.offset(-1, 12, 0));
        p.addOrReplaceChild("left_leg", leg, PartPose.offset(1, 12, 0));
        return LayerDefinition.create(mesh, 64, 32);
    }

    @Override
    public void setupAnim(StickmanState s) {
        super.setupAnim(s); // сбрасывает позу
        if (s.downed) {
            rightArm.zRot = 0.7F;
            leftArm.zRot = -0.7F;
            rightLeg.zRot = 0.25F;
            leftLeg.zRot = -0.25F;
            return;
        }
        float swing = s.walkAnimationPos;
        float amount = s.walkAnimationSpeed;
        head.yRot = s.yRot * Mth.DEG_TO_RAD;
        head.xRot = s.xRot * Mth.DEG_TO_RAD;
        rightArm.zRot = 0.25F;
        leftArm.zRot = -0.25F;
        rightLeg.zRot = 0.12F;
        leftLeg.zRot = -0.12F;
        rightArm.xRot = Mth.cos(swing * 0.66F + Mth.PI) * amount;
        leftArm.xRot = Mth.cos(swing * 0.66F) * amount;
        rightLeg.xRot = Mth.cos(swing * 0.66F) * 1.3F * amount;
        leftLeg.xRot = Mth.cos(swing * 0.66F + Mth.PI) * 1.3F * amount;

        float t = s.ageInTicks * 0.5F;
        switch (s.gesture) {
            case WAVE -> rightArm.zRot = 2.6F + Mth.sin(t * 1.5F) * 0.4F;
            case NOD -> head.xRot = Mth.sin(t * 1.4F) * 0.5F;
            case NO -> head.yRot = Mth.sin(t * 1.4F) * 0.8F;
            case DANCE -> {
                rightArm.zRot = 1.8F + Mth.sin(t) * 0.9F;
                leftArm.zRot = -1.8F + Mth.sin(t) * 0.9F;
                rightLeg.zRot = Math.max(0, Mth.sin(t)) * 0.6F;
                leftLeg.zRot = Math.min(0, Mth.sin(t)) * 0.6F;
                head.zRot = Mth.sin(t) * 0.3F;
            }
            case JUMP, CHEER -> {
                rightArm.zRot = 2.7F + Mth.sin(t * 2) * 0.2F;
                leftArm.zRot = -2.7F - Mth.sin(t * 2) * 0.2F;
            }
            case SHRUG -> {
                rightArm.zRot = 1.1F;
                leftArm.zRot = -1.1F;
                head.zRot = 0.3F;
            }
            case BOW -> {
                // наклон вокруг таза
                float a = 0.8F;
                body.xRot = a;
                float dy = 12 - 12 * Mth.cos(a), dz = -12 * Mth.sin(a);
                body.y += dy;
                body.z += dz;
                head.y += dy;
                head.z += dz;
                head.xRot = a;
                rightArm.y += 10 - 10 * Mth.cos(a);
                leftArm.y += 10 - 10 * Mth.cos(a);
                rightArm.z -= 10 * Mth.sin(a);
                leftArm.z -= 10 * Mth.sin(a);
            }
            case SIT -> {
                for (ModelPart part : new ModelPart[]{head, body, rightArm, leftArm, rightLeg, leftLeg}) part.y += 11;
                rightLeg.xRot = -1.55F;
                leftLeg.xRot = -1.55F;
                rightLeg.yRot = 0.2F;
                leftLeg.yRot = -0.2F;
            }
            case THINK -> {
                rightArm.xRot = -2.2F;
                rightArm.zRot = -0.3F;
                head.zRot = 0.2F;
            }
            case SAD -> {
                head.xRot = 0.7F;
                rightArm.zRot = 0.05F;
                leftArm.zRot = -0.05F;
            }
            default -> {}
        }
        switch (s.arm) {
            case 1 -> rightArm.xRot = -1.7F + Mth.sin(s.ageInTicks * 1.3F) * 0.15F; // ест
            case 2 -> { // натягивает лук
                rightArm.xRot = -1.57F;
                leftArm.xRot = -1.57F;
            }
            case 3 -> { // щит
                leftArm.xRot = -1.2F;
                leftArm.zRot = -0.1F;
            }
            default -> {}
        }
        if (s.swinging) rightArm.xRot = -1.2F + Mth.sin(s.ageInTicks * 0.9F) * 0.9F;
    }
}
