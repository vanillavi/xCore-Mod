package cn.vanillaaa.xcore.network.packet;

import cn.vanillaaa.xcore.core.CloudAssetDescriptor;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import org.jetbrains.annotations.NotNull;

import java.util.ArrayList;
import java.util.List;

/**
 * {@link CloudAssetDescriptor} 的网络 StreamCodec 工具。
 *
 * <p>独立于 {@code core} 包（core 包不依赖 MC），在 {@code network} 层桥接序列化逻辑。
 *
 * <h3>字段编码顺序</h3>
 * <ol>
 *   <li>assetId (VarInt 长度前缀 UTF-8)</li>
 *   <li>textureUrl</li>
 *   <li>displayName</li>
 *   <li>assetVersion</li>
 *   <li>metaJson</li>
 * </ol>
 */
final class PacketCodecs {

    private PacketCodecs() {}

    /**
     * 单个 {@link CloudAssetDescriptor} 的编解码器。
     */
    static final StreamCodec<RegistryFriendlyByteBuf, CloudAssetDescriptor> DESCRIPTOR =
            new StreamCodec<>() {
                @Override
                public @NotNull CloudAssetDescriptor decode(@NotNull RegistryFriendlyByteBuf buf) {
                    return new CloudAssetDescriptor(
                            buf.readUtf(),   // assetId
                            buf.readUtf(8388608),   // textureUrl
                            buf.readUtf(),   // displayName
                            buf.readUtf(),   // assetVersion
                            buf.readUtf()    // metaJson
                    );
                }

                @Override
                public void encode(@NotNull RegistryFriendlyByteBuf buf,
                                   @NotNull CloudAssetDescriptor value) {
                    buf.writeUtf(value.assetId());
                    buf.writeUtf(value.textureUrl(), 8388608);
                    buf.writeUtf(value.displayName());
                    buf.writeUtf(value.assetVersion());
                    buf.writeUtf(value.metaJson());
                }
            };

    /**
     * {@link CloudAssetDescriptor} 列表的编解码器（VarInt 长度 + 元素逐一编码）。
     *
     * <p>上限为 4096 条（单次推送超出此数量视为异常，连接应被断开）。
     */
    static final StreamCodec<RegistryFriendlyByteBuf, List<CloudAssetDescriptor>> DESCRIPTOR_LIST =
            new StreamCodec<>() {
                private static final int MAX_SIZE = 4096;

                @Override
                public @NotNull List<CloudAssetDescriptor> decode(@NotNull RegistryFriendlyByteBuf buf) {
                    int size = buf.readVarInt();
                    if (size > MAX_SIZE) {
                        throw new IllegalStateException(
                                "[xCore] Descriptor list too large: " + size + " > " + MAX_SIZE);
                    }
                    List<CloudAssetDescriptor> list = new ArrayList<>(size);
                    for (int i = 0; i < size; i++) {
                        list.add(DESCRIPTOR.decode(buf));
                    }
                    return list;
                }

                @Override
                public void encode(@NotNull RegistryFriendlyByteBuf buf,
                                   @NotNull List<CloudAssetDescriptor> value) {
                    buf.writeVarInt(value.size());
                    for (CloudAssetDescriptor d : value) {
                        DESCRIPTOR.encode(buf, d);
                    }
                }
            };
}
