package com.example.stickmen.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.RenderLayerParent;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.client.renderer.texture.OverlayTexture;

/** Инструмент в правой руке. */
public class HeldToolLayer extends RenderLayer<StickmanState, StickmanModel> {
    private final boolean left;

    public HeldToolLayer(RenderLayerParent<StickmanState, StickmanModel> parent, boolean left) {
        super(parent);
        this.left = left;
    }

    @Override
    public void submit(PoseStack pose, SubmitNodeCollector collector, int light, StickmanState state,
                       float yRot, float xRot) {
        var item = left ? state.offhand : state.held;
        if (item.isEmpty()) return;
        pose.pushPose();
        (left ? getParentModel().leftArm() : getParentModel().rightArm()).translateAndRotate(pose);
        Quads.rotate(pose, Axis.XP.rotationDegrees(-90));
        Quads.rotate(pose, Axis.YP.rotationDegrees(180));
        pose.translate(0, 0.125, -0.625);
        item.submit(pose, collector, light, OverlayTexture.NO_OVERLAY, 0);
        pose.popPose();
    }
}
