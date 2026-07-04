package cn.vanillaaa.xcore.network.packet;

import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import org.jetbrains.annotations.NotNull;

import static cn.vanillaaa.xcore.xCore.MODID;

/**
 * 客户端 → 服务端：主动请求资产刷新数据包。
 *
 * <p>在以下情况下客户端可主动发送此包：
 * <ul>
 *   <li>玩家执行 {@code /xcore reload} 命令</li>
 *   <li>客户端检测到本地缓存与服务端版本不一致</li>
 * </ul>
 *
 * <p>此包不携带任何字段（空负载），仅作为一个触发信号。
 * 服务端收到后，向该玩家重新发送完整的 {@link S2CAssetSyncPacket}。
 *
 * <p>Packet ID：{@code xcore:c2s_asset_request}
 */
public record C2SAssetRequestPacket() implements CustomPacketPayload {

    /** Packet 类型标识，注册 ID 为 {@code xcore:c2s_asset_request}。 */
    public static final CustomPacketPayload.Type<C2SAssetRequestPacket> TYPE =
            new CustomPacketPayload.Type<>(
                    ResourceLocation.fromNamespaceAndPath(MODID, "c2s_asset_request"));

    /** 空负载 StreamCodec — 不读写任何字节。 */
    public static final StreamCodec<RegistryFriendlyByteBuf, C2SAssetRequestPacket> STREAM_CODEC =
            new StreamCodec<>() {
                @Override
                public @NotNull C2SAssetRequestPacket decode(@NotNull RegistryFriendlyByteBuf buf) {
                    return new C2SAssetRequestPacket();
                }

                @Override
                public void encode(@NotNull RegistryFriendlyByteBuf buf,
                                   @NotNull C2SAssetRequestPacket value) {
                    // 空负载，无需写入任何字节
                }
            };

    /** 单例实例，避免每次触发都构造新对象。 */
    public static final C2SAssetRequestPacket INSTANCE = new C2SAssetRequestPacket();

    @Override
    public @NotNull CustomPacketPayload.Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
