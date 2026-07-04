package cn.vanillaaa.xcore.item;

import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.registries.DeferredItem;
import net.neoforged.neoforge.registries.DeferredRegister;
import net.minecraft.world.item.Item;

import static cn.vanillaaa.xcore.xCore.MODID;

/**
 * 动态物品注册器。
 *
 * <p>使用 NeoForge 的 {@link DeferredRegister} 在启动时安全地注册
 * {@code xcore:dynamic_item} 占位符。这个单一注册条目是整个动态云物品系统的基石：
 * 所有运行时云推的虚拟物品都复用这一注册 ID，通过 Data Component 区分个性。
 *
 * <h3>为何只注册一个？</h3>
 * <ul>
 *   <li>MC 注册表在 FML 初始化后冻结（{@code frozen = true}），运行时追加注册会抛出异常。</li>
 *   <li>网络协议层依赖注册表 ID 同步，任意新增都需要 C/S 双端同步；预注册占位符规避此问题。</li>
 *   <li>{@link CloudAssetComponent} 承载所有个性化信息，MC 注册表只需知道「这是一个 DynamicItem」。</li>
 * </ul>
 */
public final class DynamicItemRegistrar {

    private DynamicItemRegistrar() {}

    /** DeferredRegister，管理 xCore 的所有 Item 注册 */
    public static final DeferredRegister.Items ITEMS = DeferredRegister.createItems(MODID);

    /**
     * 唯一的动态物品占位符。
     *
     * <p>注册 ID：{@code xcore:dynamic_item}
     * <p>此 Item 实例被所有运行时云物品的 ItemStack 共享，通过
     * {@link cn.vanillaaa.xcore.item.component.CloudAssetComponent} 区分各自的身份。
     */
    public static final DeferredItem<DynamicItem> DYNAMIC_ITEM =
            ITEMS.register("dynamic_item", () -> new DynamicItem(
                    new Item.Properties()
                            .stacksTo(64)      // 允许堆叠，具体行为可由 meta 覆盖
            ));

    /**
     * 将此 Items 注册表挂载到 Mod 事件总线。
     * <p>必须在 {@code @Mod} 构造器内调用。
     *
     * @param modEventBus Mod 专属事件总线
     */
    public static void register(IEventBus modEventBus) {
        ITEMS.register(modEventBus);
    }
}
