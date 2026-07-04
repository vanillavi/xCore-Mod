package cn.vanillaaa.xcore;

import cn.vanillaaa.xcore.client.XCoreKeyMappings;
import cn.vanillaaa.xcore.command.XCoreCommands;
import cn.vanillaaa.xcore.config.XCoreConfig;
import cn.vanillaaa.xcore.gui.AdminAssetEditorScreen;
import cn.vanillaaa.xcore.item.DynamicItemRegistrar;
import cn.vanillaaa.xcore.item.component.XCoreDataComponents;
import cn.vanillaaa.xcore.network.handler.ServerNetworkHandler;
import cn.vanillaaa.xcore.tab.DynamicCreativeTabManager;
import cn.vanillaaa.xcore.texture.TextureDownloadService;
import com.mojang.logging.LogUtils;
import net.minecraft.client.Minecraft;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.fml.common.Mod;
import net.neoforged.fml.config.ModConfig;
import net.neoforged.fml.event.lifecycle.FMLClientSetupEvent;
import net.neoforged.fml.event.lifecycle.FMLCommonSetupEvent;
import net.neoforged.neoforge.client.event.RegisterKeyMappingsEvent;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.RegisterCommandsEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import org.slf4j.Logger;

/**
 * xCore Mod 入口类。
 *
 * <p>职责单一：编排各模块的总线注册顺序，不承载任何业务逻辑。
 * 各功能集群通过各自的 {@code XxxRegistrar} / {@code XxxManager} 静态类自治管理。
 *
 * <h3>模块注册顺序</h3>
 * <ol>
 *   <li>{@link XCoreDataComponents} — DataComponentType（必须最先注册）</li>
 *   <li>{@link DynamicItemRegistrar} — Item（依赖 DataComponentType）</li>
 *   <li>{@link cn.vanillaaa.xcore.network.XCoreNetwork} — 网络 Channel（通过 @EventBusSubscriber 自动注册）</li>
 *   <li>GameEvent 监听器 — PlayerLoggedInEvent（手动注册到 NeoForge.EVENT_BUS）</li>
 * </ol>
 */
@Mod(xCore.MODID)
public class xCore {

    /** Mod 唯一命名空间标识符，与 neoforge.mods.toml 中的 modId 保持一致。 */
    public static final String MODID = "xcore";

    private static final Logger LOGGER = LogUtils.getLogger();

    /**
     * Mod 构造器 — FML 在加载本 Mod 时自动调用。
     *
     * @param modEventBus  Mod 专属事件总线（用于注册表、生命周期事件）
     * @param modContainer Mod 容器（用于注册配置文件）
     */
    public xCore(IEventBus modEventBus, ModContainer modContainer) {
        LOGGER.info("[xCore] Initializing xCore Mod...");

        // 1. 注册 DataComponentType（必须在 Item 之前）
        XCoreDataComponents.register(modEventBus);

        // 2. 注册 Item（DynamicItem 占位符）
        DynamicItemRegistrar.register(modEventBus);
        
        // 2.5. 注册 Block 与 BlockEntity
        cn.vanillaaa.xcore.block.DynamicBlockRegistrar.register(modEventBus);
        cn.vanillaaa.xcore.block.DynamicBlockEntityRegistrar.register(modEventBus);

        // 注册 Phase 4: 动态创造标签页
        DynamicCreativeTabManager.register(modEventBus);

        // 3. 注册通用生命周期监听
        modEventBus.addListener(this::onCommonSetup);

        // 4. 注册配置文件（COMMON 类型：C/S 共享，存放于 config/ 目录）
        modContainer.registerConfig(ModConfig.Type.COMMON, XCoreConfig.SPEC, "xcore-common.toml");

        // 5. Phase 1: 将服务端游戏事件监听器手动注册到 NeoForge.EVENT_BUS
        //    （PlayerLoggedInEvent / RegisterCommandsEvent 是游戏事件，不能用 Mod 总线）
        NeoForge.EVENT_BUS.addListener(this::onPlayerLoggedIn);
        NeoForge.EVENT_BUS.addListener(this::onRegisterCommands);

        LOGGER.info("[xCore] Module registration complete.");
    }

