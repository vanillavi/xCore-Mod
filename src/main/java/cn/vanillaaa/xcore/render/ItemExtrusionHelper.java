package cn.vanillaaa.xcore.render;

import com.mojang.blaze3d.platform.NativeImage;
import net.minecraft.client.renderer.block.model.BakedQuad;
import net.minecraft.core.Direction;

import java.util.ArrayList;
import java.util.List;

/**
 * 动态纹理 3D 挤压生成器。
 * 
 * <p>基于 NativeImage 的非透明像素，生成带有正面、背面和侧面边缘厚度的 3D 烘焙四边形（BakedQuad）列表。
 * 与原版 ItemModelGenerator 类似，但不依赖 TextureAtlasSprite，UV 固定映射在 0.0 到 1.0 之间。
 */
public class ItemExtrusionHelper {

    /**
     * 生成带厚度的 2D 物品模型 Quads。
     * 假设图片填满 [0, 1]x[0, 1] 的 UV 空间，且在 X/Y 平面上（Z 居中）。
     *
     * @param image 下载的 NativeImage
     * @return 生成的 BakedQuad 列表
     */
    public static List<BakedQuad> generateExtrudedQuads(NativeImage image) {
        int width = image.getWidth();
        int height = image.getHeight();
        List<BakedQuad> quads = new ArrayList<>();

        // 正面和背面 (修复上下颠倒: OpenGL y=0是在底部, 但UV v=0是在顶部. 所以我们将 v0 和 v1 置换)
        quads.add(createQuad(0, 0, 1, 1, 0, 1, 1, 0, 0.5f, Direction.SOUTH)); // 前面
        quads.add(createQuad(0, 0, 1, 1, 0, 1, 1, 0, 0.4375f, Direction.NORTH)); // 后面

        // 遍历所有像素，生成侧面厚度
        for (int y = 0; y < height; y++) {
            for (int x = 0; x < width; x++) {
                if (!isTransparent(image, x, y)) {
                    float x0 = (float) x / width;
                    float x1 = (float) (x + 1) / width;
                    float y0 = (float) y / height;
                    float y1 = (float) (y + 1) / height;

                    float yInv0 = 1.0f - y1;
                    float yInv1 = 1.0f - y0;

                    // 上边缘 (y - 1)
                    if (y == 0 || isTransparent(image, x, y - 1)) {
                        quads.add(createEdgeQuad(x0, yInv1, x1, yInv1, x0, y0, x1, y0, Direction.UP));
                    }
                    // 下边缘 (y + 1)
                    if (y == height - 1 || isTransparent(image, x, y + 1)) {
                        quads.add(createEdgeQuad(x0, yInv0, x1, yInv0, x0, y1, x1, y1, Direction.DOWN));
                    }
                    // 左边缘 (x - 1)
                    if (x == 0 || isTransparent(image, x - 1, y)) {
                        quads.add(createEdgeQuad(x0, yInv0, x0, yInv1, x0, y1, x0, y0, Direction.WEST));
                    }
                    // 右边缘 (x + 1)
                    if (x == width - 1 || isTransparent(image, x + 1, y)) {
                        quads.add(createEdgeQuad(x1, yInv0, x1, yInv1, x1, y1, x1, y0, Direction.EAST));
                    }
                }
            }
        }
        return quads;
    }

    private static boolean isTransparent(NativeImage image, int x, int y) {
        int color = image.getPixelRGBA(x, y);
        int alpha = (color >> 24) & 0xFF;
        return alpha <= 16; // 透明度阈值
    }

    private static BakedQuad createQuad(float x0, float y0, float x1, float y1, float u0, float v0, float u1, float v1, float z, Direction face) {
        int[] vertexData = new int[32];
        if (face == Direction.NORTH) {
            putVertex(vertexData, 0, x1, y1, z, u1, v1, face);
            putVertex(vertexData, 1, x1, y0, z, u1, v0, face);
            putVertex(vertexData, 2, x0, y0, z, u0, v0, face);
            putVertex(vertexData, 3, x0, y1, z, u0, v1, face);
        } else {
            putVertex(vertexData, 0, x0, y1, z, u0, v1, face);
            putVertex(vertexData, 1, x0, y0, z, u0, v0, face);
            putVertex(vertexData, 2, x1, y0, z, u1, v0, face);
            putVertex(vertexData, 3, x1, y1, z, u1, v1, face);
        }
        return new BakedQuad(vertexData, -1, face, null, true, true);
    }

    private static BakedQuad createEdgeQuad(float x0, float y0, float x1, float y1, float u0, float v0, float u1, float v1, Direction face) {
        float z0 = 0.4375f;
        float z1 = 0.5f;
        int[] vertexData = new int[32];

        switch (face) {
            case UP:
                putVertex(vertexData, 0, x0, y0, z0, u0, v0, face);
                putVertex(vertexData, 1, x0, y0, z1, u0, v0, face);
                putVertex(vertexData, 2, x1, y1, z1, u1, v1, face);
                putVertex(vertexData, 3, x1, y1, z0, u1, v1, face);
                break;
            case DOWN:
                putVertex(vertexData, 0, x0, y0, z1, u0, v0, face);
                putVertex(vertexData, 1, x0, y0, z0, u0, v0, face);
                putVertex(vertexData, 2, x1, y1, z0, u1, v1, face);
                putVertex(vertexData, 3, x1, y1, z1, u1, v1, face);
                break;
            case WEST:
                putVertex(vertexData, 0, x0, y0, z0, u0, v0, face);
                putVertex(vertexData, 1, x0, y0, z1, u0, v0, face);
                putVertex(vertexData, 2, x1, y1, z1, u1, v1, face);
                putVertex(vertexData, 3, x1, y1, z0, u1, v1, face);
                break;
            case EAST:
                putVertex(vertexData, 0, x0, y0, z1, u0, v0, face);
                putVertex(vertexData, 1, x0, y0, z0, u0, v0, face);
                putVertex(vertexData, 2, x1, y1, z0, u1, v1, face);
                putVertex(vertexData, 3, x1, y1, z1, u1, v1, face);
                break;
            default:
                break;
        }

        return new BakedQuad(vertexData, -1, face, null, true, true);
    }

    private static void putVertex(int[] data, int index, float x, float y, float z, float u, float v, Direction face) {
        int offset = index * 8;
        data[offset] = Float.floatToRawIntBits(x);
        data[offset + 1] = Float.floatToRawIntBits(y);
        data[offset + 2] = Float.floatToRawIntBits(z);
        data[offset + 3] = -1; // Color ARGB white
        data[offset + 4] = Float.floatToRawIntBits(u);
        data[offset + 5] = Float.floatToRawIntBits(v);
        data[offset + 6] = 0; // Lightmap (will be set dynamically by renderer)
        
        // Normal
        float nx = face.getStepX();
        float ny = face.getStepY();
        float nz = face.getStepZ();
        int normalInt = ((int)(nx * 127.0F) & 255) | (((int)(ny * 127.0F) & 255) << 8) | (((int)(nz * 127.0F) & 255) << 16);
        data[offset + 7] = normalInt;
    }
}
