package cn.vanillaaa.xcore.command;

import cn.vanillaaa.xcore.cloud.CloudAssetManager;
import cn.vanillaaa.xcore.core.CloudAssetDescriptor;
import cn.vanillaaa.xcore.network.handler.ServerNetworkHandler;
import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.logging.LogUtils;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.network.chat.Component;
import org.slf4j.Logger;

import cn.vanillaaa.xcore.core.AdminManager;
import cn.vanillaaa.xcore.network.packet.S2CAdminAuthStatusPacket;
import net.minecraft.commands.arguments.ResourceLocationArgument;
import net.neoforged.neoforge.network.PacketDistributor;

import java.nio.charset.StandardCharsets;
import java.util.Base64;
import java.util.Collection;

/**
 * xCore 服务端 Brigadier 指令树。
 *
 * <h3>所有子命令均需要 OP Level 2</h3>
 * <pre>
 *   /xcore push &lt;id&gt; &lt;displayName&gt; &lt;textureUrl&gt; [version]
 *   /xcore list
 *   /xcore clear
 *   /xcore remove &lt;id&gt;
 * </pre>
 *
 * <p>注册入口：在 {@link cn.vanillaaa.xcore.xCore} 构造器内通过
 * {@code NeoForge.EVENT_BUS.addListener} 订阅 {@code RegisterCommandsEvent}。
 */
public final class XCoreCommands {

    private static final Logger LOGGER = LogUtils.getLogger();

    private XCoreCommands() {}

    /**
     * 向 Brigadier 调度器注册 {@code /xcore} 指令树。
     *
     * @param dispatcher 由 {@code RegisterCommandsEvent} 提供的调度器
     */
    public static void register(CommandDispatcher<CommandSourceStack> dispatcher) {
        dispatcher.register(
            Commands.literal("xcore")

                // /xcore admin <id> <password>
                // /xcore admin list
                // /xcore admin remove <playerName>
                .then(Commands.literal("admin")
                    .then(Commands.argument("id", StringArgumentType.string())
                        .then(Commands.argument("password", StringArgumentType.greedyString())
                            .executes(ctx -> {
                                String id = StringArgumentType.getString(ctx, "id");
                                String password = StringArgumentType.getString(ctx, "password");
                                return executeAdminAuth(ctx.getSource(), id, password);
                            })
                        )
                    )
                    .then(Commands.literal("list")
                        .executes(ctx -> executeAdminList(ctx.getSource()))
                    )
                    .then(Commands.literal("remove")
                        .then(Commands.argument("player", StringArgumentType.string())
                            .executes(ctx -> {
                                String player = StringArgumentType.getString(ctx, "player");
                                return executeAdminRemove(ctx.getSource(), player);
                            })
                        )
                    )
                )

                // /xcore push <id> <displayName> <textureUrl> [version]
                .then(Commands.literal("push")
                    .then(Commands.argument("id", ResourceLocationArgument.id())
                        .then(Commands.argument("displayName", StringArgumentType.string())
                            .then(Commands.argument("textureUrl", StringArgumentType.string())

                                // 有 version 参数版本
                                .then(Commands.argument("version", StringArgumentType.word())
                                    .executes(ctx -> {
                                        String id      = ResourceLocationArgument.getId(ctx, "id").toString();
                                        String name    = StringArgumentType.getString(ctx, "displayName");
                                        String url     = StringArgumentType.getString(ctx, "textureUrl");
                                        String ver     = StringArgumentType.getString(ctx, "version");
                                        return executePush(ctx.getSource(), id, name, url, ver);
                                    }))

                                // 无 version 参数版本（自动生成时间戳）
                                .executes(ctx -> {
                                    String id   = ResourceLocationArgument.getId(ctx, "id").toString();
                                    String name = StringArgumentType.getString(ctx, "displayName");
                                    String url  = StringArgumentType.getString(ctx, "textureUrl");
                                    return executePush(ctx.getSource(), id, name, url,
                                            String.valueOf(System.currentTimeMillis()));
                                })
                            )
                        )
                    )
                )

                // /xcore list
                .then(Commands.literal("list")
                    .executes(ctx -> executeList(ctx.getSource())))

                // /xcore clear
                .then(Commands.literal("clear")
                    .executes(ctx -> executeClear(ctx.getSource())))

                // /xcore remove <id>
                .then(Commands.literal("remove")
                    .then(Commands.argument("id", StringArgumentType.word())
                        .executes(ctx -> {
                            String id = StringArgumentType.getString(ctx, "id");
                            return executeRemove(ctx.getSource(), id);
                        })))
        );
    }

