package com.example.stickmen.client;

import com.example.stickmen.House;
import com.example.stickmen.StickmanEntity;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.MobRenderer;
import net.minecraft.client.renderer.item.ItemModelResolver;
import net.minecraft.client.renderer.item.ItemStackRenderState;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;

public class StickmanRenderer extends MobRenderer<StickmanEntity, StickmanState, StickmanModel> {
    private static final int[] COLORS = {0xFF9B4DFF, 0xFF18C9C0, 0xFFFF5FA8, 0xFFE8E8E8};
    /** Цифры 3x5 для облачка мыслей. */
    private static final String[] DIGITS = {
            "111101101101111", "010110010010111", "111001111100111", "111001111001111", "101101111001001",
            "111100111001111", "111100111101111", "111001001001001", "111101111101111", "111101111001111"};

    private final ItemModelResolver items;

    public StickmanRenderer(EntityRendererProvider.Context context) {
        super(context, new StickmanModel(context.bakeLayer(StickmanModel.LAYER)), 0.4F);
        items = context.getItemModelResolver();
        addLayer(new HeldToolLayer(this, false));
        addLayer(new HeldToolLayer(this, true));
    }

    @Override
    public StickmanState createRenderState() {
        return new StickmanState();
    }

    @Override
    public void extractRenderState(StickmanEntity entity, StickmanState state, float partialTick) {
        super.extractRenderState(entity, state, partialTick);
        state.variant = entity.variant();
        state.gesture = entity.gesture();
        state.downed = entity.isDowned();
        state.swinging = entity.isArmSwinging();
        state.food = entity.food();
        state.healthFraction = Math.max(0F, Math.min(1F, entity.getHealth() / entity.getMaxHealth()));
        state.arm = entity.arm();
        items.updateForTopItem(state.offhand, entity.getOffhandItem(), ItemDisplayContext.THIRD_PERSON_LEFT_HAND,
                entity.level(), entity, entity.getId());
        items.updateForTopItem(state.held, entity.getMainHandItem(), ItemDisplayContext.THIRD_PERSON_RIGHT_HAND,
                entity.level(), entity, entity.getId());

        state.thoughts.clear();
        for (String entry : entity.needsText().split(";")) {
            String[] pair = entry.split(":");
            if (pair[0].isEmpty()) continue;
            int id = Integer.parseInt(pair[0]);
            ItemStack stack = new ItemStack(id >= 200 ? StickmanEntity.FOODS[id - 200]
                    : id >= 100 ? StickmanEntity.PICKAXES[id - 100] : House.needs().get(id).icon());
            ItemStackRenderState icon = new ItemStackRenderState();
            items.updateForTopItem(icon, stack, ItemDisplayContext.GUI, entity.level(), entity, entity.getId());
            state.thoughts.add(new StickmanState.Thought(icon, pair.length > 1 ? pair[1] : ""));
        }
    }

    @Override
    public Identifier getTextureLocation(StickmanState state) {
        return Quads.WHITE;
    }

    @Override
    protected int getModelTint(StickmanState state) {
        return COLORS[state.variant];
    }

    @Override
    protected void scale(StickmanState state, PoseStack pose) {
        pose.scale(0.9375F, 0.9375F, 0.9375F); // как у Стива
    }

    @Override
    protected void setupRotations(StickmanState state, PoseStack pose, float bodyRot, float entityScale) {
        super.setupRotations(state, pose, bodyRot, entityScale);
        if (state.downed) {
            // лежит на спине
            pose.translate(0, 0.08, 0.9);
            Quads.rotate(pose, Axis.XP.rotationDegrees(-90));
        }
    }

    @Override
    public void submit(StickmanState state, PoseStack pose, SubmitNodeCollector collector, CameraRenderState camera) {
        super.submit(state, pose, collector, camera);
        if (!state.downed) bars(state, pose, collector, camera);
        if (state.thoughts.isEmpty()) return;

        int count = state.thoughts.size();
        float width = Math.min(3, count) * 0.6F, height = (count + 2) / 3 * 0.42F;
        pose.pushPose();
        pose.translate(0, 2.75, 0);
        Quads.rotate(pose, camera.orientation); // x вправо, y вверх, z к камере

        // облачко и два пузырька под ним
        Quads.rect(pose, collector, 0xFFFFFFFF, -0.2F, -width / 2 - 0.1F, 0, width / 2 + 0.1F, height);
        Quads.rect(pose, collector, 0xFFFFFFFF, -0.21F, -width / 2, -0.08F, width / 2, height + 0.08F);
        Quads.rect(pose, collector, 0xFFFFFFFF, -0.2F, -0.12F, -0.22F, 0.02F, -0.12F);
        Quads.rect(pose, collector, 0xFFFFFFFF, -0.2F, -0.04F, -0.34F, 0.03F, -0.28F);

        for (int i = 0; i < count; i++) {
            StickmanState.Thought thought = state.thoughts.get(i);
            float x = -width / 2 + (i % 3) * 0.6F + 0.18F;
            float y = height - (i / 3) * 0.42F - 0.21F;

            pose.pushPose();
            pose.translate(x, y, 0);
            pose.scale(0.28F, 0.28F, 0.28F);
            thought.icon().submit(pose, collector, 0xF000F0, OverlayTexture.NO_OVERLAY, 0);
            pose.popPose();

            number(pose, collector, thought.count(), x + 0.14F, y - 0.06F);
        }
        pose.popPose();
    }

    /** Шкала голода (10 делений по 2 единицы) и полоска здоровья над головой. */
    private static void bars(StickmanState state, PoseStack pose, SubmitNodeCollector collector, CameraRenderState camera) {
        pose.pushPose();
        pose.translate(0, 2.32, 0);
        Quads.rotate(pose, camera.orientation);
        float step = 0.08F, left = -5 * step;
        for (int i = 0; i < 10; i++) {
            float x = left + i * step;
            Quads.rect(pose, collector, 0xFF2A2018, 0F, x, 0F, x + 0.07F, 0.07F);
            float fill = Math.max(0F, Math.min(1F, (state.food - 2 * i) / 2F));
            if (fill > 0F) Quads.rect(pose, collector, 0xFFE6A23C, 0.01F, x, 0F, x + 0.07F * fill, 0.07F);
        }
        Quads.rect(pose, collector, 0xFF301010, 0F, left, -0.07F, -left, -0.03F);
        Quads.rect(pose, collector, 0xFFD03030, 0.01F, left, -0.07F, left + (-2 * left) * state.healthFraction, -0.03F);
        pose.popPose();
    }

    private static void number(PoseStack pose, SubmitNodeCollector collector, String text, float x, float y) {
        float size = 0.025F;
        for (int n = 0; n < text.length(); n++) {
            String digit = DIGITS[Character.digit(text.charAt(n), 10)];
            for (int cell = 0; cell < 15; cell++) {
                if (digit.charAt(cell) != '1') continue;
                float left = x + n * size * 4 + (cell % 3) * size;
                float bottom = y + (4 - cell / 3) * size;
                Quads.rect(pose, collector, 0xFF000000, 0.16F, left, bottom, left + size, bottom + size);
            }
        }
    }
}
