package com.piranport.client;

import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.ByteBufferBuilder;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.MeshData;
import com.mojang.blaze3d.vertex.VertexFormat;
import com.mojang.blaze3d.vertex.VertexFormatElement;
import net.minecraft.client.renderer.texture.SpriteContents;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.client.resources.metadata.animation.FrameSize;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.ResourceMetadata;
import net.minecraft.world.inventory.InventoryMenu;
import org.joml.Matrix4f;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import java.io.IOException;
import java.io.InputStream;
import java.nio.ByteBuffer;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class SmokeScreenRendererTest {
    @ParameterizedTest
    @ValueSource(booleans = {false, true})
    void allFacesSampleOnlyWhiteAndKeepObserverOpacity(boolean inside) throws IOException {
        VertexFormat format = DefaultVertexFormat.BLOCK;
        try (SpriteContents contents = loadWhiteSprite();
             ByteBufferBuilder bytes = new ByteBufferBuilder(24 * format.getVertexSize())) {
            // 精灵只占图集的一小块，直接写 0..1 会越界。
            TextureAtlasSprite white = new TextureAtlasSprite(InventoryMenu.BLOCK_ATLAS, contents, 256, 128, 80, 32) {};
            for (int y = 0; y < contents.height(); y++) {
                for (int x = 0; x < contents.width(); x++) {
                    assertEquals(0xFFFFFFFF, white.getPixelRGBA(0, x, y));
                }
            }
            BufferBuilder buffer = new BufferBuilder(bytes, VertexFormat.Mode.QUADS, format);
            SmokeScreenRenderer.renderSmoke(buffer, white, new Matrix4f(), inside, 0);
            try (MeshData mesh = buffer.buildOrThrow()) {
                assertEquals(24, mesh.drawState().vertexCount());
                ByteBuffer vertices = mesh.vertexBuffer();
                for (int i = 0; i < 24; i++) {
                    int base = i * format.getVertexSize();
                    int uv = base + format.getOffset(VertexFormatElement.UV0);
                    float u = vertices.getFloat(uv);
                    float v = vertices.getFloat(uv + Float.BYTES);
                    assertTrue(u >= white.getU0() && u <= white.getU1(), "U 越界 " + u);
                    assertTrue(v >= white.getV0() && v <= white.getV1(), "V 越界 " + v);
                    int color = base + format.getOffset(VertexFormatElement.COLOR);
                    assertEquals(inside ? 63 : 255, Byte.toUnsignedInt(vertices.get(color + 3)));
                }
            }
        }
    }

    private static SpriteContents loadWhiteSprite() throws IOException {
        assertEquals(InventoryMenu.BLOCK_ATLAS, SmokeScreenRenderer.SMOKE_MATERIAL.atlasLocation());
        ResourceLocation id = SmokeScreenRenderer.SMOKE_MATERIAL.texture();
        String path = "/assets/" + id.getNamespace() + "/textures/" + id.getPath() + ".png";
        try (InputStream stream = SmokeScreenRendererTest.class.getResourceAsStream(path)) {
            assertNotNull(stream, path);
            NativeImage image = NativeImage.read(stream);
            return new SpriteContents(id, new FrameSize(image.getWidth(), image.getHeight()), image, ResourceMetadata.EMPTY);
        }
    }
}
