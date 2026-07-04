package cn.vanillaaa.xcore.network.handler;

import cn.vanillaaa.xcore.core.AdminManager;
import cn.vanillaaa.xcore.cloud.CloudAssetManager;
import cn.vanillaaa.xcore.core.CloudAssetDescriptor;
import cn.vanillaaa.xcore.core.CloudAssetPacket;
import cn.vanillaaa.xcore.network.packet.C2SAssetPushPacket;
import cn.vanillaaa.xcore.network.packet.C2SAssetRequestPacket;
import cn.vanillaaa.xcore.network.packet.S2CAssetSyncPacket;
import com.mojang.logging.LogUtils;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.handling.IPayloadContext;
import org.slf4j.Logger;

/**
 * 服务端网络包处理器。
 *
 * <h3>职责</h3>
 * <ol>
 *   <li>监听玩家登入事件（通过 {@link #pushAssetsToPlayer(ServerPlayer)} 由
 *       {@link cn.vanillaaa.xcore.network.XCoreNetwork} 调用）。</li>
 *   <li>处理客户端发来的 {@link C2SAssetRequestPacket}，向请求方重新推送资产包。</li>
 * </ol>
 *
 * <p>所有方法均在 <b>服务端逻辑线程</b>（Server Thread）上执行。
 */
public final class ServerNetworkHandler {

    private static final Logger LOGGER = LogUtils.getLogger();

    private ServerNetworkHandler() {}

    // -------------------------------------------------------------------------
    // 主动推送（由事件监听器调用）
    // -------------------------------------------------------------------------

    /**
     * 向指定玩家推送完整的资产同步包。
     *
     * <p>由 {@link cn.vanillaaa.xcore.network.XCoreNetwork} 中的
     * {@code PlayerLoggedInEvent} 监听器调用，在玩家成功加入服务器后触发。
     *
     * @param player 刚加入的玩家
     */
    public static void pushAssetsToPlayer(ServerPlayer player) {
        CloudAssetPacket packet = CloudAssetManager.INSTANCE.buildFullSyncPacket();

        if (packet.descriptors().isEmpty()) {
            LOGGER.info("[xCore] No assets to push to player '{}' (registry empty).",
                    player.getGameProfile().getName());
            return;
        }

        S2CAssetSyncPacket networkPacket = new S2CAssetSyncPacket(
                packet.batchId(),
                packet.serverTime(),
                false, // 登入时始终发全量包
                packet.descriptors()
        );

        PacketDistributor.sendToPlayer(player, networkPacket);
        LOGGER.info("[xCore] Pushed {} assets to player '{}' (batchId={}).",
                packet.size(), player.getGameProfile().getName(), packet.batchId());
    }

    /**
     * 向服务器中所有在线玩家广播资产更新（管理员手动触发或定时刷新后调用）。
     *
     * @param incremental 是否为增量包
     */
    public static void broadcastAssetsToAll(boolean incremental) {
        CloudAssetPacket packet = incremental
                ? CloudAssetPacket.incremental("bc-" + System.currentTimeMillis() % 100000,
                CloudAssetManager.INSTANCE.snapshot())
                : CloudAssetManager.INSTANCE.buildFullSyncPacket();

        S2CAssetSyncPacket networkPacket = new S2CAssetSyncPacket(
                packet.batchId(),
                packet.serverTime(),
                incremental,
                packet.descriptors()
        );

        PacketDistributor.sendToAllPlayers(networkPacket);
        LOGGER.info("[xCore] Broadcast {} assets to all players (incremental={}, batchId={}).",
                packet.size(), incremental, packet.batchId());
    }

    // -------------------------------------------------------------------------
    // C2S 包处理
    // -------------------------------------------------------------------------

    /**
     * 处理客户端发来的 {@link C2SAssetRequestPacket}（主动请求刷新）。
     *
     * <p>收到请求后，向该玩家重新发送完整的全量资产包。
     * 此方法由 NeoForge 网络层在服务端线程上调用。
     *
     * @param payload 客户端发来的请求包（空负载）
     * @param context 包处理上下文
     */
    public static void handleAssetRequest(C2SAssetRequestPacket payload, IPayloadContext context) {
        context.enqueueWork(() -> {
            if (context.player() instanceof ServerPlayer player) {
                if (!AdminManager.INSTANCE.isAdmin(player.getUUID())) {
                    player.sendSystemMessage(Component.literal("§c[xCore] 您没有 xCore Admin 权限！请使用 /xcore admin [ID] [Password] 验证。"));
                    return;
                }
                LOGGER.info("[xCore] Received asset request from player '{}'. Pushing full sync.",
                        player.getGameProfile().getName());
                pushAssetsToPlayer(player);
            }
        });
    }

    /**
     * 处理管理员发来的 {@link C2SAssetPushPacket}（新增/更新资产并广播）。
     *
     * <h3>执行步骤</h3>
     * <ol>
     *   <li>验证发送方拥有 OP Level 2 权限（防止普通玩家滥用）。</li>
     *   <li>将资产描述符写入 {@link CloudAssetManager}（addOrUpdate 幂等）。</li>
     *   <li>向所有在线玩家广播增量更新包（含操作者本人）。</li>
     *   <li>向管理员发送操作反馈消息。</li>
     * </ol>
     *
     * @param payload 管理员推送的资产描述符
     * @param context 包处理上下文
     */
    public static void handleAssetPush(C2SAssetPushPacket payload, IPayloadContext context) {
        context.enqueueWork(() -> {
            if (!(context.player() instanceof ServerPlayer serverPlayer)) return;

            // 权限校验：验证是否为 xCore Admin
            if (!AdminManager.INSTANCE.isAdmin(serverPlayer.getUUID())) {
                serverPlayer.sendSystemMessage(
                        Component.literal("§c[xCore] 您没有 xCore Admin 权限！请使用 /xcore admin [ID] [Password] 验证。"));
                LOGGER.warn("[xCore] Player '{}' tried to push asset without xCore Admin permission.",
                        serverPlayer.getGameProfile().getName());
                return;
            }

            // 版本戳：若客户端传入空字符串则用服务端时间戳
            String version = payload.version().isBlank()
                    ? String.valueOf(System.currentTimeMillis())
                    : payload.version();

            CloudAssetDescriptor descriptor = new CloudAssetDescriptor(
                    payload.assetId(),
                    payload.textureUrl(),
                    payload.displayName(),
                    version,
                    payload.metaJson().isBlank() ? "{}" : payload.metaJson()
            );

            // 写入服务端资产管理器
            CloudAssetManager.INSTANCE.addOrUpdate(descriptor);

            // 向所有在线玩家广播增量包
            broadcastAssetsToAll(true);

            // 向操作者发送成功反馈
            serverPlayer.sendSystemMessage(Component.literal(
                    "§a[xCore] Asset '" + payload.assetId() + "' pushed and broadcast to "
                    + serverPlayer.getServer().getPlayerList().getPlayers().size() + " player(s)."));

            LOGGER.info("[xCore] Admin '{}' pushed asset '{}' (url={}, v={}).",
                    serverPlayer.getGameProfile().getName(),
                    payload.assetId(), payload.textureUrl(), version);
        });
    }
}