    /**
     * FML Common Setup 阶段 — 在此进行跨端共享的初始化工作。
     *
     * @param event FML 通用初始化事件
     */
    private void onCommonSetup(FMLCommonSetupEvent event) {
        LOGGER.info("[xCore] Common setup: cloud base URL = {}", XCoreConfig.CLOUD_BASE_URL.get());
        LOGGER.info("[xCore] Common setup: texture cache max size = {}", XCoreConfig.CACHE_MAX_SIZE.get());
    }

    /**
     * 玩家登入事件监听器（服务端专用）。
     *
     * <p>在玩家成功加入服务器后，向其推送全量资产包。
     * 事件在服务端线程上触发，{@link ServerNetworkHandler#pushAssetsToPlayer} 内部直接发包。
     *
     * @param event NeoForge 玩家登入事件
     */
    private void onPlayerLoggedIn(PlayerEvent.PlayerLoggedInEvent event) {
        if (event.getEntity() instanceof ServerPlayer serverPlayer) {
            ServerNetworkHandler.pushAssetsToPlayer(serverPlayer);
        }
    }

    /**
     * 注册 Brigadier 指令（游戏事件总线）。
     *
     * @param event NeoForge 指令注册事件
     */
    private void onRegisterCommands(RegisterCommandsEvent event) {
        XCoreCommands.register(event.getDispatcher());
        LOGGER.info("[xCore] Commands registered.");
    }

    // =========================================================================
    // 客户端专属事件（仅在物理客户端执行）
    // =========================================================================

    /**
     * 客户端 Mod 事件订阅者。
     *
     * <p>通过 {@link EventBusSubscriber} 自动注册，仅在 {@link Dist#CLIENT} 下激活，
     * 避免服务端环境下因调用客户端 API 而崩溃。
     */
    @EventBusSubscriber(modid = MODID, value = Dist.CLIENT, bus = EventBusSubscriber.Bus.MOD)
    public static class ClientModEvents {

        /**
         * FML Client Setup 阶段 — 在此注册客户端相关服务。
         *
         * @param event FML 客户端初始化事件
         */
        @SubscribeEvent
        public static void onClientSetup(FMLClientSetupEvent event) {
            LOGGER.info("[xCore] Client setup initiated.");
            event.enqueueWork(TextureDownloadService.INSTANCE::init);
        }

