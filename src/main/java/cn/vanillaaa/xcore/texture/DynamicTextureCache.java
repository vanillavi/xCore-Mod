package cn.vanillaaa.xcore.texture;

import cn.vanillaaa.xcore.config.XCoreConfig;
import com.mojang.logging.LogUtils;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.api.distmarker.OnlyIn;
import org.slf4j.Logger;

import net.minecraft.client.renderer.block.model.BakedQuad;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;

/**
 * 客户端动态纹理 LRU 缓存池（单例，仅限物理客户端）。
 *
 * <h3>设计约束</h3>
 * <ul>
 *   <li><b>所有写操作（put / invalidate）必须在 Minecraft 主线程（渲染线程）上调用。</b>
 *       违反此约束将导致 OpenGL 上下文错误或显存泄漏。</li>
 *   <li>读操作（get / contains）可在任意线程调用（只读访问）。</li>
 *   <li>淘汰发生在 {@code put()} 调用期间（LinkedHashMap 的 {@code removeEldestEntry} 机制），
 *       因此淘汰回调也在主线程上执行，可以安全调用 {@code DynamicTexture.close()}。</li>
 * </ul>
 *
 * <h3>ResourceLocation 命名规则</h3>
 * <p>所有动态纹理的 ResourceLocation 格式为 {@code xcore:dynamic/<sanitized_assetId>}，
 * 其中 sanitized_assetId 为 assetId 经过字符过滤后的安全路径。
 *
 * @see TextureUploader
 * @see TextureEvictionPolicy
 */
@OnlyIn(Dist.CLIENT)
public final class DynamicTextureCache {

    public static final DynamicTextureCache INSTANCE = new DynamicTextureCache();

    private static final Logger LOGGER = LogUtils.getLogger();

    /** 单条缓存条目，持有 ResourceLocation、DynamicTexture 以及生成的 3D 模型 Quads 和平均颜色。 */
    private record CacheEntry(boolean isBlock, ResourceLocation location, DynamicTexture texture, List<BakedQuad> itemQuads, List<BakedQuad> blockQuads, java.util.Map<net.minecraft.core.Direction, List<BakedQuad>> blockQuadsByFace, int avgColor) {}

    /** LRU 主缓存：assetId → CacheEntry，accessOrder=true 使最近访问的条目保持在尾部。 */
    private final LinkedHashMap<String, CacheEntry> cache;

    /** 当前淘汰策略，默认为 LRU。 */
    private volatile TextureEvictionPolicy evictionPolicy = TextureEvictionPolicy.LRU;

    private DynamicTextureCache() {
        final int maxSize = XCoreConfig.CACHE_MAX_SIZE.get();
        this.cache = new LinkedHashMap<>(Math.min(maxSize, 512), 0.75f, true) {
            @Override
            protected boolean removeEldestEntry(Map.Entry<String, CacheEntry> eldest) {
                if (evictionPolicy.shouldEvict(size(), maxSize, eldest.getKey())) {
                    // 此处在主线程（由 TextureUploader.upload 保证），可以安全释放显存
                    evictEntry(eldest.getKey(), eldest.getValue());
                    return true;
                }
                return false;
            }
        };
    }

    // -------------------------------------------------------------------------
    // 写操作（必须在主线程调用）
    // -------------------------------------------------------------------------

    /**
     * 将一条新纹理写入缓存。
     *
     * 放入新的缓存条目。如果发生覆盖，自动释放旧的资源。
     *
     * @param assetId  资产 ID
     * @param isBlock  是否为方块模型
     * @param location 在 MC 中注册的标识符
     * @param texture  已上传到显存的 DynamicTexture 实例
     * @param itemQuads 生成的 2D 挤压 3D 物品模型
     * @param blockQuads 生成的标准六面体方块模型
     */
    public void put(String assetId, boolean isBlock, ResourceLocation location, DynamicTexture texture, List<BakedQuad> itemQuads, List<BakedQuad> blockQuads, int avgColor) {
        java.util.Map<net.minecraft.core.Direction, List<BakedQuad>> quadsByFace = new java.util.EnumMap<>(net.minecraft.core.Direction.class);
        for (net.minecraft.core.Direction dir : net.minecraft.core.Direction.values()) {
            quadsByFace.put(dir, new java.util.ArrayList<>());
        }
        for (BakedQuad quad : blockQuads) {
            if (quad.getDirection() != null) {
                quadsByFace.get(quad.getDirection()).add(quad);
            }
        }
        for (net.minecraft.core.Direction dir : net.minecraft.core.Direction.values()) {
            quadsByFace.put(dir, List.copyOf(quadsByFace.get(dir))); // Make immutable
        }

        CacheEntry old = cache.put(assetId, new CacheEntry(isBlock, location, texture, itemQuads, blockQuads, quadsByFace, avgColor));
        if (old != null && old.texture() != texture) {
            // 如果同一 assetId 被覆盖，释放旧的显存
            evictEntry(assetId + "[old]", old);
        }
        if (XCoreConfig.DEBUG_VERBOSE_TEXTURE_LOG.get()) {
            LOGGER.debug("[xCore] DynamicTextureCache.put: '{}' -> '{}' (size={})",
                    assetId, location, cache.size());
        }
    }

