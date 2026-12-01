package com.radin6262.backrooms.stuff.client;

import com.radin6262.backrooms.stuff.BackroomsStuff;
import com.radin6262.backrooms.stuff.entity.ModEntities;

import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;

@EventBusSubscriber(
        modid = BackroomsStuff.MODID,
        value = Dist.CLIENT
)
public final class TheChaseSmilerClient {

    private TheChaseSmilerClient() {
    }

    @SubscribeEvent
    public static void registerRenderers(
            EntityRenderersEvent.RegisterRenderers event
    ) {
        event.registerEntityRenderer(
                ModEntities.THE_CHASE_SMILER.get(),
                TheChaseSmilerRenderer::new
        );
    }
}
