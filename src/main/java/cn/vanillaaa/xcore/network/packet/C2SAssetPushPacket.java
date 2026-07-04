package cn.vanillaaa.xcore.network.packet;

import cn.vanillaaa.xcore.xCore;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

/**
 * C→S：管理员推送新资产到服务端。
 *
 * <p>由拥有 OP 权限的客户端发出，服务端校验权限后写入
 * {@link cn.vanillaaa.xcore.cloud.CloudAssetManager} 并向所有在线玩家广播增量同步包。
 *
 * @param assetId     唯一资产 ID（建议格式 {@code namespace:name}）
 * @param displayName 游戏内显示名称
 * @param textureUrl  PNG 贴图地址（HTTP/S URL 或 {@code data:image/png;base64,...} 数据 URI）
 * @param version     版本戳（空字符串时服务端自动生成时间戳）
 * @param metaJson    附加元数据 JSON（{@link cn.vanillaaa.xcore.core.ItemMetaJson} 序列化结果）
 */
public record C2SAssetPushPacket(
        String assetId,
        String displayName,
        String textureUrl,
        String version,
        String metaJson
) implements CustomPacketPayload {

    public static final CustomPacketPayload.Type<C2SAssetPushPacket> TYPE =
            new CustomPacketPayload.Type<>(
                    ResourceLocation.fromNamespaceAndPath(xCore.MODID, "asset_push"));

    public static final StreamCodec<ByteBuf, C2SAssetPushPacket> STREAM_CODEC =
            StreamCodec.composite(
                    ByteBufCodecs.STRING_UTF8, C2SAssetPushPacket::assetId,
                    ByteBufCodecs.STRING_UTF8, C2SAssetPushPacket::displayName,
                    ByteBufCodecs.stringUtf8(8388608), C2SAssetPushPacket::textureUrl,
                    ByteBufCodecs.STRING_UTF8, C2SAssetPushPacket::version,
                    ByteBufCodecs.STRING_UTF8, C2SAssetPushPacket::metaJson,
                    C2SAssetPushPacket::new
            );

    @Override
    public CustomPacketPayload.Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
