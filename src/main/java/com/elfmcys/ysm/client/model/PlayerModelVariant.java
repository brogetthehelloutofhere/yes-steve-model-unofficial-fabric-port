package com.elfmcys.ysm.client.model;

import com.elfmcys.ysm.geckolib3.geo.render.built.GeoModel;
import com.elfmcys.ysm.client.texture.CustomTexture;

import java.util.Objects;

public final class PlayerModelVariant {
    private final GeoModel mainModel;
    private final GeoModel armModel;
    private final CustomTexture texture;

    public PlayerModelVariant(GeoModel mainModel, GeoModel armModel, CustomTexture texture) {
        this.mainModel = Objects.requireNonNull(mainModel, "mainModel");
        this.armModel = Objects.requireNonNull(armModel, "armModel");
        this.texture = Objects.requireNonNull(texture, "texture");
    }

    public GeoModel mainModel() {
        return mainModel;
    }

    public GeoModel armModel() {
        return armModel;
    }

    public CustomTexture texture() {
        return texture;
    }
}
