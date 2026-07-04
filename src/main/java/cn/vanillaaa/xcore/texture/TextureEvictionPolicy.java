package cn.vanillaaa.xcore.texture;

/**
 * 纹理淘汰策略接口（函数式）。
 *
 * <p>当 {@link DynamicTextureCache} 达到容量上限时，调用此接口决定是否淘汰最旧的条目。
 * 默认实现为 {@link #LRU}（超出 maxSize 立即淘汰）。
 *
 * <p>可通过 {@link DynamicTextureCache#setEvictionPolicy(TextureEvictionPolicy)} 在运行时替换策略，
 * 例如切换为"仅在内存紧张时淘汰"的自适应策略。
 *
 * @see DynamicTextureCache
 */
@FunctionalInterface
public interface TextureEvictionPolicy {

    /**
     * 决定是否淘汰当前最旧的缓存条目。
     *
     * @param currentSize 当前缓存条目数（含即将写入的新条目）
     * @param maxSize     配置的最大容量
     * @param eldestKey   最旧条目的 assetId（可用于日志或特殊保留逻辑）
     * @return {@code true} 表示应淘汰该条目
     */
    boolean shouldEvict(int currentSize, int maxSize, String eldestKey);

    /**
     * 默认 LRU 策略：当 {@code currentSize > maxSize} 时淘汰最近最少使用的条目。
     */
    TextureEvictionPolicy LRU = (currentSize, maxSize, eldestKey) -> currentSize > maxSize;
}
