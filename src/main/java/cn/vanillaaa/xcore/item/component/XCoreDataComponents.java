package cn.vanillaaa.xcore.item.component;

import net.minecraft.core.component.DataComponentType;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

import static cn.vanillaaa.xcore.xCore.MODID;

/**
 * xCore 的 DataComponentType 注册入口。
 *
 * <p>所有自定义 Data Component 类型统一在此处通过 {@link DeferredRegister} 注册。
 * 注册必须在 Mod 构造器中通过 {@link #register(IEventBus)} 挂载到 Mod 事件总线。
 *
 * <h3>用法示例</h3>
 * <pre>{@code
 * // 给物品栈附加云资产组件
 * itemStack.set(XCoreDataComponents.CLOUD_ASSET, new CloudAssetComponent("xcore:sword_fire", "v1.0"));
 *
 * // 从物品栈读取
 * CloudAssetComponent comp = itemStack.get(XCoreDataComponents.CLOUD_ASSET);
 * if (comp != null) { ... }
 * }</pre>
 */
public final class XCoreDataComponents {

    private XCoreDataComponents() {}

    /** DeferredRegister，管理所有 DataComponentType */
    public static final DeferredRegister<DataComponentType<?>> DATA_COMPONENT_TYPES =
            DeferredRegister.create(net.minecraft.core.registries.Registries.DATA_COMPONENT_TYPE, MODID);

    /**
     * 云资产 Data Component 类型。
     *
     * <p>携带 {@link CloudAssetComponent}（assetId + assetVersion），标识物品栈对应的云端资产。
     * 注册 ID：{@code xcore:cloud_asset}
     */
    public static final DeferredHolder<DataComponentType<?>, DataComponentType<CloudAssetComponent>>
            CLOUD_ASSET = DATA_COMPONENT_TYPES.register(
            "cloud_asset",
            () -> DataComponentType.<CloudAssetComponent>builder()
                    .persistent(CloudAssetComponent.CODEC)
                    .networkSynchronized(CloudAssetComponent.STREAM_CODEC)
                    .build()
    );

    /**
     * 将此注册表挂载到 Mod 事件总线。
     * <p>必须在 {@code @Mod} 构造器内调用，且在 Forge 注册阶段之前。
     *
     * @param modEventBus Mod 专属事件总线
     */
    public static void register(IEventBus modEventBus) {
        DATA_COMPONENT_TYPES.register(modEventBus);
    }
}
