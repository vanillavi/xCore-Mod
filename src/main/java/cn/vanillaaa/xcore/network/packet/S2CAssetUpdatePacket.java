package cn.vanillaaa.xcore.network.packet;

import cn.vanillaaa.xcore.core.CloudAssetDescriptor;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import org.jetbrains.annotations.NotNull;

import static cn.vanillaaa.xcore.xCore.MODID;

/**
 * 服务端 → 客户端：单条资产增量更新数据包。
 *
 * <p>当服务端检测到单条资产版本变化（而非批量变化）时，发送此包以节省带宽。
 * 客户端收到后，仅对该条记录做 {@link cn.vanillaaa.xcore.core.AssetRegistry#incrementalUpdate} 处理。
 *
 * <p>Packet ID：{@code xcore:s2c_asset_update}
 *
 * @param descriptor 变化的资产描述符
 */
public record S2CAssetUpdatePacket(CloudAssetDescriptor descriptor)
        implements CustomPacketPayload {

    /** Packet 类型标识，注册 ID 为 {@code xcore:s2c_asset_update}。 */
    public static final CustomPacketPayload.Type<S2CAssetUpdatePacket> TYPE =
            new CustomPacketPayload.Type<>(
                    ResourceLocation.fromNamespaceAndPath(MODID, "s2c_asset_update"));

    /** 网络 StreamCodec。 */
    public static final StreamCodec<RegistryFriendlyByteBuf, S2CAssetUpdatePacket> STREAM_CODEC =
            new StreamCodec<>() {
                @Override
                public @NotNull S2CAssetUpdatePacket decode(@NotNull RegistryFriendlyByteBuf buf) {
                    return new S2CAssetUpdatePacket(PacketCodecs.DESCRIPTOR.decode(buf));
                }

                @Override
                public void encode(@NotNull RegistryFriendlyByteBuf buf,
                                   @NotNull S2CAssetUpdatePacket value) {
                    PacketCodecs.DESCRIPTOR.encode(buf, value.descriptor());
                }
            };

    @Override
    public @NotNull CustomPacketPayload.Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
