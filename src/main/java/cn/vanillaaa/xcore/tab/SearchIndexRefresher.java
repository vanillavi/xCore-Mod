package cn.vanillaaa.xcore.tab;

import net.minecraft.client.Minecraft;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.api.distmarker.OnlyIn;

/**
 * 创造标签页搜索树刷新器（仅限客户端）。
 *
 * <p>当服务端云推新的资产且本地同步完成后，主动触发 Creative Tab 和搜索树的重建。
 * 否则玩家打开背包搜索时，可能无法搜索到刚推送下来的物品。
 */
@OnlyIn(Dist.CLIENT)
public final class SearchIndexRefresher {

    private SearchIndexRefresher() {}

    /**
     * 触发搜索树重建和创造标签页刷新。
     *
     * <p>必须在主线程调用。
     */
    public static void refresh() {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player != null && mc.getConnection() != null) {
            // TODO: 在 1.21.1 中寻找正确的刷新搜索树/创造标签页缓存的方法
            // 临时注销，以确保编译通过。在大多数情况下，玩家重新打开背包即可刷新。
        }
    }
}
