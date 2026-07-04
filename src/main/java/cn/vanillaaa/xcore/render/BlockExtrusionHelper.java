package cn.vanillaaa.xcore.render;

import net.minecraft.client.renderer.block.model.BakedQuad;
import net.minecraft.core.Direction;

import java.util.ArrayList;
import java.util.List;

public class BlockExtrusionHelper {

    /**
     * 生成标准方块的 6 个面的 Quads，UV 固定为 [0, 1]。
     */
    public static List<BakedQuad> generateCubeQuads() {
        List<BakedQuad> quads = new ArrayList<>();
        
        // 坐标系: [0, 1] 居中偏移 -0.5 等在原版会由翻译完成？
        // 不，原版模型坐标在 [0, 1]（即 0 到 16），然后渲染时整体 -0.5。
        // 所以这里我们生成 [0, 1] 范围的顶点。
        
        quads.add(createQuad(0, 0, 1, 1, 0, 0, 1, 1, 0, Direction.NORTH)); // 前 (Z=0)
        quads.add(createQuad(0, 0, 1, 1, 0, 0, 1, 1, 1, Direction.SOUTH)); // 后 (Z=1)
        quads.add(createQuad(0, 0, 1, 1, 0, 0, 1, 1, 0, Direction.DOWN));  // 下 (Y=0)
        quads.add(createQuad(0, 0, 1, 1, 0, 0, 1, 1, 1, Direction.UP));    // 上 (Y=1)
        quads.add(createQuad(0, 0, 1, 1, 0, 0, 1, 1, 0, Direction.WEST));  // 左 (X=0)
        quads.add(createQuad(0, 0, 1, 1, 0, 0, 1, 1, 1, Direction.EAST));  // 右 (X=1)

        return quads;
    }

    private static BakedQuad createQuad(float x0, float y0, float x1, float y1, float u0, float v0, float u1, float v1, float depth, Direction face) {
        int[] vertexData = new int[32];
        switch (face) {
            case NORTH:
                putVertex(vertexData, 0, x1, y1, 0, u0, v0, face);
                putVertex(vertexData, 1, x1, y0, 0, u0, v1, face);
                putVertex(vertexData, 2, x0, y0, 0, u1, v1, face);
                putVertex(vertexData, 3, x0, y1, 0, u1, v0, face);
                break;
            case SOUTH:
                putVertex(vertexData, 0, x0, y1, 1, u0, v0, face);
                putVertex(vertexData, 1, x0, y0, 1, u0, v1, face);
                putVertex(vertexData, 2, x1, y0, 1, u1, v1, face);
                putVertex(vertexData, 3, x1, y1, 1, u1, v0, face);
                break;
            case DOWN:
                putVertex(vertexData, 0, x0, 0, 1, u0, v0, face);
                putVertex(vertexData, 1, x0, 0, 0, u0, v1, face);
                putVertex(vertexData, 2, x1, 0, 0, u1, v1, face);
                putVertex(vertexData, 3, x1, 0, 1, u1, v0, face);
                break;
            case UP:
                putVertex(vertexData, 0, x0, 1, 0, u0, v0, face);
                putVertex(vertexData, 1, x0, 1, 1, u0, v1, face);
                putVertex(vertexData, 2, x1, 1, 1, u1, v1, face);
                putVertex(vertexData, 3, x1, 1, 0, u1, v0, face);
                break;
            case WEST:
                putVertex(vertexData, 0, 0, y1, 0, u0, v0, face);
                putVertex(vertexData, 1, 0, y0, 0, u0, v1, face);
                putVertex(vertexData, 2, 0, y0, 1, u1, v1, face);
                putVertex(vertexData, 3, 0, y1, 1, u1, v0, face);
                break;
            case EAST:
                putVertex(vertexData, 0, 1, y1, 1, u0, v0, face);
                putVertex(vertexData, 1, 1, y0, 1, u0, v1, face);
                putVertex(vertexData, 2, 1, y0, 0, u1, v1, face);
                putVertex(vertexData, 3, 1, y1, 0, u1, v0, face);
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
        data[offset + 6] = 0; // Lightmap
        
        // Normal
        float nx = face.getStepX();
        float ny = face.getStepY();
        float nz = face.getStepZ();
        int normalInt = ((int)(nx * 127.0F) & 255) | (((int)(ny * 127.0F) & 255) << 8) | (((int)(nz * 127.0F) & 255) << 16);
        data[offset + 7] = normalInt;
    }
}
