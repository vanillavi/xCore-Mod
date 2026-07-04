package cn.vanillaaa.xcore.tab;

import cn.vanillaaa.xcore.core.AssetRegistry;
import cn.vanillaaa.xcore.core.CloudAssetDescriptor;
import cn.vanillaaa.xcore.item.DynamicItemRegistrar;
import cn.vanillaaa.xcore.item.component.CloudAssetComponent;
import cn.vanillaaa.xcore.item.component.XCoreDataComponents;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.ItemStack;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.registries.DeferredRegister;

import java.util.function.Supplier;

import static cn.vanillaaa.xcore.xCore.MODID;

/**
 * 动态创造模式标签页管理器。
 *
 * <p>注册 xCore 专属创造模式标签页，并在其中动态填充所有从云端同步下来的虚拟物品。
 */
public final class DynamicCreativeTabManager {

    private DynamicCreativeTabManager() {}

    /** 创造标签页 DeferredRegister */
    public static final DeferredRegister<CreativeModeTab> CREATIVE_MODE_TABS =
            DeferredRegister.create(Registries.CREATIVE_MODE_TAB, MODID);

    /**
     * xCore 动态资产专属标签页。
     */
    public static final Supplier<CreativeModeTab> XCORE_TAB = CREATIVE_MODE_TABS.register("xcore_tab", () ->
            CreativeModeTab.builder()
                    .title(Component.translatable("itemGroup.xcore.xcore_tab"))
                    .icon(() -> new ItemStack(DynamicItemRegistrar.DYNAMIC_ITEM.get()))
                    .displayItems((parameters, output) -> {
                        // 动态遍历当前内存中所有已同步的资产
                        for (CloudAssetDescriptor descriptor : AssetRegistry.INSTANCE.snapshot()) {
                            ItemStack stack = new ItemStack(DynamicItemRegistrar.DYNAMIC_ITEM.get());
                            // 附加 CloudAssetComponent 身份标识
                            stack.set(XCoreDataComponents.CLOUD_ASSET,
                                    new CloudAssetComponent(descriptor.assetId(), descriptor.assetVersion()));
                            output.accept(stack);
                        }
                    })
                    .build()
    );

    /**
     * 将标签页注册表挂载到 Mod 事件总线。
     *
     * @param modEventBus Mod 专属事件总线
     */
    public static void register(IEventBus modEventBus) {
        CREATIVE_MODE_TABS.register(modEventBus);
    }
}
