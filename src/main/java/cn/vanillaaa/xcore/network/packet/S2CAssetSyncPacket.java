package cn.vanillaaa.xcore.network.packet;

import cn.vanillaaa.xcore.core.CloudAssetDescriptor;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import org.jetbrains.annotations.NotNull;

import java.util.List;

import static cn.vanillaaa.xcore.xCore.MODID;

/**
 * 服务端 → 客户端：全量或增量资产包下发数据包。
 *
 * <p>每当玩家登入，或服务端检测到资产版本更新时，由
 * {@link cn.vanillaaa.xcore.network.handler.ServerNetworkHandler} 构造并发送。
 *
 * <h3>字段说明</h3>
 * <ul>
 *   <li>{@code batchId} — 批次唯一标识（服务端生成，用于日志追踪）</li>
 *   <li>{@code serverTime} — 服务端 Unix 毫秒时间戳（延迟统计用）</li>
 *   <li>{@code incremental} — {@code true} 表示增量包，{@code false} 表示全量替换</li>
 *   <li>{@code descriptors} — 本次涉及的资产描述符列表</li>
 * </ul>
 *
 * <p>Packet ID：{@code xcore:s2c_asset_sync}
 */
public record S2CAssetSyncPacket(
        String batchId,
        long serverTime,
        boolean incremental,
        List<CloudAssetDescriptor> descriptors
) implements CustomPacketPayload {

    /** Packet 类型标识，注册 ID 为 {@code xcore:s2c_asset_sync}。 */
    public static final CustomPacketPayload.Type<S2CAssetSyncPacket> TYPE =
            new CustomPacketPayload.Type<>(
                    ResourceLocation.fromNamespaceAndPath(MODID, "s2c_asset_sync"));

    /** 网络 StreamCodec，供 {@link cn.vanillaaa.xcore.network.XCoreNetwork} 注册使用。 */
    public static final StreamCodec<RegistryFriendlyByteBuf, S2CAssetSyncPacket> STREAM_CODEC =
            new StreamCodec<>() {
                @Override
                public @NotNull S2CAssetSyncPacket decode(@NotNull RegistryFriendlyByteBuf buf) {
                    String batchId    = buf.readUtf();
                    long serverTime   = buf.readLong();
                    boolean incr      = buf.readBoolean();
                    List<CloudAssetDescriptor> descriptors = PacketCodecs.DESCRIPTOR_LIST.decode(buf);
                    return new S2CAssetSyncPacket(batchId, serverTime, incr, descriptors);
                }

                @Override
                public void encode(@NotNull RegistryFriendlyByteBuf buf,
                                   @NotNull S2CAssetSyncPacket value) {
                    buf.writeUtf(value.batchId());
                    buf.writeLong(value.serverTime());
                    buf.writeBoolean(value.incremental());
                    PacketCodecs.DESCRIPTOR_LIST.encode(buf, value.descriptors());
                }
            };

    @Override
    public @NotNull CustomPacketPayload.Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }

    @Override
    public String toString() {
        return "S2CAssetSyncPacket{batchId='" + batchId + "', incremental=" + incremental
                + ", count=" + descriptors.size() + '}';
    }
}
