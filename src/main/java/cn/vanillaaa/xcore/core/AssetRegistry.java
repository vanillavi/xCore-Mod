package cn.vanillaaa.xcore.core;

import com.mojang.logging.LogUtils;
import org.slf4j.Logger;

import java.util.Collection;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Consumer;
import java.util.concurrent.CopyOnWriteArrayList;

/**
 * 运行时内存资产注册表（线程安全）。
 *
 * <p>这是 xCore 系统的核心数据中枢，存储当前客户端/服务端已知的全部 {@link CloudAssetDescriptor}。
 * 它完全独立于 Minecraft 的原版注册表（{@code MappedRegistry}），不受冻结锁限制。
 *
 * <h3>线程安全策略</h3>
 * <ul>
 *   <li>读操作：{@link ConcurrentHashMap} 原生线程安全，无锁读。</li>
 *   <li>写操作：{@code synchronized} 方法级互斥，确保全量替换的原子性。</li>
 *   <li>监听器：使用 {@link CopyOnWriteArrayList}，允许监听器在遍历中安全注册/注销。</li>
 * </ul>
 *
 * <p>此类为单例，通过 {@link #INSTANCE} 访问。
 */
public final class AssetRegistry {

    public static final AssetRegistry INSTANCE = new AssetRegistry();

    private static final Logger LOGGER = LogUtils.getLogger();

    /** 核心存储：assetId → descriptor */
    private final ConcurrentHashMap<String, CloudAssetDescriptor> registry = new ConcurrentHashMap<>();

    /** 变更监听器列表（在资产增/删/改时触发） */
    private final CopyOnWriteArrayList<Consumer<AssetRegistryEvent>> listeners = new CopyOnWriteArrayList<>();

    private AssetRegistry() {}

    // -------------------------------------------------------------------------
    // 写操作
    // -------------------------------------------------------------------------

    /**
     * 全量替换注册表内容（对应服务端下发的全量包）。
     * <p>清除所有旧条目，再批量写入新描述符，然后触发 {@link AssetRegistryEvent.Type#FULL_SYNC} 事件。
     *
     * @param descriptors 新的完整资产列表
     */
    public synchronized void fullSync(List<CloudAssetDescriptor> descriptors) {
        registry.clear();
        for (CloudAssetDescriptor d : descriptors) {
            registry.put(d.assetId(), d);
        }
        LOGGER.info("[xCore] AssetRegistry full-sync: {} assets loaded.", registry.size());
        fireEvent(new AssetRegistryEvent(AssetRegistryEvent.Type.FULL_SYNC, List.copyOf(descriptors)));
    }

    /**
     * 增量更新：仅更新或新增给定描述符，不删除其他已有条目。
     * <p>会按版本戳过滤掉未变化的条目，触发 {@link AssetRegistryEvent.Type#INCREMENTAL_UPDATE} 事件。
     *
     * @param descriptors 本次变化的资产列表
     */
    public synchronized void incrementalUpdate(List<CloudAssetDescriptor> descriptors) {
        List<CloudAssetDescriptor> changed = descriptors.stream()
                .filter(incoming -> {
                    CloudAssetDescriptor existing = registry.get(incoming.assetId());
                    return existing == null || !existing.isSameVersion(incoming);
                })
                .toList();

        for (CloudAssetDescriptor d : changed) {
            registry.put(d.assetId(), d);
        }
        if (!changed.isEmpty()) {
            LOGGER.info("[xCore] AssetRegistry incremental-update: {} assets changed.", changed.size());
            fireEvent(new AssetRegistryEvent(AssetRegistryEvent.Type.INCREMENTAL_UPDATE, changed));
        }
    }

    /**
     * 移除指定资产条目。
     *
     * @param assetId 要移除的资产 ID
     * @return 若确实存在并被移除则返回 {@code true}
     */
    public synchronized boolean remove(String assetId) {
        CloudAssetDescriptor removed = registry.remove(assetId);
        if (removed != null) {
            LOGGER.info("[xCore] AssetRegistry removed: {}", assetId);
            fireEvent(new AssetRegistryEvent(AssetRegistryEvent.Type.REMOVED, List.of(removed)));
            return true;
        }
        return false;
    }

    // -------------------------------------------------------------------------
    // 读操作
    // -------------------------------------------------------------------------

    /**
     * 按 assetId 查询描述符。
     *
     * @param assetId 资产 ID
     * @return 对应的 {@link CloudAssetDescriptor}，不存在则返回 {@code null}
     */
    public CloudAssetDescriptor get(String assetId) {
        return registry.get(assetId);
    }

    /**
     * 返回当前注册表的只读快照视图。
     *
     * @return 不可修改的描述符集合
     */
    public Collection<CloudAssetDescriptor> snapshot() {
        return Collections.unmodifiableCollection(registry.values());
    }

    /** @return 当前注册表中资产总数 */
    public int size() {
        return registry.size();
    }

    /** @return 注册表是否为空 */
    public boolean isEmpty() {
        return registry.isEmpty();
    }

    // -------------------------------------------------------------------------
    // 监听器管理
    // -------------------------------------------------------------------------

    /**
     * 注册一个资产变更监听器。
     * <p>监听器将在任意写操作完成后、在发起写操作的线程上同步调用。
     *
     * @param listener 监听器 Consumer，接收 {@link AssetRegistryEvent}
     */
    public void addListener(Consumer<AssetRegistryEvent> listener) {
        listeners.add(listener);
    }

    /**
     * 注销一个资产变更监听器。
     *
     * @param listener 待移除的监听器
     */
    public void removeListener(Consumer<AssetRegistryEvent> listener) {
        listeners.remove(listener);
    }

    private void fireEvent(AssetRegistryEvent event) {
        for (Consumer<AssetRegistryEvent> listener : listeners) {
            try {
                listener.accept(event);
            } catch (Exception e) {
                LOGGER.error("[xCore] AssetRegistry listener threw exception", e);
            }
        }
    }

    // -------------------------------------------------------------------------
    // 事件载体
    // -------------------------------------------------------------------------

    /**
     * 资产注册表变更事件，由监听器接收。
     *
     * @param type        变更类型
     * @param descriptors 本次涉及的资产描述符列表（全量同步时为完整列表）
     */
    public record AssetRegistryEvent(Type type, List<CloudAssetDescriptor> descriptors) {
        public enum Type {
            /** 全量替换 */
            FULL_SYNC,
            /** 增量新增/更新 */
            INCREMENTAL_UPDATE,
            /** 资产被移除 */
            REMOVED
        }
    }
}