    // -------------------------------------------------------------------------
    // 子命令实现
    // -------------------------------------------------------------------------

    /**
     * 验证并注册为 xCore Admin
     */
    private static int executeAdminAuth(CommandSourceStack source, String id, String password) {
        if (!source.isPlayer()) {
            source.sendSuccess(() -> Component.literal("§c[xCore] Console is already Admin."), false);
            return 1;
        }
        
        try {
            String expectedHash = Base64.getEncoder().encodeToString(id.getBytes(StandardCharsets.UTF_8));
            if (password.equals(expectedHash)) {
                net.minecraft.server.level.ServerPlayer player = source.getPlayer();
                AdminManager.INSTANCE.addAdmin(player.getUUID(), player.getGameProfile().getName());
                PacketDistributor.sendToPlayer(player, new S2CAdminAuthStatusPacket(true));
                source.sendSuccess(() -> Component.literal("§a[xCore] 认证成功！您现在已拥有 xCore Admin 权限。"), false);
                LOGGER.info("[xCore] Player '{}' authenticated as xCore Admin with id '{}'", player.getGameProfile().getName(), id);
                return 1;
            } else {
                source.sendFailure(Component.literal("§c[xCore] 认证失败：密码错误。"));
                return 0;
            }
        } catch (Exception e) {
            source.sendFailure(Component.literal("§c[xCore] 认证错误：" + e.getMessage()));
            return 0;
        }
    }

    /**
     * 列出当前所有管理员
     */
    private static int executeAdminList(CommandSourceStack source) {
        if (!AdminManager.INSTANCE.isAdmin(source)) {
            source.sendFailure(Component.literal("§c[xCore] 您没有 xCore Admin 权限！"));
            return 0;
        }
        var admins = AdminManager.INSTANCE.getAdmins();
        if (admins.isEmpty()) {
            source.sendSuccess(() -> Component.literal("§7[xCore] 当前没有任何在线记录的 xCore Admin。"), false);
            return 1;
        }
        source.sendSuccess(() -> Component.literal("§6[xCore] xCore Admins (" + admins.size() + "):"), false);
        for (var entry : admins.entrySet()) {
            source.sendSuccess(() -> Component.literal("  §e- " + entry.getValue() + " §8(" + entry.getKey() + ")"), false);
        }
        return admins.size();
    }

    /**
     * 移除目标管理员权限
     */
    private static int executeAdminRemove(CommandSourceStack source, String playerName) {
        if (!AdminManager.INSTANCE.isAdmin(source)) {
            source.sendFailure(Component.literal("§c[xCore] 您没有 xCore Admin 权限！"));
            return 0;
        }
        
        var admins = AdminManager.INSTANCE.getAdmins();
        java.util.UUID targetUuid = null;
        for (var entry : admins.entrySet()) {
            if (entry.getValue().equalsIgnoreCase(playerName)) {
                targetUuid = entry.getKey();
                break;
            }
        }
        
        if (targetUuid == null) {
            source.sendFailure(Component.literal("§c[xCore] 找不到名为 '" + playerName + "' 的 Admin 记录。"));
            return 0;
        }
        
        AdminManager.INSTANCE.removeAdmin(targetUuid);
        // 如果玩家在线，向他发包剥夺权限
        net.minecraft.server.level.ServerPlayer targetPlayer = source.getServer().getPlayerList().getPlayer(targetUuid);
        if (targetPlayer != null) {
            PacketDistributor.sendToPlayer(targetPlayer, new S2CAdminAuthStatusPacket(false));
            targetPlayer.sendSystemMessage(Component.literal("§c[xCore] 您的 xCore Admin 权限已被撤销。"));
        }
        
        source.sendSuccess(() -> Component.literal("§a[xCore] 成功移除了 '" + playerName + "' 的 xCore Admin 权限。"), true);
        return 1;
    }

