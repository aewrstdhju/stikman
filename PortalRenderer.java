package com.example.stickmen.client;

import com.example.stickmen.PortalEntity;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.util.Mth;

public class PortalRenderer extends EntityRenderer<PortalEntity, PortalRenderer.State> {
    public static class State extends EntityRenderState {
        public float yaw;
    }

    public PortalRenderer(EntityRendererProvider.Context context) {
        super(context);
    }

    @Override
    public State createRenderState() {
        return new State();
    }

    @Override
    public void extractRenderState(PortalEntity entity, State state, float partialTick) {
        super.extractRenderState(entity, state, partialTick);
        state.yaw = entity.getYRot();
    }

    @Override
    public void submit(State state, PoseStack pose, SubmitNodeCollector collector, CameraRenderState camera) {
        float size = Mth.clamp(Math.min(state.ageInTicks / 30F, (220 - state.ageInTicks) / 20F), 0, 1);
        pose.pushPose();
        pose.translate(0, 1.2, 0);
        Quads.rotate(pose, Axis.YP.rotationDegrees(-state.yaw));
        int steps = 32;
        for (int i = 0; i < steps; i++) {
            float a = Mth.TWO_PI * i / steps, b = Mth.TWO_PI * (i + 1) / steps;
            Quads.draw(pose, collector, 0xEBFFFFFF, 0, 0, 0, 0, 0,
                    Mth.cos(a) * 0.8F * size, Mth.sin(a) * 1.2F * size,
                    Mth.cos(b) * 0.8F * size, Mth.sin(b) * 1.2F * size);
        }
        pose.popPose();
        super.submit(state, pose, collector, camera);
    }
}