        @SubscribeEvent
        public static void onRegisterClientExtensions(net.neoforged.neoforge.client.extensions.common.RegisterClientExtensionsEvent event) {
            event.registerBlock(new net.neoforged.neoforge.client.extensions.common.IClientBlockExtensions() {
                @Override
                public boolean addDestroyEffects(net.minecraft.world.level.block.state.BlockState state, net.minecraft.world.level.Level level, net.minecraft.core.BlockPos pos, net.minecraft.client.particle.ParticleEngine manager) {
                    if (level.getBlockEntity(pos) instanceof cn.vanillaaa.xcore.block.DynamicBlockEntity be) {
                        String assetId = be.getAssetId();
                        if (assetId != null && !assetId.isEmpty()) {
                            cn.vanillaaa.xcore.core.CloudAssetDescriptor desc = cn.vanillaaa.xcore.core.AssetRegistry.INSTANCE.get(assetId);
                            boolean useDust = false;
                            if (desc != null) {
                                cn.vanillaaa.xcore.core.ItemMetaJson meta = cn.vanillaaa.xcore.core.ItemMetaJson.fromJson(desc.metaJson());
                                useDust = meta.isBlockDust();
                            }
                            
                            if (useDust) {
                                int color = cn.vanillaaa.xcore.texture.DynamicTextureCache.INSTANCE.getAverageColor(assetId);
                                // Spawn some colored dust particles
                                float r = ((color >> 16) & 0xFF) / 255.0f;
                                float g = ((color >> 8) & 0xFF) / 255.0f;
                                float b = (color & 0xFF) / 255.0f;
                                net.minecraft.core.particles.DustParticleOptions options = new net.minecraft.core.particles.DustParticleOptions(new org.joml.Vector3f(r, g, b), 1.0f);
                                for (int i = 0; i < 20; i++) {
                                    double px = pos.getX() + level.random.nextDouble();
                                    double py = pos.getY() + level.random.nextDouble();
                                    double pz = pos.getZ() + level.random.nextDouble();
                                    double vx = (level.random.nextDouble() - 0.5D) * 0.5D;
                                    double vy = (level.random.nextDouble() - 0.5D) * 0.5D;
                                    double vz = (level.random.nextDouble() - 0.5D) * 0.5D;
                                    level.addParticle(options, px, py, pz, vx, vy, vz);
                                }
                            } else {
                                net.minecraft.resources.ResourceLocation loc = cn.vanillaaa.xcore.texture.DynamicTextureCache.buildLocation(assetId);
                                cn.vanillaaa.xcore.particle.DynamicBlockParticle.addVanillaLikeDestroyEffects(state, level, pos, manager, loc);
                            }
                        }
                    }
                    return true;
                }

                @Override
                public boolean addHitEffects(net.minecraft.world.level.block.state.BlockState state, net.minecraft.world.level.Level level, net.minecraft.world.phys.HitResult target, net.minecraft.client.particle.ParticleEngine manager) {
                    if (target instanceof net.minecraft.world.phys.BlockHitResult blockTarget) {
                        net.minecraft.core.BlockPos pos = blockTarget.getBlockPos();
                        if (level.getBlockEntity(pos) instanceof cn.vanillaaa.xcore.block.DynamicBlockEntity be) {
                            String assetId = be.getAssetId();
                            if (assetId != null && !assetId.isEmpty()) {
                            cn.vanillaaa.xcore.core.CloudAssetDescriptor desc = cn.vanillaaa.xcore.core.AssetRegistry.INSTANCE.get(assetId);
                            boolean useDust = false;
                            if (desc != null) {
                                cn.vanillaaa.xcore.core.ItemMetaJson meta = cn.vanillaaa.xcore.core.ItemMetaJson.fromJson(desc.metaJson());
                                useDust = meta.isBlockDust();
                            }
                            if (useDust) {
                                int color = cn.vanillaaa.xcore.texture.DynamicTextureCache.INSTANCE.getAverageColor(assetId);
                                float r = ((color >> 16) & 0xFF) / 255.0f;
                                float g = ((color >> 8) & 0xFF) / 255.0f;
                                float b = (color & 0xFF) / 255.0f;
                                net.minecraft.core.particles.DustParticleOptions options = new net.minecraft.core.particles.DustParticleOptions(new org.joml.Vector3f(r, g, b), 0.5f);
                                double px = pos.getX() + level.random.nextDouble();
                                double py = pos.getY() + level.random.nextDouble();
                                double pz = pos.getZ() + level.random.nextDouble();
                                level.addParticle(options, px, py, pz, 0, 0, 0);
                            } else {
                                net.minecraft.resources.ResourceLocation loc = cn.vanillaaa.xcore.texture.DynamicTextureCache.buildLocation(assetId);
                                cn.vanillaaa.xcore.particle.DynamicBlockParticle.addVanillaLikeHitEffects(state, level, pos, blockTarget.getDirection(), manager, loc);
                            }
                        }
                        }
                    }
                    return true;
                }
            }, cn.vanillaaa.xcore.block.DynamicBlockRegistrar.DYNAMIC_BLOCK.get());
        }

        /**
         * 注册键位绑定（Mod 总线事件）。
         */
        @SubscribeEvent
        public static void onRegisterKeyMappings(RegisterKeyMappingsEvent event) {
            event.register(XCoreKeyMappings.OPEN_ADMIN_GUI);
            LOGGER.info("[xCore] Key mappings registered.");
        }

        /**
         * 注册额外的模型，确保 dynamic_block.json 即使没有实体物品指向它也能被加载。
         */
        @SubscribeEvent
        public static void onRegisterAdditionalModels(net.neoforged.neoforge.client.event.ModelEvent.RegisterAdditional event) {
            event.register(net.minecraft.client.resources.model.ModelResourceLocation.standalone(
                    net.minecraft.resources.ResourceLocation.fromNamespaceAndPath(MODID, "item/dynamic_block")
            ));
        }

