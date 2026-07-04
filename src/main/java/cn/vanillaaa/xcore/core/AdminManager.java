package cn.vanillaaa.xcore.core;

import net.minecraft.commands.CommandSourceStack;
import net.minecraft.server.level.ServerPlayer;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 服务端 xCore Admin 权限管理器。
 */
public final class AdminManager {

    public static final AdminManager INSTANCE = new AdminManager();

    private final Map<UUID, String> admins = new ConcurrentHashMap<>();

    private AdminManager() {}

    /**
     * 判断给定玩家的 UUID 是否拥有 xCore Admin 权限。
     */
    public boolean isAdmin(UUID uuid) {
        return admins.containsKey(uuid);
    }

    /**
     * 判断给定指令发送者是否拥有 xCore Admin 权限（控制台默认有权限）。
     */
    public boolean isAdmin(CommandSourceStack source) {
        if (!source.isPlayer()) {
            return true; // 控制台默认拥有最高权限
        }
        ServerPlayer player = source.getPlayer();
        return player != null && isAdmin(player.getUUID());
    }

    /**
     * 将玩家添加至 xCore Admin 列表。
     */
    public void addAdmin(UUID uuid, String name) {
        admins.put(uuid, name);
    }

    /**
     * 从 xCore Admin 列表中移除玩家。
     */
    public void removeAdmin(UUID uuid) {
        admins.remove(uuid);
    }

    /**
     * 获取所有管理员列表。
     */
    public Map<UUID, String> getAdmins() {
        return admins;
    }
}
