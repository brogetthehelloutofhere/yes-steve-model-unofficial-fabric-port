package com.elfmcys.ysm.client.texture;

import com.elfmcys.ysm.info.type.PBRTextureType;

import java.util.Map;

public interface PBRTextureSet {
    Map<PBRTextureType, ? extends CustomTexture> getPBRTextures();
}
