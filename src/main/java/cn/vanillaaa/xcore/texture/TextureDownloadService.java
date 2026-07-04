package cn.vanillaaa.xcore.texture;

import cn.vanillaaa.xcore.config.XCoreConfig;
import cn.vanillaaa.xcore.core.AssetRegistry;
import cn.vanillaaa.xcore.core.CloudAssetDescriptor;
import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.logging.LogUtils;
import net.minecraft.client.Minecraft;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.api.distmarker.OnlyIn;
import org.slf4j.Logger;

import java.io.IOException;
import java.io.InputStream;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.Base64;
import java.util.Collection;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * 客户端纹理异步下载服务（单例，仅限物理客户端）。
 *
 * <h3>数据流</h3>
 * <pre>
 * AssetRegistry (事件触发)
 *   → submitAll(descriptors)
 *     → [下载线程池] HttpClient.send() → byte[]
 *       → [下载线程池] NativeImage.read(byte[])
 *         → [Minecraft 主线程] TextureUploader.upload()
 *           → DynamicTextureCache.put()
 * </pre>
 *
 * <h3>关键设计</h3>
 * <ul>
 *   <li><b>去重</b>：{@code inFlight} Set 防止同一资产同时触发多个下载任务。</li>
 *   <li><b>版本跳过</b>：若缓存已命中且资产版本未变，跳过下载。</li>
 *   <li><b>线程切换</b>：{@code Minecraft.getInstance()} 实现了 {@link java.util.concurrent.Executor}，
 *       用于将上传任务 enqueue 到主线程。</li>
 *   <li><b>失败隔离</b>：单个资产下载失败不影响其他资产。</li>
 * </ul>
 *
 * <p>调用 {@link #init()} 可完成服务初始化和 AssetRegistry 监听器注册，
 * 应在 {@code FMLClientSetupEvent} 中调用。
 */
@OnlyIn(Dist.CLIENT)
public final class TextureDownloadService {

    public static final TextureDownloadService INSTANCE = new TextureDownloadService();

    private static final Logger LOGGER = LogUtils.getLogger();

    /** 正在进行中的下载任务的 assetId 集合（ConcurrentHashSet）。 */
    private final Set<String> inFlight = ConcurrentHashMap.newKeySet();

    /** 记录已成功下载的资产的当前版本戳，用于与新传入的描述符比对，判断是否需要热更新。 */
    private final java.util.Map<String, String> knownVersions = new ConcurrentHashMap<>();

    /** 下载线程池（守护线程，不阻碍 JVM 退出）。 */
    private final ExecutorService downloadExecutor;

    /** Java 11 HttpClient，重用连接，异步友好。 */
    private final HttpClient httpClient;

    /** 已成功加载的纹理计数（用于调试统计）。 */
    private final AtomicInteger loadedCount = new AtomicInteger(0);

    /** 失败计数。 */
    private final AtomicInteger failedCount = new AtomicInteger(0);

    private TextureDownloadService() {
        int threads = XCoreConfig.CACHE_DOWNLOAD_THREADS.get();
        AtomicInteger threadId = new AtomicInteger(0);
        this.downloadExecutor = Executors.newFixedThreadPool(threads, runnable -> {
            Thread t = new Thread(runnable, "xcore-dl-" + threadId.getAndIncrement());
            t.setDaemon(true);
            t.setPriority(Thread.NORM_PRIORITY - 1); // 略低于正常优先级，避免下载抢占渲染线程
            return t;
        });

        this.httpClient = HttpClient.newBuilder()
                .connectTimeout(Duration.ofSeconds(XCoreConfig.CLOUD_TIMEOUT_SECONDS.get()))
                .executor(downloadExecutor)
                .build();
    }

    // -------------------------------------------------------------------------
    // 初始化
    // -------------------------------------------------------------------------

    /**
     * 初始化下载服务，并向 {@link AssetRegistry} 注册变更监听器。
     *
     * <p>此方法幂等，重复调用无副作用。
     * <p><b>应在 {@code FMLClientSetupEvent} 中调用。</b>
     */
    public void init() {
        AssetRegistry.INSTANCE.addListener(event -> {
            // 监听器在写操作完成后的同一线程（通常为主线程）上被调用
            switch (event.type()) {
                case FULL_SYNC -> {
                    // 全量同步时，清空旧缓存再批量下载
                    LOGGER.info("[xCore] TextureDownloadService: full sync triggered, {} assets.",
                            event.descriptors().size());
                    submitAll(event.descriptors());
                }
                case INCREMENTAL_UPDATE -> {
                    LOGGER.info("[xCore] TextureDownloadService: incremental update, {} assets changed.",
                            event.descriptors().size());
                    submitAll(event.descriptors());
                }
                case REMOVED -> {
                    // 资产移除时，主动淘汰对应缓存
                    for (CloudAssetDescriptor d : event.descriptors()) {
                        DynamicTextureCache.INSTANCE.invalidate(d.assetId());
                    }
                }
            }
        });
        LOGGER.info("[xCore] TextureDownloadService initialized with {} download threads.",
                XCoreConfig.CACHE_DOWNLOAD_THREADS.get());
    }

    // -------------------------------------------------------------------------
    // 下载任务提交
    // -------------------------------------------------------------------------

    /**
     * 批量提交下载任务。
     *
     * <p>对于每条描述符，若满足以下任意条件则跳过：
     * <ol>
     *   <li>该 assetId 已在 {@code inFlight} 中（正在下载）。</li>
     *   <li>该 assetId 已在 {@link DynamicTextureCache} 中（纹理就绪），
     *       且无版本更新（版本号未变则视为无需重新下载）。</li>
     * </ol>
     *
     * @param descriptors 待检查并下载的资产描述符列表
     */
    public void submitAll(Collection<CloudAssetDescriptor> descriptors) {
        for (CloudAssetDescriptor descriptor : descriptors) {
            submit(descriptor);
        }
    }

    /**
     * 提交单条资产的下载任务。
     *
     * @param descriptor 要下载贴图的资产描述符
     */
    public void submit(CloudAssetDescriptor descriptor) {
        String assetId = descriptor.assetId();

        // 去重检查 1：正在下载中
        if (!inFlight.add(assetId)) {
            LOGGER.debug("[xCore] Skipping '{}': already in-flight.", assetId);
            return;
        }

        // 版本比对：如果已知版本和当前 descriptor 的版本不一致，主动失效缓存！
        String cachedVersion = knownVersions.get(assetId);
        if (cachedVersion != null && !cachedVersion.equals(descriptor.assetVersion())) {
            // 注意：如果在非主线程可能会抛错，但 submit 通常在主线程被 AssetRegistry 监听器调用
            // 我们通过将 invalidate 加入 Minecraft 主线程执行来确保安全
            Minecraft.getInstance().execute(() -> {
                DynamicTextureCache.INSTANCE.invalidate(assetId);
            });
            // 缓存被标记为已过时，允许继续往下执行下载
            LOGGER.info("[xCore] Version changed for '{}' ({} -> {}), redownloading.", assetId, cachedVersion, descriptor.assetVersion());
        } else {
            // 去重检查 2：缓存已命中且版本未变化
            if (DynamicTextureCache.INSTANCE.isLoaded(assetId)) {
                inFlight.remove(assetId);
                LOGGER.debug("[xCore] Skipping '{}': already cached.", assetId);
                return;
            }
        }

        LOGGER.info("[xCore] Queuing texture download: '{}'  URL: {}", assetId, descriptor.textureUrl());

        CompletableFuture
                // 阶段 1：在下载线程池中执行 HTTP 请求
                .supplyAsync(() -> downloadBytes(descriptor), downloadExecutor)
                // 阶段 2：在下载线程池中解码 NativeImage（纯内存操作，无 GL 上下文依赖）
                .thenApplyAsync(bytes -> decodeImage(descriptor.assetId(), bytes), downloadExecutor)
                // 阶段 3：在 Minecraft 主线程上传到显存
                .thenAcceptAsync(
                        nativeImage -> {
                            boolean isBlock = false;
                            try {
                                cn.vanillaaa.xcore.core.ItemMetaJson meta = cn.vanillaaa.xcore.core.ItemMetaJson.fromJson(descriptor.metaJson());
                                isBlock = meta.isBlock();
                            } catch (Exception e) {
                                LOGGER.warn("[xCore] Failed to parse metaJson for isBlock: {}", e.getMessage());
                            }
                            
                            TextureUploader.upload(assetId, isBlock, nativeImage);
                            // 上传成功后更新已知版本
                            knownVersions.put(assetId, descriptor.assetVersion());
                        },
                        Minecraft.getInstance()  // Minecraft 实现了 Executor，submit 到主线程队列
                )
                // 无论成功失败，移除 inFlight 标记
                .whenComplete((ignored, throwable) -> {
                    inFlight.remove(assetId);
                    if (throwable != null) {
                        failedCount.incrementAndGet();
                        LOGGER.error("[xCore] Texture download failed for '{}': {}",
                                assetId, throwable.getMessage());
                    } else {
                        loadedCount.incrementAndGet();
                        LOGGER.info("[xCore] Texture loaded successfully for '{}'. " +
                                "Total loaded={}, failed={}", assetId,
                                loadedCount.get(), failedCount.get());
                    }
                });
    }

    /**
     * 按需下载指定 URL 的纹理并缓存（GUI 预览使用）。
     *
     * <p>与 {@link #submit(CloudAssetDescriptor)} 不同，此方法直接接受 URL 字符串，
     * 并返回 {@link CompletableFuture} 供 GUI 在下载完成时更新状态。
     *
     * @param assetId 缓存使用的资产 ID（建议使用临时 ID 如 {@code _xcore_preview_temp_}）
     * @param url     PNG 图片的 HTTP/S 地址
     * @return 下载完成后在主线程 complete 的 CompletableFuture（若失败则以异常结束）
     */
    public CompletableFuture<net.minecraft.resources.ResourceLocation> request(String assetId, String url) {
        // 强制重新下载（移除 inFlight 和缓存，以实现 Preview 的刷新语义）
        inFlight.remove(assetId);
        knownVersions.remove(assetId);
        DynamicTextureCache.INSTANCE.invalidate(assetId);

        CloudAssetDescriptor tempDescriptor = new CloudAssetDescriptor(
                assetId, url, assetId, String.valueOf(System.currentTimeMillis()), "{}");

        CompletableFuture<net.minecraft.resources.ResourceLocation> result = new CompletableFuture<>();

        inFlight.add(assetId);
        CompletableFuture
                .supplyAsync(() -> downloadBytes(tempDescriptor), downloadExecutor)
                .thenApplyAsync(bytes -> decodeImage(assetId, bytes), downloadExecutor)
                .thenAcceptAsync(nativeImage -> {
                    TextureUploader.upload(assetId, false, nativeImage);
                    // TextureUploader.upload 是同步的，所以此时纹理已就绪
                    DynamicTextureCache.INSTANCE.getLocation(assetId)
                            .ifPresentOrElse(
                                    result::complete,
                                    () -> result.completeExceptionally(
                                            new RuntimeException("Texture registered but not found in cache"))
                            );
                }, Minecraft.getInstance())
                .whenComplete((ignored, throwable) -> {
                    inFlight.remove(assetId);
                    if (throwable != null) {
                        failedCount.incrementAndGet();
                        result.completeExceptionally(throwable);
                    }
                });

        return result;
    }

    // -------------------------------------------------------------------------
    // 内部实现（运行在下载线程池）
    // -------------------------------------------------------------------------

    /**
     * 执行 HTTP GET 请求或解码 base64 data URI，返回响应体字节数组。
     *
     * <p>若 URL 以 {@code data:image/} 开头，直接解码 Base64 部分而不发送 HTTP 请求。
     *
     * @param descriptor 资产描述符（用于 URL 和日志）
     * @return 响应体字节数组
     * @throws RuntimeException 若 HTTP 状态码非 2xx 或请求超时
     */
    private byte[] downloadBytes(CloudAssetDescriptor descriptor) {
        String url = descriptor.textureUrl();

        // 处理 base64 data URI（本地文件上传）
        if (url.startsWith("data:image/")) {
            int commaIdx = url.indexOf(',');
            if (commaIdx < 0) throw new RuntimeException("Invalid data URI: missing ',' separator");
            try {
                return Base64.getDecoder().decode(url.substring(commaIdx + 1));
            } catch (IllegalArgumentException e) {
                throw new RuntimeException("Base64 decode failed for asset '" + descriptor.assetId() + "'", e);
            }
        }

        // 常规 HTTP/S 请求
        try {
            HttpRequest request = HttpRequest.newBuilder()
                    .uri(URI.create(url))
                    .timeout(Duration.ofSeconds(XCoreConfig.CLOUD_TIMEOUT_SECONDS.get()))
                    .header("User-Agent", "xCore-Mod/1.0 Minecraft/1.21.1")
                    .GET()
                    .build();

            HttpResponse<InputStream> response = httpClient.send(
                    request, HttpResponse.BodyHandlers.ofInputStream());

            if (response.statusCode() < 200 || response.statusCode() >= 300) {
                throw new IOException("HTTP " + response.statusCode() + " for " + url);
            }

            try (InputStream body = response.body()) {
                return body.readAllBytes();
            }

        } catch (IOException | InterruptedException e) {
            if (e instanceof InterruptedException) Thread.currentThread().interrupt();
            throw new RuntimeException("Download failed for asset '" + descriptor.assetId() + "'", e);
        }
    }

    /**
     * 将字节数组解码为 {@link NativeImage}（RGBA 格式）。
     *
     * @param assetId 用于错误日志
     * @param bytes   PNG 图片字节数组
     * @return 解码完成的 NativeImage（调用方负责生命周期，传入 TextureUploader 后由 DynamicTexture 托管）
     * @throws RuntimeException 若解码失败（非 PNG 或文件损坏）
     */
    private NativeImage decodeImage(String assetId, byte[] bytes) {
        try {
            return NativeImage.read(bytes);
        } catch (IOException e) {
            throw new RuntimeException("Image decode failed for asset '" + assetId + "'", e);
        }
    }

    // -------------------------------------------------------------------------
    // 状态查询
    // -------------------------------------------------------------------------

    /** @return 当前正在进行中的下载任务数 */
    public int inFlightCount() {
        return inFlight.size();
    }

    /** @return 累计成功加载的纹理数 */
    public int loadedCount() {
        return loadedCount.get();
    }

    /** @return 累计下载失败次数 */
    public int failedCount() {
        return failedCount.get();
    }
}
