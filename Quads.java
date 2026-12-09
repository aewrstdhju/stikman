package com.example.stickmen.client;

import com.example.stickmen.StickmenMod;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.resources.Identifier;

/** Плоские цветные фигуры в мире. */
final class Quads {
    static final Identifier WHITE =
            Identifier.fromNamespaceAndPath(StickmenMod.ID, "textures/entity/white.png");

    /** PoseStack принимает матрицы, а не кватернионы. */
    static void rotate(PoseStack stack, org.joml.Quaternionfc rotation) {
        stack.mulPose(new org.joml.Matrix4f().rotation(rotation));
    }

    /** Четыре угла по кругу: x, y. Рисуется с обеих сторон. */
    static void draw(PoseStack stack, SubmitNodeCollector collector, int color, float z, float... xy) {
        collector.submitCustomGeometry(stack, RenderTypes.text(WHITE), (pose, consumer) -> {
            for (int i = 0; i < 4; i++) vertex(consumer, pose, xy[i * 2], xy[i * 2 + 1], z, color);
            for (int i = 3; i >= 0; i--) vertex(consumer, pose, xy[i * 2], xy[i * 2 + 1], z, color);
        });
    }

    static void rect(PoseStack stack, SubmitNodeCollector collector, int color, float z,
                     float x0, float y0, float x1, float y1) {
        draw(stack, collector, color, z, x0, y0, x1, y0, x1, y1, x0, y1);
    }

    private static void vertex(VertexConsumer consumer, PoseStack.Pose pose, float x, float y, float z, int color) {
        consumer.addVertex(pose, x, y, z).setColor(color).setUv(0.5F, 0.5F).setLight(0xF000F0);
    }
}
