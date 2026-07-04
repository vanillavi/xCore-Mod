package cn.vanillaaa.xcore.network.handler;

import cn.vanillaaa.xcore.core.AssetRegistry;
import cn.vanillaaa.xcore.core.ClientAdminManager;
import cn.vanillaaa.xcore.network.packet.S2CAdminAuthStatusPacket;
import cn.vanillaaa.xcore.network.packet.S2CAssetSyncPacket;
import cn.vanillaaa.xcore.network.packet.S2CAssetUpdatePacket;
import com.mojang.logging.LogUtils;
import net.minecraft.client.Minecraft;
import net.minecraft.world.flag.FeatureFlags;
import net.minecraft.world.item.CreativeModeTabs;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.api.distmarker.OnlyIn;
import net.neoforged.neoforge.network.handling.IPayloadContext;
import org.slf4j.Logger;

import java.util.List;

/**
 * 客户端网络包处理器（仅在物理客户端加载）。
 *
 * <h3>处理流程</h3>
 * <pre>
 * 网络层（Netty IO 线程）
 *   → ClientNetworkHandler.handleAssetSync/handleAssetUpdate
 *     → context.enqueueWork(...)     ← 切换到主线程
 *       → AssetRegistry.fullSync / incrementalUpdate
 *         → 触发 AssetRegistryEvent 监听器
 *           → Phase 2: TextureDownloadService 开始异步下载
 * </pre>
 *
 * <p>注意：{@link AssetRegistry} 的写操作本身是线程安全的，但下游（纹理上传等）需要在主线程执行，
 * 因此统一通过 {@code context.enqueueWork()} 切换到游戏主线程后再操作。
 */
@OnlyIn(Dist.CLIENT)
public final class ClientNetworkHandler {

    private static final Logger LOGGER = LogUtils.getLogger();

    private ClientNetworkHandler() {}

    /**
     * 处理服务端下发的全量/增量资产同步包 {@link S2CAssetSyncPacket}。
     *
     * <p>根据 {@link S2CAssetSyncPacket#incremental()} 标志选择 {@link AssetRegistry} 的写入策略：
     * <ul>
     *   <li>{@code incremental = false}：全量替换 {@link AssetRegistry#fullSync}</li>
     *   <li>{@code incremental = true}：增量合并 {@link AssetRegistry#incrementalUpdate}</li>
     * </ul>
     *
     * @param payload 服务端下发的资产包
     * @param context 包处理上下文（提供 enqueueWork 以切换线程）
     */
    public static void handleAssetSync(S2CAssetSyncPacket payload, IPayloadContext context) {
        // 先在 IO 线程打印日志，不阻塞主线程
        LOGGER.info("[xCore] Received asset packet: batchId='{}', incremental={}, count={}",
                payload.batchId(), payload.incremental(), payload.descriptors().size());

        // 切换到游戏主线程写入 AssetRegistry（Phase 2 的纹理下载会在此 listener 中触发）
        context.enqueueWork(() -> {
            if (payload.incremental()) {
                AssetRegistry.INSTANCE.incrementalUpdate(payload.descriptors());
            } else {
                AssetRegistry.INSTANCE.fullSync(payload.descriptors());
            }
            LOGGER.info("[xCore] AssetRegistry updated. Total assets: {}",
                    AssetRegistry.INSTANCE.size());
            
            // 触发创造模式标签页刷新，以便新推入的物品能立刻在 GUI 中显示
            if (Minecraft.getInstance().player != null) {
                CreativeModeTabs.tryRebuildTabContents(
                        FeatureFlags.REGISTRY.allFlags(),
                        true,
                        Minecraft.getInstance().player.connection.registryAccess()
                );
            }
        });
    }

    /**
     * 处理服务端下发的单条增量更新包 {@link S2CAssetUpdatePacket}。
     *
     * <p>将单条资产包装成列表后，调用 {@link AssetRegistry#incrementalUpdate} 处理。
     *
     * @param payload 单条资产描述符更新包
     * @param context 包处理上下文
     */
    public static void handleAssetUpdate(S2CAssetUpdatePacket payload, IPayloadContext context) {
        LOGGER.debug("[xCore] Received single asset update: '{}'", payload.descriptor().assetId());

        context.enqueueWork(() -> {
            AssetRegistry.INSTANCE.incrementalUpdate(List.of(payload.descriptor()));
            LOGGER.info("[xCore] Single asset '{}' updated in registry.",
                    payload.descriptor().assetId());
            
            if (Minecraft.getInstance().player != null) {
                CreativeModeTabs.tryRebuildTabContents(
                        FeatureFlags.REGISTRY.allFlags(),
                        true,
                        Minecraft.getInstance().player.connection.registryAccess()
                );
            }
        });
    }

    /**
     * 处理服务端下发的 Admin 权限同步验证包。
     */
    public static void handleAdminAuthStatus(S2CAdminAuthStatusPacket packet, IPayloadContext context) {
        context.enqueueWork(() -> {
            ClientAdminManager.INSTANCE.setAdmin(packet.isAdmin());
            if (packet.isAdmin()) {
                LOGGER.info("[xCore] Client successfully authenticated as xCore Admin.");
            } else {
                LOGGER.info("[xCore] Client xCore Admin privileges revoked.");
            }
        });
    }
}