    /**
     * 推送一条新资产到服务端并广播给所有客户端。
     */
    private static int executePush(CommandSourceStack source,
                                   String id, String displayName, String url, String version) {
        if (!AdminManager.INSTANCE.isAdmin(source)) {
            source.sendFailure(Component.literal("§c[xCore] 您没有 xCore Admin 权限！"));
            return 0;
        }
        try {
            CloudAssetDescriptor descriptor = new CloudAssetDescriptor(id, url, displayName, version, "{}");
            CloudAssetManager.INSTANCE.addOrUpdate(descriptor);
            ServerNetworkHandler.broadcastAssetsToAll(true);

            int count = source.getServer().getPlayerList().getPlayers().size();
            source.sendSuccess(() -> Component.literal(
                    "§a[xCore] Asset '§e" + id + "§a' pushed and broadcast to §e"
                    + count + "§a player(s). (v=" + version + ")"), true);

            LOGGER.info("[xCore] Command push: id='{}', url='{}', v='{}'.", id, url, version);
            return 1;
        } catch (IllegalArgumentException e) {
            source.sendFailure(Component.literal("§c[xCore] Invalid asset: " + e.getMessage()));
            return 0;
        }
    }

    /**
     * 向命令发送者列出服务端当前所有资产。
     */
    private static int executeList(CommandSourceStack source) {
        Collection<CloudAssetDescriptor> assets = CloudAssetManager.INSTANCE.snapshot();
        if (assets.isEmpty()) {
            source.sendSuccess(() -> Component.literal("§7[xCore] No assets registered on server."), false);
            return 0;
        }
        source.sendSuccess(() -> Component.literal(
                "§6[xCore] Server assets (" + assets.size() + "):"), false);
        
        boolean isAdmin = AdminManager.INSTANCE.isAdmin(source);
        for (CloudAssetDescriptor d : assets) {
            String urlStr = isAdmin ? d.textureUrl() : "***PROTECTED***";
            source.sendSuccess(() -> Component.literal(
                    "  §e" + d.assetId() + " §7v=" + d.assetVersion()
                    + " §7name='" + d.displayName() + "'"
                    + " §7url=" + urlStr), false);
        }
        return assets.size();
    }

    /**
     * 清空服务端所有资产并向全服广播。
     */
    private static int executeClear(CommandSourceStack source) {
        if (!AdminManager.INSTANCE.isAdmin(source)) {
            source.sendFailure(Component.literal("§c[xCore] 您没有 xCore Admin 权限！"));
            return 0;
        }
        int count = CloudAssetManager.INSTANCE.size();
        CloudAssetManager.INSTANCE.clear();
        ServerNetworkHandler.broadcastAssetsToAll(false);
        source.sendSuccess(() -> Component.literal(
                "§a[xCore] Cleared " + count + " assets and broadcast to all clients."), true);
        return count;
    }

    /**
     * 移除指定资产并向全服广播更新。
     */
    private static int executeRemove(CommandSourceStack source, String id) {
        if (!AdminManager.INSTANCE.isAdmin(source)) {
            source.sendFailure(Component.literal("§c[xCore] 您没有 xCore Admin 权限！"));
            return 0;
        }
        // CloudAssetManager 没有单个 remove，用 snapshot + replaceAll 模拟
        var before = CloudAssetManager.INSTANCE.snapshot();
        var after = before.stream()
                .filter(d -> !d.assetId().equals(id))
                .toList();

        if (after.size() == before.size()) {
            source.sendFailure(Component.literal("§c[xCore] Asset '" + id + "' not found."));
            return 0;
        }

        CloudAssetManager.INSTANCE.replaceAll(after);
        ServerNetworkHandler.broadcastAssetsToAll(false);
        source.sendSuccess(() -> Component.literal(
                "§a[xCore] Asset '§e" + id + "§a' removed and broadcast to all clients."), true);
        return 1;
    }
}
