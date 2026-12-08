package com.example.stickmen.client;

import com.example.stickmen.Gesture;
import net.minecraft.client.renderer.entity.state.LivingEntityRenderState;
import net.minecraft.client.renderer.item.ItemStackRenderState;

import java.util.ArrayList;
import java.util.List;

/** Всё, что нужно для отрисовки одного стикмена в этом кадре. */
public class StickmanState extends LivingEntityRenderState {
    public record Thought(ItemStackRenderState icon, String count) {}

    public int variant;
    public Gesture gesture = Gesture.IDLE;
    public boolean downed;
    public boolean swinging;
    public final ItemStackRenderState held = new ItemStackRenderState();
    public final List<Thought> thoughts = new ArrayList<>();
}
