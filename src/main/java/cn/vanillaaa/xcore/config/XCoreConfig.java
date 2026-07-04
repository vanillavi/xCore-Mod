package cn.vanillaaa.xcore.config;

import net.neoforged.neoforge.common.ModConfigSpec;

/**
 * xCore Mod 配置项。
 *
 * <p>使用 NeoForge 的 {@link ModConfigSpec} 构建，配置文件类型为 {@code COMMON}（服务端/客户端共享）。
 * 配置文件路径：{@code config/xcore-common.toml}
 *
 * <h3>配置分组</h3>
 * <ul>
 *   <li><b>cloud</b> — 云端连接相关（URL、超时、重试）</li>
 *   <li><b>cache</b> — 客户端纹理缓存相关（容量、淘汰策略）</li>
 *   <li><b>sync</b> — 资产同步行为（间隔、增量开关）</li>
 *   <li><b>debug</b> — 调试辅助开关</li>
 * </ul>
 */
public final class XCoreConfig {

    private XCoreConfig() {}

    public static final ModConfigSpec SPEC;

    // -------------------------------------------------------------------------
    // Cloud 配置组
    // -------------------------------------------------------------------------

    /** 云端资产清单的基础 URL（必须以 / 结尾）。 */
    public static final ModConfigSpec.ConfigValue<String> CLOUD_BASE_URL;

    /** HTTP 请求超时时间（秒）。 */
    public static final ModConfigSpec.IntValue CLOUD_TIMEOUT_SECONDS;

    /** HTTP 请求失败后的最大重试次数。 */
    public static final ModConfigSpec.IntValue CLOUD_MAX_RETRIES;

    // -------------------------------------------------------------------------
    // Cache 配置组
    // -------------------------------------------------------------------------

    /**
     * 客户端 LRU 纹理缓存最大容量（以贴图张数计）。
     * <p>超出后，最近最少使用的贴图将被 {@code DynamicTexture.close()} 从显存中释放。
     */
    public static final ModConfigSpec.IntValue CACHE_MAX_SIZE;

    /** 纹理并发下载线程数上限。 */
    public static final ModConfigSpec.IntValue CACHE_DOWNLOAD_THREADS;

    // -------------------------------------------------------------------------
    // Sync 配置组
    // -------------------------------------------------------------------------

    /**
     * 服务端主动推送资产的间隔（秒），{@code 0} 表示仅在玩家登录时推送一次。
     */
    public static final ModConfigSpec.IntValue SYNC_INTERVAL_SECONDS;

    /**
     * 是否启用增量更新模式。
     * <ul>
     *   <li>{@code true}：仅下发版本变化的资产（节省带宽）。</li>
     *   <li>{@code false}：每次推送全量资产包。</li>
     * </ul>
     */
    public static final ModConfigSpec.BooleanValue SYNC_INCREMENTAL_ENABLED;

    // -------------------------------------------------------------------------
    // Debug 配置组
    // -------------------------------------------------------------------------

    /**
     * 是否在物品 Tooltip 上显示 xCore 调试信息（无需开启 F3+H）。
     */
    public static final ModConfigSpec.BooleanValue DEBUG_SHOW_TOOLTIP;

    /**
     * 是否将贴图下载过程的详细日志输出到控制台。
     */
    public static final ModConfigSpec.BooleanValue DEBUG_VERBOSE_TEXTURE_LOG;

    // -------------------------------------------------------------------------
    // Static Initializer
    // -------------------------------------------------------------------------

    static {
        ModConfigSpec.Builder builder = new ModConfigSpec.Builder();

        // --- Cloud ---
        builder.comment("Cloud asset server settings").push("cloud");

        CLOUD_BASE_URL = builder
                .comment("Base URL of the cloud asset manifest server.",
                         "The server must serve a JSON manifest at <baseUrl>manifest.json",
                         "Example: https://assets.example.com/xcore/")
                .define("baseUrl", "https://example.com/xcore-assets/");

        CLOUD_TIMEOUT_SECONDS = builder
                .comment("HTTP request timeout in seconds.")
                .defineInRange("timeoutSeconds", 10, 1, 120);

        CLOUD_MAX_RETRIES = builder
                .comment("Maximum number of HTTP retry attempts on failure.")
                .defineInRange("maxRetries", 3, 0, 10);

        builder.pop();

        // --- Cache ---
        builder.comment("Client-side dynamic texture cache settings").push("cache");

        CACHE_MAX_SIZE = builder
                .comment("Maximum number of dynamic textures to hold in GPU memory (LRU eviction).",
                         "Higher values consume more VRAM. Recommended: 64-512.")
                .defineInRange("maxSize", 256, 16, 4096);

        CACHE_DOWNLOAD_THREADS = builder
                .comment("Maximum concurrent texture download threads.")
                .defineInRange("downloadThreads", 4, 1, 16);

        builder.pop();

        // --- Sync ---
        builder.comment("Asset synchronization behavior").push("sync");

        SYNC_INTERVAL_SECONDS = builder
                .comment("How often (in seconds) the server re-pushes the asset list to clients.",
                         "Set to 0 to only push once when the player joins.")
                .defineInRange("intervalSeconds", 0, 0, 3600);

        SYNC_INCREMENTAL_ENABLED = builder
                .comment("Enable incremental updates (only send changed assets, reduces bandwidth).")
                .define("incrementalEnabled", true);

        builder.pop();

        // --- Debug ---
        builder.comment("Debug and diagnostic settings").push("debug");

        DEBUG_SHOW_TOOLTIP = builder
                .comment("Show xCore asset info in item tooltips without needing F3+H.")
                .define("showTooltip", false);

        DEBUG_VERBOSE_TEXTURE_LOG = builder
                .comment("Log detailed texture download progress to the console.")
                .define("verboseTextureLog", false);

        builder.pop();

        SPEC = builder.build();
    }
}
