package cn.vanillaaa.xcore.core;

import java.util.Objects;

/**
 * 云端资产描述符（纯 POJO，无 Minecraft 依赖）。
 *
 * <p>一个描述符代表一个可在运行时动态加载的虚拟物品资产，包含其唯一标识、
 * 贴图下载地址、显示名称以及版本戳。版本戳用于客户端增量判断是否需要重新拉取贴图。
 *
 * @param assetId       资产唯一 ID，建议格式为 {@code namespace:path}（如 {@code xcore:sword_fire}）
 * @param textureUrl    贴图的 HTTP/S 下载地址，要求目标为 PNG 格式
 * @param displayName   物品显示名称（原始字符串，渲染层负责转换为 Component）
 * @param assetVersion  资产版本戳（如 commit hash 前 8 位 或 Unix 时间戳字符串）
 * @param metaJson      附加元数据的 JSON 字符串（可为空字符串，不可为 null）
 */
public record CloudAssetDescriptor(
        String assetId,
        String textureUrl,
        String displayName,
        String assetVersion,
        String metaJson
) {
    /**
     * 紧凑构造器：校验必填字段非 null 且非空。
     */
    public CloudAssetDescriptor {
        Objects.requireNonNull(assetId,      "assetId must not be null");
        Objects.requireNonNull(textureUrl,   "textureUrl must not be null");
        Objects.requireNonNull(displayName,  "displayName must not be null");
        Objects.requireNonNull(assetVersion, "assetVersion must not be null");
        if (metaJson == null) metaJson = "{}";

        if (assetId.isBlank())       throw new IllegalArgumentException("assetId must not be blank");
        if (textureUrl.isBlank())    throw new IllegalArgumentException("textureUrl must not be blank");
        if (assetVersion.isBlank())  throw new IllegalArgumentException("assetVersion must not be blank");
    }

    /**
     * 判断当前描述符的版本是否与另一描述符相同（用于增量更新比对）。
     *
     * @param other 待比较的描述符
     * @return 若 assetId 相同且 assetVersion 相同，则返回 {@code true}
     */
    public boolean isSameVersion(CloudAssetDescriptor other) {
        if (other == null) return false;
        return this.assetId.equals(other.assetId)
                && this.assetVersion.equals(other.assetVersion);
    }

    @Override
    public String toString() {
        return "CloudAssetDescriptor{id='" + assetId + "', version='" + assetVersion
                + "', url='" + textureUrl + "'}";
    }
}