        /**
         * 拦截模型烘焙完成事件，替换动态物品和方块的基础模型为我们的包装类。
         */
        @SubscribeEvent
        public static void onModifyBakingResult(net.neoforged.neoforge.client.event.ModelEvent.ModifyBakingResult event) {
            // 注意：物品在原版中的默认变体名称为 "inventory"
            net.minecraft.client.resources.model.ModelResourceLocation itemLoc = 
                    new net.minecraft.client.resources.model.ModelResourceLocation(
                            net.minecraft.resources.ResourceLocation.fromNamespaceAndPath(MODID, "dynamic_item"), "inventory"
                    );
            // block.json 是我们在 RegisterAdditional 中手动注册的，为 standalone
            net.minecraft.client.resources.model.ModelResourceLocation blockLoc = 
                    net.minecraft.client.resources.model.ModelResourceLocation.standalone(
                            net.minecraft.resources.ResourceLocation.fromNamespaceAndPath(MODID, "item/dynamic_block")
                    );

            // 用于方块实体在世界渲染的 BlockState Model
            net.minecraft.client.resources.model.ModelResourceLocation blockStateLoc =
                    new net.minecraft.client.resources.model.ModelResourceLocation(
                            net.minecraft.resources.ResourceLocation.fromNamespaceAndPath(MODID, "dynamic_block"), ""
                    );

            net.minecraft.client.resources.model.BakedModel originalItemModel = event.getModels().get(itemLoc);
            net.minecraft.client.resources.model.BakedModel originalBlockModel = event.getModels().get(blockLoc);
            net.minecraft.client.resources.model.BakedModel originalBlockStateModel = event.getModels().get(blockStateLoc);

            if (originalItemModel != null && originalBlockModel != null) {
                event.getModels().put(itemLoc, new cn.vanillaaa.xcore.render.DynamicItemWrapperModel(originalItemModel, originalBlockModel));
                LOGGER.info("[xCore] Successfully wrapped dynamic_item model.");
            } else {
                LOGGER.error("[xCore] Failed to find original models for dynamic_item or dynamic_block!");
            }

            if (originalBlockStateModel != null) {
                event.getModels().put(blockStateLoc, new cn.vanillaaa.xcore.render.DynamicBlockModel(originalBlockStateModel));
            }
        }

        /**
         * 注册 BlockEntityRenderer。
         */
        @SubscribeEvent
        public static void onRegisterRenderers(net.neoforged.neoforge.client.event.EntityRenderersEvent.RegisterRenderers event) {
            event.registerBlockEntityRenderer(
                    cn.vanillaaa.xcore.block.DynamicBlockEntityRegistrar.DYNAMIC_BLOCK_ENTITY.get(),
                    cn.vanillaaa.xcore.render.DynamicBlockEntityRenderer::new
            );
        }
    }

    @EventBusSubscriber(modid = MODID, value = Dist.CLIENT, bus = EventBusSubscriber.Bus.GAME)
    public static class ClientGameEvents {
        /**
         * 处理按键输入，G 键打开管理员 GUI。
         */
        @SubscribeEvent
        public static void onClientTick(net.neoforged.neoforge.client.event.ClientTickEvent.Post event) {
            // 在每帧末检测按键 — 此方式确保不与 EditBox 输入冲突
            while (XCoreKeyMappings.OPEN_ADMIN_GUI.consumeClick()) {
                Minecraft mc = Minecraft.getInstance();
                if (mc.screen == null) {
                    if (cn.vanillaaa.xcore.core.ClientAdminManager.INSTANCE.isAdmin()) {
                        mc.setScreen(new AdminAssetEditorScreen());
                    } else {
                        if (mc.player != null) {
                            mc.player.displayClientMessage(net.minecraft.network.chat.Component.literal("§c[xCore] 您没有 xCore Admin 权限！请使用 /xcore admin [ID] [Password] 验证。"), false);
                        }
                    }
                }
            }
        }
    }
}
