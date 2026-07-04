package cn.vanillaaa.xcore.network.packet;

import cn.vanillaaa.xcore.xCore;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

/**
 * 服务端 -> 客户端：同步管理员验证状态。
 */
public record S2CAdminAuthStatusPacket(boolean isAdmin) implements CustomPacketPayload {

    public static final CustomPacketPayload.Type<S2CAdminAuthStatusPacket> TYPE =
            new CustomPacketPayload.Type<>(
                    ResourceLocation.fromNamespaceAndPath(xCore.MODID, "s2c_admin_auth"));

    public static final StreamCodec<ByteBuf, S2CAdminAuthStatusPacket> STREAM_CODEC =
            StreamCodec.composite(
                    ByteBufCodecs.BOOL, S2CAdminAuthStatusPacket::isAdmin,
                    S2CAdminAuthStatusPacket::new
            );

    @Override
    public CustomPacketPayload.Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
