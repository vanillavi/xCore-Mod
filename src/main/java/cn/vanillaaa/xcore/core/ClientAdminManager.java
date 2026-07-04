package cn.vanillaaa.xcore.core;

import net.neoforged.api.distmarker.Dist;
import net.neoforged.api.distmarker.OnlyIn;

/**
 * 客户端 xCore Admin 权限管理器。
 */
@OnlyIn(Dist.CLIENT)
public final class ClientAdminManager {

    public static final ClientAdminManager INSTANCE = new ClientAdminManager();

    private boolean isAdmin = false;

    private ClientAdminManager() {}

    public boolean isAdmin() {
        return isAdmin;
    }

    public void setAdmin(boolean admin) {
        isAdmin = admin;
    }
}
