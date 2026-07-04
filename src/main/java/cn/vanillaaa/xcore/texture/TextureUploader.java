package cn.vanillaaa.xcore.texture;

import com.mojang.logging.LogUtils;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.api.distmarker.OnlyIn;
import org.slf4j.Logger;

import com.mojang.blaze3d.platform.NativeImage;

/**
 * 纹理安全上传器（仅限物理客户端）。
 *
 * <p>负责将解码完成的 {@link NativeImage} 上传到 GPU 显存，创建 {@link DynamicTexture}，
 * 注册到 {@link net.minecraft.client.renderer.texture.TextureManager}，
 * 并存入 {@link DynamicTextureCache}。
 *
 * <h3>线程安全契约</h3>
 * <p>此类的所有公共方法必须在 <b>Minecraft 主线程（渲染线程）</b> 上调用。
 * 调用方（{@link TextureDownloadService}）通过 {@code Minecraft.getInstance()} 作为 Executor
 * 将任务 enqueue 到主线程，确保此约束被满足。
 *
 * <h3>失败处理</h3>
 * <p>若上传过程中发生异常（如 OpenGL 错误），会关闭 {@link NativeImage} 避免内存泄漏，
 * 并记录 ERROR 日志，但不会抛出异常中断调用链。
 *
 * @see TextureDownloadService
 * @see DynamicTextureCache
 */
@OnlyIn(Dist.CLIENT)
public final class TextureUploader {

    private static final Logger LOGGER = LogUtils.getLogger();

    private TextureUploader() {}

    /**
     * 将 {@link NativeImage} 上传为动态纹理并注册到缓存。
     *
     * <p><b>必须在 Minecraft 主线程调用。</b>
     *
     * <p>调用链：
     * <ol>
     *   <li>用 {@code nativeImage} 构建 {@link DynamicTexture}（触发 {@code glTexImage2D}）</li>
     *   <li>向 {@code TextureManager} 注册，分配 OpenGL 纹理 ID</li>
     *   <li>存入 {@link DynamicTextureCache}，若触发 LRU 淘汰则顺带释放旧纹理</li>
     * </ol>
     *
     * @param assetId     资产 ID（如 {@code xcore:sword_fire}）
     * @param isBlock     是否为方块模型（决定渲染时是否采用方块特性）
     * @param nativeImage 解码完成的图片（调用后归 DynamicTexture 所有，不可再 close）
     */
    public static void upload(String assetId, boolean isBlock, NativeImage nativeImage) {
        Minecraft mc = Minecraft.getInstance();

        try {
            ResourceLocation location = DynamicTextureCache.buildLocation(assetId);
            DynamicTexture texture = new DynamicTexture(nativeImage);

            // Generate quads before nativeImage ownership is lost
            java.util.List<net.minecraft.client.renderer.block.model.BakedQuad> itemQuads = cn.vanillaaa.xcore.render.ItemExtrusionHelper.generateExtrudedQuads(nativeImage);
            // Block quads are just a standard cube with the same texture mapped to all 6 faces
            java.util.List<net.minecraft.client.renderer.block.model.BakedQuad> blockQuads = cn.vanillaaa.xcore.render.BlockExtrusionHelper.generateCubeQuads();

            int r = 0, g = 0, b = 0, count = 0;
            for (int y = 0; y < nativeImage.getHeight(); y++) {
                for (int x = 0; x < nativeImage.getWidth(); x++) {
                    int color = nativeImage.getPixelRGBA(x, y); // ABGR format in NativeImage
                    int a = (color >> 24) & 0xFF;
                    if (a > 10) {
                        b += (color >> 16) & 0xFF;
                        g += (color >> 8) & 0xFF;
                        r += color & 0xFF;
                        count++;
                    }
                }
            }
            int avgColor = 0xFFFFFF;
            if (count > 0) {
                avgColor = ((r / count) << 16) | ((g / count) << 8) | (b / count);
            }

            // register() 内部调用 glBindTexture + glTexImage2D，必须在 GL 上下文线程执行
            mc.getTextureManager().register(location, texture);

            DynamicTextureCache.INSTANCE.put(assetId, isBlock, location, texture, itemQuads, blockQuads, avgColor);

            LOGGER.info("[xCore] Texture uploaded: '{}' → '{}'", assetId, location);

        } catch (Exception e) {
            // 上传失败时关闭 NativeImage，避免堆外内存泄漏
            LOGGER.error("[xCore] Failed to upload texture for asset '{}': {}", assetId, e.getMessage());
            try {
                nativeImage.close();
            } catch (Exception closeEx) {
                LOGGER.error("[xCore] Failed to close NativeImage after upload error:", closeEx);
            }
        }
    }

    /**
     * 检查当前是否在 Minecraft 主线程上运行（调试辅助）。
     *
     * @return {@code true} 若当前线程为 Minecraft 渲染/主线程
     */
    public static boolean isOnRenderThread() {
        return Minecraft.getInstance().isSameThread();
    }
}
