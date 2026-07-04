package cn.vanillaaa.xcore.cloud;

import cn.vanillaaa.xcore.core.CloudAssetDescriptor;
import cn.vanillaaa.xcore.core.CloudAssetPacket;
import com.mojang.logging.LogUtils;
import org.slf4j.Logger;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CopyOnWriteArrayList;

/**
 * 服务端云资产管理器（单例）。
 *
 * <p>负责在服务端维护「当前权威资产列表」，并对外提供快照供网络层推送使用。
 *
 * <h3>当前阶段（Phase 1）</h3>
 * <p>此版本使用内存列表作为数据源，不进行真实 HTTP 请求。
 * 调用者可通过 {@link #addDescriptor(CloudAssetDescriptor)} 手动添加资产，
 * 用于开发期调试。Phase 2 起，HTTP 拉取逻辑将注入 {@link #fetchAndRefresh()}。
 *
 * <h3>线程安全</h3>
 * <p>内部列表使用 {@link CopyOnWriteArrayList}，读快照无锁，写操作有少量拷贝开销（可接受，因为
 * 写操作频率极低 —— 仅在管理员操作或定时刷新时触发）。
 */
public final class CloudAssetManager {

    public static final CloudAssetManager INSTANCE = new CloudAssetManager();

    private static final Logger LOGGER = LogUtils.getLogger();

    /** 服务端当前权威资产列表 */
    private final CopyOnWriteArrayList<CloudAssetDescriptor> descriptors = new CopyOnWriteArrayList<>();

    private CloudAssetManager() {}

    // -------------------------------------------------------------------------
    // 资产管理 API
    // -------------------------------------------------------------------------

    /**
     * 手动添加一条资产描述符（开发调试用）。
     *
     * @param descriptor 要添加的资产
     */
    public void addDescriptor(CloudAssetDescriptor descriptor) {
        descriptors.add(descriptor);
        LOGGER.info("[xCore] CloudAssetManager: added asset '{}'", descriptor.assetId());
    }

    /**
     * 新增或覆盖一条资产描述符（按 assetId 匹配，存在则替换，不存在则追加）。
     *
     * <p>线程安全：CopyOnWriteArrayList 的写操作本身是同步的，
     * 但为保证 remove+add 的原子性，此方法使用 synchronized 块。
     *
     * @param descriptor 要写入的描述符
     */
    public synchronized void addOrUpdate(CloudAssetDescriptor descriptor) {
        // 按 assetId 查找并移除旧条目
        descriptors.removeIf(d -> d.assetId().equals(descriptor.assetId()));
        descriptors.add(descriptor);
        LOGGER.info("[xCore] CloudAssetManager: addOrUpdate '{}' (v{})",
                descriptor.assetId(), descriptor.assetVersion());
    }

    /**
     * 替换全部资产列表（HTTP 拉取后调用）。
     *
     * @param newDescriptors 新的完整资产列表
     */
    public void replaceAll(List<CloudAssetDescriptor> newDescriptors) {
        descriptors.clear();
        descriptors.addAll(newDescriptors);
        LOGGER.info("[xCore] CloudAssetManager: replaced with {} assets.", descriptors.size());
    }

    /**
     * 清空全部资产。
     */
    public void clear() {
        descriptors.clear();
        LOGGER.info("[xCore] CloudAssetManager: cleared.");
    }

    // -------------------------------------------------------------------------
    // 快照 API（网络层使用）
    // -------------------------------------------------------------------------

    /**
     * 返回当前资产列表的只读快照（线程安全）。
     *
     * @return 不可修改的资产描述符列表副本
     */
    public List<CloudAssetDescriptor> snapshot() {
        return Collections.unmodifiableList(new ArrayList<>(descriptors));
    }

    /**
     * 构建一个全量同步数据包快照，供网络层直接发送。
     *
     * @return 全量 {@link CloudAssetPacket}，batchId 自动生成
     */
    public CloudAssetPacket buildFullSyncPacket() {
        return CloudAssetPacket.fullSync(
                UUID.randomUUID().toString().substring(0, 8),
                snapshot()
        );
    }

    /**
     * Phase 2 实现：从云端 HTTP 拉取资产清单并刷新内部列表。
     *
     * <p><b>当前为占位符</b>，直接返回而不做任何操作。
     * Phase 2 将注入 {@link cn.vanillaaa.xcore.cloud.CloudAssetFetcher} 的异步拉取逻辑。
     */
    public void fetchAndRefresh() {
        LOGGER.debug("[xCore] CloudAssetManager.fetchAndRefresh() called (Phase 2 placeholder).");
        // TODO Phase 2: 调用 CloudAssetFetcher.fetchManifest(config.url).thenAccept(this::replaceAll)
    }

    /** @return 当前资产总数 */
    public int size() {
        return descriptors.size();
    }
}
