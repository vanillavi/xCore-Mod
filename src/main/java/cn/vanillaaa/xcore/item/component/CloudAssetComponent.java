package cn.vanillaaa.xcore.item.component;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;

import java.util.Objects;

/**
 * 云资产 Data Component。
 *
 * <p>附加在 {@link net.minecraft.world.item.ItemStack} 上，标识此物品栈对应哪个云端资产。
 * 渲染层和游戏逻辑层通过读取此 Component 来决定显示哪张动态贴图、展示什么名称。
 *
 * <h3>设计原则</h3>
 * <ul>
 *   <li>只存「稳定标识字段」（{@code assetId}、{@code assetVersion}）。</li>
 *   <li>大体积元数据（贴图 URL、meta JSON）存放于 {@link cn.vanillaaa.xcore.core.AssetRegistry}，
 *       不随每个 ItemStack 传输，避免网络包膨胀。</li>
 *   <li>两套编解码器（{@link #CODEC} 和 {@link #STREAM_CODEC}）字段完全对齐，
 *       保证存档与网络传输的一致性。</li>
 * </ul>
 *
 * @param assetId      资产唯一 ID，对应 {@link cn.vanillaaa.xcore.core.CloudAssetDescriptor#assetId()}
 * @param assetVersion 资产版本戳，用于客户端判断贴图是否需要重新拉取
 */
public record CloudAssetComponent(String assetId, String assetVersion) {

    public CloudAssetComponent {
        Objects.requireNonNull(assetId, "assetId must not be null");
        Objects.requireNonNull(assetVersion, "assetVersion must not be null");
        if (assetId.isBlank()) throw new IllegalArgumentException("assetId must not be blank");
    }

    /**
     * 持久化 Codec（用于写入/读取存档 NBT）。
     *
     * <p>字段顺序：assetId → assetVersion，与 {@link #STREAM_CODEC} 完全一致。
     */
    public static final Codec<CloudAssetComponent> CODEC = RecordCodecBuilder.create(inst ->
            inst.group(
                    Codec.STRING.fieldOf("assetId").forGetter(CloudAssetComponent::assetId),
                    Codec.STRING.fieldOf("assetVersion").forGetter(CloudAssetComponent::assetVersion)
            ).apply(inst, CloudAssetComponent::new)
    );

    /**
     * 网络 StreamCodec（用于 ItemStack 随数据包传输）。
     *
     * <p>使用 {@link RegistryFriendlyByteBuf} 而非 {@link net.minecraft.network.FriendlyByteBuf}，
     * 因为 {@code DataComponentType.networkSynchronized()} 要求的精确类型为
     * {@code StreamCodec<? super RegistryFriendlyByteBuf, T>}。
     *
     * <p>字段顺序：assetId → assetVersion，与 {@link #CODEC} 完全一致。
     */
    public static final StreamCodec<RegistryFriendlyByteBuf, CloudAssetComponent> STREAM_CODEC =
            StreamCodec.composite(
                    ByteBufCodecs.STRING_UTF8, CloudAssetComponent::assetId,
                    ByteBufCodecs.STRING_UTF8, CloudAssetComponent::assetVersion,
                    CloudAssetComponent::new
            );

    @Override
    public String toString() {
        return "CloudAssetComponent{assetId='" + assetId + "', version='" + assetVersion + "'}";
    }
}