    /**
     * 手动使某条资产的缓存失效并释放显存。
     *
     * <p><b>必须在 Minecraft 主线程调用。</b>
     *
     * @param assetId 要失效的资产 ID
     * @return 若缓存中确实存在该条目并已释放，返回 {@code true}
     */
    public boolean invalidate(String assetId) {
        CacheEntry entry = cache.remove(assetId);
        if (entry != null) {
            evictEntry(assetId, entry);
            return true;
        }
        return false;
    }

    /**
     * 清空全部缓存，释放所有显存。
     *
     * <p><b>必须在 Minecraft 主线程调用。</b>
     */
    public void invalidateAll() {
        cache.forEach(this::evictEntry);
        cache.clear();
        LOGGER.info("[xCore] DynamicTextureCache: all {} textures evicted.", cache.size());
    }

    // -------------------------------------------------------------------------
    // 读操作（任意线程）
    // -------------------------------------------------------------------------

    /**
     * 根据 assetId 查询对应的 {@link ResourceLocation}。
     *
     * @param assetId 资产 ID
     * @return 若缓存命中，返回 {@link Optional} 包裹的 ResourceLocation；否则返回空
     */
    public Optional<ResourceLocation> getLocation(String assetId) {
        CacheEntry entry = cache.get(assetId);
        return entry == null ? Optional.empty() : Optional.of(entry.location());
    }

    /**
     * 判断某资产的贴图是否已加载进缓存。
     *
     * @param assetId 资产 ID
     * @return {@code true} 表示贴图就绪，可直接渲染
     */
    public boolean isLoaded(String assetId) {
        return cache.containsKey(assetId);
    }

    /**
     * 获取资产的 2D 物品 3D 挤压 Quads
     */
    public List<BakedQuad> getItemQuads(String assetId) {
        CacheEntry entry = cache.get(assetId);
        return entry == null ? List.of() : entry.itemQuads();
    }

    /**
     * 获取资产的方块形态 Quads
     */
    public List<BakedQuad> getBlockQuads(String assetId) {
        CacheEntry entry = cache.get(assetId);
        return entry == null ? List.of() : entry.blockQuads();
    }

    /**
     * 获取资产特定面的方块形态 Quads (优化内存分配)
     */
    public List<BakedQuad> getBlockQuads(String assetId, net.minecraft.core.Direction side) {
        CacheEntry entry = cache.get(assetId);
        if (entry == null) return List.of();
        if (side == null) return List.of();
        return entry.blockQuadsByFace().getOrDefault(side, List.of());
    }

    /** 判断该资产是否配置为方块 (isBlock=true) */
    public boolean isBlock(String assetId) {
        CacheEntry entry = cache.get(assetId);
        return entry != null && entry.isBlock();
    }
    
    /** 获取资产的主色调用于粒子 */
    public int getAverageColor(String assetId) {
        CacheEntry entry = cache.get(assetId);
        return entry == null ? 0xFFFFFF : entry.avgColor();
    }

    /** @return 当前缓存中已加载的纹理总数 */
    public int size() {
        return cache.size();
    }

    // -------------------------------------------------------------------------
    // 工具方法
    // -------------------------------------------------------------------------

    /**
     * 将 assetId 转换为合法的 {@link ResourceLocation}。
     *
     * <p>命名空间固定为 {@code xcore}，路径格式为 {@code dynamic/<sanitized>}。
     * 允许的字符：{@code [a-z0-9/._-]}，其余字符替换为 {@code _}。
     *
     * @param assetId 原始资产 ID（如 {@code xcore:sword_fire}）
     * @return 可安全注册的 ResourceLocation（如 {@code xcore:dynamic/xcore_sword_fire}）
     */
    public static ResourceLocation buildLocation(String assetId) {
        String sanitized = assetId.toLowerCase(Locale.ROOT)
                .replaceAll("[^a-z0-9/._\\-]", "_");
        return ResourceLocation.fromNamespaceAndPath("xcore", "dynamic/" + sanitized);
    }

    // -------------------------------------------------------------------------
    // 内部辅助
    // -------------------------------------------------------------------------

    /** 替换淘汰策略（运行时可热换）。 */
    public void setEvictionPolicy(TextureEvictionPolicy policy) {
        this.evictionPolicy = policy;
    }

    private void evictEntry(String assetId, CacheEntry entry) {
        try {
            Minecraft.getInstance().getTextureManager().release(entry.location());
            entry.texture().close();
            LOGGER.debug("[xCore] DynamicTextureCache evicted: '{}'", assetId);
        } catch (Exception e) {
            LOGGER.error("[xCore] Failed to evict texture '{}': {}", assetId, e.getMessage());
        }
    }
}
