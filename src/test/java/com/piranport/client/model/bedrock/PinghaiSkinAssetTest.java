package com.piranport.client.model.bedrock;

import org.junit.jupiter.api.Test;

import javax.imageio.ImageIO;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;

class PinghaiSkinAssetTest {
    @Test
    void usesVanillaSkinLayout() throws Exception {
        var path = getClass().getResource("/assets/piranport/textures/entity/pinghai.png");
        assertNotNull(path);
        var skin = ImageIO.read(path);
        assertEquals(64, skin.getWidth());
        assertEquals(64, skin.getHeight());
    }

    @Test
    void oldYsmAssetsAreAbsent() {
        assertNull(getClass().getResource("/assets/piranport/geo/pinghai.geo.json"));
        assertNull(getClass().getResource("/assets/piranport/animations/pinghai.animation.json"));
    }
}
