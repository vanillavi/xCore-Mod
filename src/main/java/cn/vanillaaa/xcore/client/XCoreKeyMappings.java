package cn.vanillaaa.xcore.client;

import net.minecraft.client.KeyMapping;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.api.distmarker.OnlyIn;
import org.lwjgl.glfw.GLFW;

/**
 * xCore 客户端键位绑定定义（仅限物理客户端）。
 *
 * <p>通过 {@code RegisterKeyMappingsEvent} 注册（见 {@link cn.vanillaaa.xcore.xCore.ClientModEvents}）。
 * 按键响应逻辑在同一类中的 {@code InputEvent.Key} 监听器处理。
 */
@OnlyIn(Dist.CLIENT)
public final class XCoreKeyMappings {

    private XCoreKeyMappings() {}

    /**
     * 打开 xCore 管理员资产编辑器 GUI。
     *
     * <p>默认绑定到 {@code G} 键，分类为 {@code key.categories.xcore}。
     * 仅在拥有 OP 权限时有意义（发包层会做二次校验）。
     */
    public static final KeyMapping OPEN_ADMIN_GUI = new KeyMapping(
            "key.xcore.open_admin_gui",         // 翻译键
            GLFW.GLFW_KEY_G,                     // 默认按键
            "key.categories.xcore"               // 分类翻译键
    );
}
