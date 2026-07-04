package cn.vanillaaa.xcore.network;

import cn.vanillaaa.xcore.network.handler.ClientNetworkHandler;
import cn.vanillaaa.xcore.network.handler.ServerNetworkHandler;
import cn.vanillaaa.xcore.network.packet.C2SAssetPushPacket;
import cn.vanillaaa.xcore.network.packet.C2SAssetRequestPacket;
import cn.vanillaaa.xcore.network.packet.S2CAdminAuthStatusPacket;
import cn.vanillaaa.xcore.network.packet.S2CAssetSyncPacket;
import cn.vanillaaa.xcore.network.packet.S2CAssetUpdatePacket;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;
import net.neoforged.neoforge.network.registration.PayloadRegistrar;

import static cn.vanillaaa.xcore.xCore.MODID;

/**
 * xCore 网络 Channel 注册中心。
 *
 * <p>通过 {@link RegisterPayloadHandlersEvent}（Mod 总线事件）向 NeoForge 注册所有自定义 Packet。
 *
 * <h3>协议版本</h3>
 * <p>当前协议版本为 {@value #PROTOCOL_VERSION}。C/S 两端版本不一致时，NeoForge 将拒绝连接
 * （可通过 {@code optional()} 改为可选连接）。
 *
 * <h3>已注册 Packet</h3>
 * <table border="1">
 *   <tr><th>方向</th><th>Packet</th><th>说明</th></tr>
 *   <tr><td>S→C</td><td>{@link S2CAssetSyncPacket}</td><td>全量/增量资产下发</td></tr>
 *   <tr><td>S→C</td><td>{@link S2CAssetUpdatePacket}</td><td>单条资产增量更新</td></tr>
 *   <tr><td>C→S</td><td>{@link C2SAssetRequestPacket}</td><td>客户端主动请求刷新</td></tr>
 * </table>
 */
@EventBusSubscriber(modid = MODID)
public final class XCoreNetwork {

    /** xCore 网络协议版本号，C/S 双端必须一致。 */
    public static final String PROTOCOL_VERSION = "1";

    private XCoreNetwork() {}

    /**
     * 在 FML 注册阶段注册所有自定义 Packet Payload。
     *
     * <p>此方法由 NeoForge 自动调用（通过 {@link EventBusSubscriber} + {@link SubscribeEvent}）。
     *
     * @param event NeoForge 的 PayloadHandler 注册事件
     */
    @SubscribeEvent
    public static void onRegisterPayloads(RegisterPayloadHandlersEvent event) {
        PayloadRegistrar registrar = event.registrar(PROTOCOL_VERSION);

        // ── S → C ────────────────────────────────────────────────────────────

        // 全量 / 增量资产包（玩家登入时发送，或服务端主动广播）
        registrar.playToClient(
                S2CAssetSyncPacket.TYPE,
                S2CAssetSyncPacket.STREAM_CODEC,
                ClientNetworkHandler::handleAssetSync
        );

        // 单条资产增量更新（带宽优化场景）
        registrar.playToClient(
                S2CAssetUpdatePacket.TYPE,
                S2CAssetUpdatePacket.STREAM_CODEC,
                ClientNetworkHandler::handleAssetUpdate
        );

        // 管理员验证状态下发
        registrar.playToClient(
                S2CAdminAuthStatusPacket.TYPE,
                S2CAdminAuthStatusPacket.STREAM_CODEC,
                ClientNetworkHandler::handleAdminAuthStatus
        );

        // ── C → S ────────────────────────────────────────────────────────────

        // 客户端主动请求资产刷新
        registrar.playToServer(
                C2SAssetRequestPacket.TYPE,
                C2SAssetRequestPacket.STREAM_CODEC,
                ServerNetworkHandler::handleAssetRequest
        );

        // 管理员推送新资产
        registrar.playToServer(
                C2SAssetPushPacket.TYPE,
                C2SAssetPushPacket.STREAM_CODEC,
                ServerNetworkHandler::handleAssetPush
        );
    }
}
