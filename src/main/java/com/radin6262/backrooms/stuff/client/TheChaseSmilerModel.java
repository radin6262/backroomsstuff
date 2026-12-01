package com.radin6262.backrooms.stuff.client;

import com.radin6262.backrooms.stuff.BackroomsStuff;
import com.radin6262.backrooms.stuff.entity.TheChaseSmiler;

import net.minecraft.resources.ResourceLocation;

import software.bernie.geckolib.model.GeoModel;

public class TheChaseSmilerModel extends GeoModel<TheChaseSmiler> {

    private static final ResourceLocation MODEL =
            ResourceLocation.fromNamespaceAndPath(
                    BackroomsStuff.MODID,
                    "geo/entity/the_chase_smiler.geo.json"
            );

    private static final ResourceLocation TEXTURE =
            ResourceLocation.fromNamespaceAndPath(
                    BackroomsStuff.MODID,
                    "textures/entity/the_chase_smiler.png"
            );

    private static final ResourceLocation ANIMATIONS =
            ResourceLocation.fromNamespaceAndPath(
                    BackroomsStuff.MODID,
                    "animations/entity/the_chase_smiler.animation.json"
            );

    @Override
    public ResourceLocation getModelResource(TheChaseSmiler smiler) {
        return MODEL;
    }

    @Override
    public ResourceLocation getTextureResource(TheChaseSmiler smiler) {
        return TEXTURE;
    }

    @Override
    public ResourceLocation getAnimationResource(TheChaseSmiler smiler) {
        return ANIMATIONS;
    }
}
