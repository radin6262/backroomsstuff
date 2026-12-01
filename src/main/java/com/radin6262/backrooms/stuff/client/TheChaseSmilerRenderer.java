package com.radin6262.backrooms.stuff.client;

import com.radin6262.backrooms.stuff.entity.TheChaseSmiler;

import net.minecraft.client.renderer.entity.EntityRendererProvider;

import software.bernie.geckolib.renderer.GeoEntityRenderer;

public class TheChaseSmilerRenderer
        extends GeoEntityRenderer<TheChaseSmiler> {

    public TheChaseSmilerRenderer(EntityRendererProvider.Context context) {
        super(context, new TheChaseSmilerModel());
    }
}
