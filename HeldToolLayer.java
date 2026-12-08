package com.example.stickmen.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.RenderLayerParent;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.client.renderer.texture.OverlayTexture;

/** Инструмент в правой руке. */
public class HeldToolLayer extends RenderLayer<StickmanState, StickmanModel> {
    public HeldToolLayer(RenderLayerParent<StickmanState, StickmanModel> parent) {
        super(parent);
    }

    @Override
    public void submit(PoseStack pose, SubmitNodeCollector collector, int light, StickmanState state,
                       float yRot, float xRot) {
        if (state.held.isEmpty()) return;
        pose.pushPose();
        getParentModel().rightArm().translateAndRotate(pose);
        pose.mulPose(Axis.XP.rotationDegrees(-90));
        pose.mulPose(Axis.YP.rotationDegrees(180));
        pose.translate(0, 0.125, -0.625);
        state.held.submit(pose, collector, light, OverlayTexture.NO_OVERLAY, 0);
        pose.popPose();
    }
}
