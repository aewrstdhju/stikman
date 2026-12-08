package com.example.stickmen.client;

import com.example.stickmen.StickmenMod;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;

@EventBusSubscriber(modid = StickmenMod.ID, value = Dist.CLIENT)
public class ClientSetup {
    @SubscribeEvent
    public static void layers(EntityRenderersEvent.RegisterLayerDefinitions event) {
        event.registerLayerDefinition(StickmanModel.LAYER, StickmanModel::createLayer);
    }

    @SubscribeEvent
    public static void renderers(EntityRenderersEvent.RegisterRenderers event) {
        event.registerEntityRenderer(StickmenMod.STICKMAN.get(), StickmanRenderer::new);
        event.registerEntityRenderer(StickmenMod.PORTAL.get(), PortalRenderer::new);
    }
}
