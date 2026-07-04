package cn.vanillaaa.xcore.core;

import java.util.Collections;
import java.util.List;
import java.util.Objects;

/**
 * 资产包批次（纯 POJO，无 Minecraft 依赖）。
 *
 * <p>服务端每次向客户端下发时，将当前全量或增量描述符列表打包成一个 {@code CloudAssetPacket}。
 * 客户端收到后，根据 {@link #incremental} 标志决定是合并还是替换本地 {@link AssetRegistry}。
 *
 * @param batchId     本次批次的唯一 ID（服务端生成，可用 UUID 或递增序号）
 * @param serverTime  服务端生成时的 Unix 毫秒时间戳（用于客户端日志与延迟统计）
 * @param incremental 若为 {@code true}，表示增量包（仅含变化项）；
 *                    若为 {@code false}，表示全量包（替换客户端全部资产）
 * @param descriptors 本次包含的资产描述符列表
 */
public record CloudAssetPacket(
        String batchId,
        long serverTime,
        boolean incremental,
        List<CloudAssetDescriptor> descriptors
) {
    public CloudAssetPacket {
        Objects.requireNonNull(batchId, "batchId must not be null");
        Objects.requireNonNull(descriptors, "descriptors must not be null");
        // 防御性拷贝，确保不可变
        descriptors = Collections.unmodifiableList(List.copyOf(descriptors));
    }

    /**
     * 快速构建一个全量资产包。
     *
     * @param batchId     批次 ID
     * @param descriptors 完整资产列表
     * @return 全量 {@link CloudAssetPacket}
     */
    public static CloudAssetPacket fullSync(String batchId, List<CloudAssetDescriptor> descriptors) {
        return new CloudAssetPacket(batchId, System.currentTimeMillis(), false, descriptors);
    }

    /**
     * 快速构建一个增量资产包。
     *
     * @param batchId     批次 ID
     * @param descriptors 本次变化的资产列表
     * @return 增量 {@link CloudAssetPacket}
     */
    public static CloudAssetPacket incremental(String batchId, List<CloudAssetDescriptor> descriptors) {
        return new CloudAssetPacket(batchId, System.currentTimeMillis(), true, descriptors);
    }

    /** @return 本次包含的资产数量 */
    public int size() {
        return descriptors.size();
    }

    @Override
    public String toString() {
        return "CloudAssetPacket{batchId='" + batchId + "', incremental=" + incremental
                + ", count=" + descriptors.size() + '}';
    }
}
