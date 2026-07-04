package cn.vanillaaa.xcore.gui;

import cn.vanillaaa.xcore.core.ItemMetaJson;
import cn.vanillaaa.xcore.network.packet.C2SAssetPushPacket;
import cn.vanillaaa.xcore.texture.DynamicTextureCache;
import cn.vanillaaa.xcore.texture.TextureDownloadService;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.api.distmarker.OnlyIn;
import net.neoforged.neoforge.network.PacketDistributor;

import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Base64;
import java.util.List;
import java.util.Optional;
import java.util.stream.Collectors;

/**
 * xCore 管理员资产编辑器 GUI（仅限物理客户端）。
 *
 * <h3>三标签页结构</h3>
 * <pre>
 *  ┌──────────────────────────────────────────────────────────────┐
 *  │  ✦ xCore Asset Editor                            ┌────────┐ │
 *  │  [  Basic  ] [Description] [Attributes]          │preview │ │
 *  │  ─────────────────────────────────────────        │ 80×80  │ │
 *  │  (content changes per tab)                        └────────┘ │
 *  │                                                              │
 *  │  [Preview] [▶ Push to Server] [Done]                         │
 *  │  Status: ────────────────────────────────────────────────── │
 *  └──────────────────────────────────────────────────────────────┘
 * </pre>
 *
 * <p>标签页切换时保存当前页数值，清除 widget，重建；保证数据在标签间不丢失。
 */
@OnlyIn(Dist.CLIENT)
public class AdminAssetEditorScreen extends Screen {

    // ── Layout ─────────────────────────────────────────────────────────────────
    private static final int PANEL_W   = 462;
    private static final int PANEL_H   = 270;
    private static final int PREV_SIZE = 80;          // Preview box
    private static final int PAD       = 12;
    private static final int ROW_H     = 20;
    private static final int LBL_W     = 104;         // Label column width
    private static final int FIELD_W   = 226;         // Normal field width
    private static final int TAB_W     = 96;
    private static final int TAB_H     = 16;
    private static final int CONTENT_Y = 44;          // Content area top (relative to panel)

    /** Rarity names/colors, index matches savedRarity */
    private static final String[] RARITY_NAMES  = {"COMMON", "UNCOMMON", "RARE", "EPIC"};
    private static final int[]    RARITY_COLORS = {0xFFFFFF, 0xFFFF55, 0x55FFFF, 0xFF55FF};

    /** Sound names for blocks */
    private static final String[] SOUND_NAMES = {"STONE", "WOOD", "METAL", "GLASS"};

    // ── Persistent cross-tab state ─────────────────────────────────────────────
    private int currentTab = 0;

    // Tab 0 — Basic
    private String sId          = "";
    private String sName        = "";
    private String sUrl         = "";   // always holds the real URL or data URI
    private String sVersion     = "";
    private boolean sLocalFile  = false;
    private String sLocalName   = "";   // display-only filename

    // Tab 1 — Description
    private final String[] sLore = {"", "", "", "", ""};

    // Tab 2 — Attributes
    private String  sMaxStack   = "64";
    private int     sRarity     = 0;    // 0=COMMON 1=UNCOMMON 2=RARE 3=EPIC
    private boolean sIsFood     = false;
    private String  sFoodVal    = "4";
    private String  sSat        = "0.6";
    private String  sEatSeconds = "1.6";
    private boolean sCanAlwaysEat = false;
    private boolean sIsDrink    = false;
    private java.util.List<cn.vanillaaa.xcore.core.DynamicEffect> sEffects = new java.util.ArrayList<>();

    // Tab 3 — Block
    private boolean sIsBlock        = false;
    private String  sBlockHardness  = "1.5";
    private String  sBlockResist    = "6.0";
    private String  sBlockLight     = "0";
    private int     sBlockSound     = 0;
    private boolean sBlockSolid     = true;
    private boolean sBlockDust      = false;

    // ── Current-tab widgets (rebuilt on switch) ────────────────────────────────
    private EditBox wId, wName, wUrl, wVer;
    private final EditBox[] wLore = new EditBox[5];
    private EditBox wStack, wFoodVal, wSat, wEatSeconds;
    private final Button[] wRarity = new Button[4];
    private Button wFoodToggle, wCanAlwaysEatToggle, wIsDrinkToggle, wEditEffectsBtn;

    // Tab 3 - Block
    private Button wBlockToggle, wBlockSolidToggle, wBlockDustToggle;
    private EditBox wBlockHardness, wBlockResist, wBlockLight;
    private final Button[] wBlockSoundBtn = new Button[4];
    
    private boolean isDropdownOpen = false;

    // ── Status / preview ──────────────────────────────────────────────────────
    private static final String PREVIEW_ID = "_xcgui_prev_";
    private String statusText  = "§8Ready. Fill in the fields and click Push.";
    private int    statusColor = 0x888888;

    // ==========================================================================

    public AdminAssetEditorScreen() {
        super(Component.literal("xCore Asset Editor"));
    }

    @Override
    protected void init() {
        buildTab(currentTab);
    }

    // ── Tab lifecycle ──────────────────────────────────────────────────────────

    private void buildTab(int tab) {
        saveCurrent();
        currentTab = tab;
        clearWidgets();

        int cx = cx(), cy = cy();

        // ── Tab strip buttons ──
        String[] tabs = {"Basic", "Description", "Attributes", "Block"};
        for (int i = 0; i < 4; i++) {
            final int idx = i;
            addRenderableWidget(Button.builder(
                Component.literal(tabs[i]), b -> buildTab(idx))
                .pos(cx + PAD + i * (TAB_W + 2), cy + 22)
                .size(TAB_W, TAB_H).build());
        }

        // ── Action row ──
        int ay = cy + PANEL_H - 44;
        addRenderableWidget(Button.builder(
            Component.literal("Preview"), b -> onPreview())
            .pos(cx + PAD, ay).size(70, 18).build());
        addRenderableWidget(Button.builder(
            Component.literal("▶ Push to Server"), b -> onPush())
            .pos(cx + PAD + 74, ay).size(130, 18).build());
        addRenderableWidget(Button.builder(
            Component.literal("Done"), b -> onClose())
            .pos(cx + PAD + 208, ay).size(52, 18).build());

        // ── Tab content ──
        switch (tab) {
            case 0 -> buildBasic(cx, cy);
            case 1 -> buildDescription(cx, cy);
            case 2 -> buildAttributes(cx, cy);
            case 3 -> buildBlock(cx, cy);
        }
    }

    /** Save values from currently active tab widgets to persistent fields. */
    private void saveCurrent() {
        switch (currentTab) {
            case 0 -> {
                if (wId   != null) sId   = wId.getValue();
                if (wName != null) sName = wName.getValue();
                // Only update sUrl from the field if it's NOT a local file
                if (!sLocalFile && wUrl != null) sUrl = wUrl.getValue();
                if (wVer  != null) sVersion = wVer.getValue();
            }
            case 1 -> {
                for (int i = 0; i < 5; i++)
                    if (wLore[i] != null) sLore[i] = wLore[i].getValue();
            }
            case 2 -> {
                if (wStack   != null) sMaxStack = wStack.getValue();
                if (wFoodVal != null) sFoodVal  = wFoodVal.getValue();
                if (wSat     != null) sSat      = wSat.getValue();
                if (wEatSeconds != null) sEatSeconds = wEatSeconds.getValue();
            }
            case 3 -> {
                if (wBlockHardness != null) sBlockHardness = wBlockHardness.getValue();
                if (wBlockResist != null) sBlockResist = wBlockResist.getValue();
                if (wBlockLight != null) sBlockLight = wBlockLight.getValue();
            }
        }
    }

    // ── Tab content builders ───────────────────────────────────────────────────

    private void buildBasic(int cx, int cy) {
        int fx = cx + PAD + LBL_W + 4;
        int y  = cy + CONTENT_Y + 2;

        int idFieldW = FIELD_W - 24;
        wId   = field(fx, y,      idFieldW, sId,   "xcore:my_item");
        
        addRenderableWidget(Button.builder(
            Component.literal("▼"), b -> { isDropdownOpen = !isDropdownOpen; })
            .pos(fx + idFieldW + 4, y).size(20, ROW_H).build());

        wName = field(fx, y + 26, FIELD_W, sName, "My Cool Item");

        // Texture row: field + [Browse…] + optional [✕ Clear]
        int urlFieldW = sLocalFile ? FIELD_W - 62 : FIELD_W - 62;
        wUrl = field(fx, y + 52, urlFieldW, sLocalFile ? sLocalName : sUrl, "https://...");
        if (sLocalFile) wUrl.setEditable(false);

        addRenderableWidget(Button.builder(
            Component.literal("Browse…"), b -> openFilePicker())
            .pos(fx + urlFieldW + 4, y + 52).size(54, ROW_H).build());

        if (sLocalFile) {
            addRenderableWidget(Button.builder(
                Component.literal("✕"), b -> clearLocalFile())
                .pos(fx + urlFieldW + 62, y + 52).size(20, ROW_H).build());
        }

        wVer = field(fx, y + 78, FIELD_W, sVersion, "auto (server timestamp)");
    }

    private void buildDescription(int cx, int cy) {
        int fx = cx + PAD + 52; // shorter label "Line N:"
        int fw = FIELD_W + LBL_W - 48;
        int y  = cy + CONTENT_Y + 12;

        for (int i = 0; i < 5; i++) {
            wLore[i] = field(fx, y + i * 23, fw, sLore[i], "");
            wLore[i].setMaxLength(256);
        }
    }

    private void buildAttributes(int cx, int cy) {
        int fx = cx + PAD + LBL_W + 4;
        int y  = cy + CONTENT_Y + 2;

        // Max Stack
        wStack = field(fx, y, 48, sMaxStack, "64");
        wStack.setFilter(s -> s.matches("\\d{0,2}"));

        // Rarity buttons
        int ry = y + 28;
        for (int i = 0; i < 4; i++) {
            final int idx = i;
            wRarity[i] = addRenderableWidget(Button.builder(
                Component.literal(RARITY_NAMES[i]).withStyle(net.minecraft.network.chat.Style.EMPTY.withColor(RARITY_COLORS[i] & 0xFFFFFF)), b -> { sRarity = idx; })
                .pos(fx + i * 59, ry).size(55, 16).build());
        }

        // Is Food toggle
        int fy = y + 50;
        wFoodToggle = addRenderableWidget(Button.builder(
            Component.literal(sIsFood ? "☑ Is Food" : "☐ Is Food"), b -> {
                sIsFood = !sIsFood;
                b.setMessage(Component.literal(sIsFood ? "☑ Is Food" : "☐ Is Food"));
                applyFoodVisibility();
            }).pos(fx, fy).size(80, 16).build());
            
        wCanAlwaysEatToggle = addRenderableWidget(Button.builder(
            Component.literal(sCanAlwaysEat ? "☑ Always Edible" : "☐ Always Edible"), b -> {
                sCanAlwaysEat = !sCanAlwaysEat;
                b.setMessage(Component.literal(sCanAlwaysEat ? "☑ Always Edible" : "☐ Always Edible"));
            }).pos(fx + 84, fy).size(100, 16).build());

        // Food detail fields (label drawn in renderBackground)
        wFoodVal = field(fx + 14, fy + 24, 32, sFoodVal, "4");
        wFoodVal.setFilter(s -> s.matches("\\d{0,2}"));
        wSat = field(fx + 94, fy + 24, 32, sSat, "0.6");
        wSat.setFilter(s -> s.matches("\\d{0,1}(\\.\\d{0,2})?"));
        wEatSeconds = field(fx + 178, fy + 24, 32, sEatSeconds, "1.6");
        wEatSeconds.setFilter(s -> s.matches("\\d{0,2}(\\.\\d{0,2})?"));
        
        wIsDrinkToggle = addRenderableWidget(Button.builder(
            Component.literal(sIsDrink ? "☑ Is Drink" : "☐ Is Drink"), b -> {
                sIsDrink = !sIsDrink;
                b.setMessage(Component.literal(sIsDrink ? "☑ Is Drink" : "☐ Is Drink"));
            }).pos(fx, fy + 48).size(80, 16).build());
            
        wEditEffectsBtn = addRenderableWidget(Button.builder(
            Component.literal("Edit Effects..."), b -> {
                minecraft.setScreen(new cn.vanillaaa.xcore.gui.EffectEditorScreen(this, sEffects, newEffects -> {
                    sEffects = newEffects;
                }));
            }).pos(fx + 84, fy + 48).size(100, 16).build());

        applyFoodVisibility();
    }

    private void buildBlock(int cx, int cy) {
        int fx = cx + PAD + LBL_W + 4;
        int y  = cy + CONTENT_Y + 2;

        wBlockToggle = addRenderableWidget(Button.builder(
            Component.literal(sIsBlock ? "☑ Is Block" : "☐ Is Block"), b -> {
                sIsBlock = !sIsBlock;
                b.setMessage(Component.literal(sIsBlock ? "☑ Is Block" : "☐ Is Block"));
                applyBlockVisibility();
            }).pos(fx, y).size(94, 16).build());
            
        wBlockSolidToggle = addRenderableWidget(Button.builder(
            Component.literal(sBlockSolid ? "☑ Solid Collision" : "☐ Solid Collision"), b -> {
                sBlockSolid = !sBlockSolid;
                b.setMessage(Component.literal(sBlockSolid ? "☑ Solid Collision" : "☐ Solid Collision"));
            }).pos(fx + 98, y).size(100, 16).build());

        wBlockDustToggle = addRenderableWidget(Button.builder(
            Component.literal(sBlockDust ? "☑ Colored Dust Particles" : "☐ Colored Dust Particles"), b -> {
                sBlockDust = !sBlockDust;
                b.setMessage(Component.literal(sBlockDust ? "☑ Colored Dust Particles" : "☐ Colored Dust Particles"));
            }).pos(fx + 202, y).size(130, 16).build());

        int hy = y + 26;
        wBlockHardness = field(fx, hy, 48, sBlockHardness, "1.5");
        wBlockHardness.setFilter(s -> s.matches("\\d{0,3}(\\.\\d{0,2})?"));
        
        wBlockResist = field(fx + 100, hy, 48, sBlockResist, "6.0");
        wBlockResist.setFilter(s -> s.matches("\\d{0,4}(\\.\\d{0,2})?"));

        int ly = y + 52;
        wBlockLight = field(fx, ly, 48, sBlockLight, "0");
        wBlockLight.setFilter(s -> s.matches("\\d{0,2}"));
        
        int sy = y + 78;
        for (int i = 0; i < 4; i++) {
            final int idx = i;
            wBlockSoundBtn[i] = addRenderableWidget(Button.builder(
                Component.literal(SOUND_NAMES[i]), b -> { sBlockSound = idx; })
                .pos(fx + i * 56, sy).size(52, 16).build());
        }
        
        applyBlockVisibility();
    }

    private void applyFoodVisibility() {
        if (wFoodVal != null) wFoodVal.visible = sIsFood;
        if (wSat     != null) wSat.visible     = sIsFood;
        if (wEatSeconds != null) wEatSeconds.visible = sIsFood;
        if (wCanAlwaysEatToggle != null) wCanAlwaysEatToggle.visible = sIsFood;
        if (wIsDrinkToggle != null) wIsDrinkToggle.visible = sIsFood;
        if (wEditEffectsBtn != null) wEditEffectsBtn.visible = sIsFood || sIsBlock;
    }
    
    private void applyBlockVisibility() {
        if (wBlockSolidToggle != null) wBlockSolidToggle.visible = sIsBlock;
        if (wBlockDustToggle != null) wBlockDustToggle.visible = sIsBlock;
        if (wBlockHardness != null) wBlockHardness.visible = sIsBlock;
        if (wBlockResist != null) wBlockResist.visible = sIsBlock;
        if (wBlockLight != null) wBlockLight.visible = sIsBlock;
        for (Button btn : wBlockSoundBtn) if (btn != null) btn.visible = sIsBlock;
    }

    // ── Action handlers ────────────────────────────────────────────────────────

    private void onPreview() {
        String url = resolveUrl();
        if (url.isBlank()) { status("§c Texture URL or file required.", 0xFF5555); return; }
        status("§e Downloading preview…", 0xFFAA00);
        TextureDownloadService.INSTANCE.request(PREVIEW_ID, url)
            .thenAccept(loc -> status("§a Preview ready!", 0x55FF55))
            .exceptionally(e -> { status("§c " + shortErr(e), 0xFF5555); return null; });
    }

    private void onPush() {
        saveCurrent();
        String id   = sId.strip();
        String name = sName.strip();
        String url  = resolveUrl();
        // 强制清空版本号让服务器每次更新时间戳，确保客户端能覆写
        String ver  = ""; 

        if (id.isBlank())  { status("§c Asset ID is required.", 0xFF5555); return; }
        if (!id.matches("[a-z0-9_.-]+:[a-z0-9_.-]+")) {
            status("§c Invalid Asset ID format. Must be namespace:name", 0xFF5555);
            return;
        }
        if (url.isBlank()) { status("§c Texture URL or file is required.", 0xFF5555); return; }

        // Build meta
        ItemMetaJson meta = ItemMetaJson.defaults();
        meta.setLore(Arrays.stream(sLore)
            .filter(s -> !s.isBlank()).collect(Collectors.toList()));
        try { meta.setMaxStack(Integer.parseInt(sMaxStack.isBlank() ? "64" : sMaxStack)); }
        catch (NumberFormatException ignored) {}
        meta.setRarity(RARITY_NAMES[sRarity]);
        meta.setBlock(sIsBlock);
        meta.setFood(sIsFood);
        if (sIsFood) {
            try { meta.setFoodValue(Integer.parseInt(sFoodVal)); } catch (NumberFormatException ignored) {}
            try { meta.setSaturation(Float.parseFloat(sSat));    } catch (NumberFormatException ignored) {}
            try { meta.setEatSeconds(Float.parseFloat(sEatSeconds)); } catch (NumberFormatException ignored) {}
            meta.setCanAlwaysEat(sCanAlwaysEat);
            meta.setDrink(sIsDrink);
        }
        meta.setEffects(sEffects);
        
        if (sIsBlock) {
            try { meta.setBlockHardness(Float.parseFloat(sBlockHardness)); } catch (Exception ignored) {}
            try { meta.setBlockResistance(Float.parseFloat(sBlockResist)); } catch (Exception ignored) {}
            try { meta.setBlockLight(Integer.parseInt(sBlockLight)); } catch (Exception ignored) {}
            meta.setBlockSound(SOUND_NAMES[sBlockSound]);
            meta.setBlockSolid(sBlockSolid);
            meta.setBlockDust(sBlockDust);
        }

        PacketDistributor.sendToServer(
            new C2SAssetPushPacket(id, name, url, ver, meta.toJson()));
        status("§e Packet sent: §f" + id + " §e— waiting for server…", 0xFFFF55);
    }

    private void openFilePicker() {
        try (org.lwjgl.system.MemoryStack stack = org.lwjgl.system.MemoryStack.stackPush()) {
            org.lwjgl.PointerBuffer filters = stack.mallocPointer(1);
            filters.put(stack.UTF8("*.png")).flip();
            String path = org.lwjgl.util.tinyfd.TinyFileDialogs.tinyfd_openFileDialog(
                "Select PNG Texture", null, filters, "PNG Files", false);
            if (path != null) {
                minecraft.setScreen(new cn.vanillaaa.xcore.gui.ImageCropScreen(path, base64 -> {
                    sUrl = base64;
                    sLocalFile = true;
                    sLocalName = java.nio.file.Paths.get(path).getFileName().toString();
                    if (wUrl != null) {
                        wUrl.setValue(sLocalName);
                        wUrl.setEditable(false);
                    }
                    int kb = base64.length() * 3 / 4 / 1024;
                    status("§a Cropped §f" + sLocalName + " §7(" + kb + " KB) §a?click Preview to verify", 0x55FF55);
                    if (currentTab == 0) buildTab(0);
                    minecraft.setScreen(this);
                }, () -> {
                    minecraft.setScreen(this);
                }));
            }
        }
    }

    private void selectAssetId(String newId) {
        isDropdownOpen = false;
        sId = newId;
        if (wId != null) wId.setValue(sId);
        
        if (sId.isBlank()) {
            sName = "";
            sUrl = "";
            sLocalFile = false;
            sLocalName = "";
            sVersion = "";
            for (int i = 0; i < 5; i++) sLore[i] = "";
            sMaxStack = "64";
            sRarity = 0;
            sIsFood = false;
            sFoodVal = "4";
            sSat = "0.6";
            sEatSeconds = "1.6";
            sCanAlwaysEat = false;
            sIsDrink = false;
            sEffects = new java.util.ArrayList<>();
            
            sIsBlock = false;
            sBlockHardness = "1.5";
            sBlockResist = "6.0";
            sBlockLight = "0";
            sBlockSound = 0;
            sBlockSolid = true;
            sBlockDust = false;

            if (wName != null) wName.setValue("");
            if (wUrl != null) { wUrl.setValue(""); wUrl.setEditable(true); }
            if (wVer != null) wVer.setValue("");
            for (int i = 0; i < 5; i++) if (wLore[i] != null) wLore[i].setValue("");
            if (wStack != null) wStack.setValue("64");
            if (wFoodVal != null) wFoodVal.setValue("4");
            if (wSat != null) wSat.setValue("0.6");
            if (wEatSeconds != null) wEatSeconds.setValue("1.6");
            
            if (wBlockHardness != null) wBlockHardness.setValue("1.5");
            if (wBlockResist != null) wBlockResist.setValue("6.0");
            if (wBlockLight != null) wBlockLight.setValue("0");
            
            if (wBlockToggle != null) wBlockToggle.setMessage(net.minecraft.network.chat.Component.literal("☐ Is Block"));
            if (wBlockSolidToggle != null) wBlockSolidToggle.setMessage(net.minecraft.network.chat.Component.literal("☑ Solid Collision"));
            if (wFoodToggle != null) wFoodToggle.setMessage(net.minecraft.network.chat.Component.literal("☐ Is Food"));
            if (wCanAlwaysEatToggle != null) wCanAlwaysEatToggle.setMessage(net.minecraft.network.chat.Component.literal("☐ Always Edible"));
            if (wIsDrinkToggle != null) wIsDrinkToggle.setMessage(net.minecraft.network.chat.Component.literal("☐ Is Drink"));
            applyFoodVisibility();
            applyBlockVisibility();

            status("§e Cleared all fields for new asset.", 0xFFFF55);
            return;
        }

        // Auto-fill other fields if present
        cn.vanillaaa.xcore.core.CloudAssetDescriptor desc = cn.vanillaaa.xcore.core.AssetRegistry.INSTANCE.get(sId);
        if (desc != null) {
            sName = desc.displayName();
            sUrl = desc.textureUrl();
            sLocalFile = false; // reset local file status
            sLocalName = "";
            sVersion = "";
            
            ItemMetaJson meta = ItemMetaJson.fromJson(desc.metaJson());
            java.util.List<String> lore = meta.getLore();
            for (int i = 0; i < 5; i++) {
                sLore[i] = i < lore.size() ? lore.get(i) : "";
            }
            sMaxStack = String.valueOf(meta.getMaxStack());
            
            sRarity = 0;
            for (int i = 0; i < RARITY_NAMES.length; i++) {
                if (RARITY_NAMES[i].equals(meta.getRarity())) { sRarity = i; break; }
            }
            sIsFood = meta.isFood();
            sFoodVal = String.valueOf(meta.getFoodValue());
            sSat = String.valueOf(meta.getSaturation());
            sEatSeconds = String.valueOf(meta.getEatSeconds());
            sCanAlwaysEat = meta.isCanAlwaysEat();
            sIsDrink = meta.isDrink();
            sEffects = new java.util.ArrayList<>(meta.getEffects());
            
            sIsBlock = meta.isBlock();
            sBlockHardness = String.valueOf(meta.getBlockHardness());
            sBlockResist = String.valueOf(meta.getBlockResistance());
            sBlockLight = String.valueOf(meta.getBlockLight());
            sBlockSolid = meta.isBlockSolid();
            sBlockDust = meta.isBlockDust();
            
            sBlockSound = 0;
            for (int i = 0; i < SOUND_NAMES.length; i++) {
                if (SOUND_NAMES[i].equals(meta.getBlockSound())) { sBlockSound = i; break; }
            }

            // Update visible widgets
            if (wName != null) wName.setValue(sName);
            if (wUrl != null) { wUrl.setValue(sUrl); wUrl.setEditable(true); }
            if (wVer != null) wVer.setValue(sVersion);
            for (int i = 0; i < 5; i++) if (wLore[i] != null) wLore[i].setValue(sLore[i]);
            if (wStack != null) wStack.setValue(sMaxStack);
            if (wFoodVal != null) wFoodVal.setValue(sFoodVal);
            if (wSat != null) wSat.setValue(sSat);
            if (wEatSeconds != null) wEatSeconds.setValue(sEatSeconds);
            
            if (wBlockHardness != null) wBlockHardness.setValue(sBlockHardness);
            if (wBlockResist != null) wBlockResist.setValue(sBlockResist);
            if (wBlockLight != null) wBlockLight.setValue(sBlockLight);
            
            if (wBlockToggle != null) wBlockToggle.setMessage(net.minecraft.network.chat.Component.literal(sIsBlock ? "☑ Is Block" : "☐ Is Block"));
            if (wBlockSolidToggle != null) wBlockSolidToggle.setMessage(net.minecraft.network.chat.Component.literal(sBlockSolid ? "☑ Solid Collision" : "☐ Solid Collision"));
            if (wBlockDustToggle != null) wBlockDustToggle.setMessage(net.minecraft.network.chat.Component.literal(sBlockDust ? "☑ Colored Dust Particles" : "☐ Colored Dust Particles"));
            if (wFoodToggle != null) wFoodToggle.setMessage(net.minecraft.network.chat.Component.literal(sIsFood ? "☑ Is Food" : "☐ Is Food"));
            if (wCanAlwaysEatToggle != null) wCanAlwaysEatToggle.setMessage(net.minecraft.network.chat.Component.literal(sCanAlwaysEat ? "☑ Always Edible" : "☐ Always Edible"));
            if (wIsDrinkToggle != null) wIsDrinkToggle.setMessage(net.minecraft.network.chat.Component.literal(sIsDrink ? "☑ Is Drink" : "☐ Is Drink"));
            applyFoodVisibility();
            applyBlockVisibility();

            status("§a Loaded metadata for " + sId, 0x55FF55);
        }
    }


    private void onFileSelected(String path) {
        try {
            byte[] bytes = Files.readAllBytes(Path.of(path));
            if (bytes.length < 4 || bytes[0] != (byte)0x89 || bytes[1] != 'P') {
                status("§c Not a valid PNG file.", 0xFF5555); return;
            }
            int kb = bytes.length / 1024;
            if (kb > 4096) { status("§c File too large (>4 MB). Use a smaller texture.", 0xFF5555); return; }

            sUrl       = "data:image/png;base64," + Base64.getEncoder().encodeToString(bytes);
            sLocalFile = true;
            sLocalName = Paths.get(path).getFileName().toString();

            // Rebuild Basic tab to reflect state (now shows filename read-only)
            if (currentTab == 0) buildTab(0);
            status("§a Loaded §f" + sLocalName + " §7(" + kb + " KB) §a— click Preview to verify", 0x55FF55);
        } catch (Exception e) {
            status("§c Failed to read file: " + shortErr(e), 0xFF5555);
        }
    }

    private void clearLocalFile() {
        sLocalFile = false; sLocalName = ""; sUrl = "";
        buildTab(0);
        status("§7 Local file cleared.", 0x888888);
    }

    /** Returns the actual URL/dataURI to use, reading from field or cached sUrl. */
    private String resolveUrl() {
        if (sLocalFile) return sUrl;
        if (currentTab == 0 && wUrl != null) return wUrl.getValue().strip();
        return sUrl.strip();
    }

    // ── Rendering ─────────────────────────────────────────────────────────────

    @Override
    public void renderBackground(GuiGraphics g, int mx, int my, float pt) {
        super.renderBackground(g, mx, my, pt);

        int cx = cx(), cy = cy();

        // ── Panel shell ──
        g.fill(cx, cy, cx + PANEL_W, cy + PANEL_H, 0xD0101018);

        // ── Title bar ──
        g.fill(cx, cy, cx + PANEL_W, cy + 22, 0xFF14142A);
        drawGradientH(g, cx, cy, PANEL_W, 22, 0xFF1A1A3A, 0xFF0E0E22);
        g.drawCenteredString(font, "§b✦ §fxCore Asset Editor §b✦", cx + PANEL_W / 2, cy + 7, 0xFFFFFF);

        // ── Tab strip ──
        g.fill(cx, cy + 22, cx + PANEL_W, cy + 40, 0xFF0F0F1C);
        for (int i = 0; i < 4; i++) {
            int tx = cx + PAD + i * (TAB_W + 2);
            boolean active = (i == currentTab);
            // Active tab: blue tint; inactive: dark
            g.fill(tx - 1, cy + 21, tx + TAB_W + 1, cy + 40,
                active ? 0xFF1A2880 : 0xFF111122);
            if (active) {
                // Bottom accent line for active tab
                g.fill(tx, cy + 38, tx + TAB_W, cy + 40, 0xFF4488FF);
            }
        }

        // ── Content separator ──
        g.fill(cx + PAD, cy + 41, cx + PANEL_W - PAD, cy + 42, 0x664488FF);

        // ── Tab labels & field labels ──
        switch (currentTab) {
            case 0 -> drawBasicLabels(g, cx, cy);
            case 1 -> drawDescriptionLabels(g, cx, cy);
            case 2 -> drawAttributeLabels(g, cx, cy);
            case 3 -> drawBlockLabels(g, cx, cy);
        }

        // ── Preview area ──
        drawPreviewFrame(g, cx, cy);

        // ── Button row separator ──
        int sep = cy + PANEL_H - 50;
        g.fill(cx + PAD, sep, cx + PANEL_W - PAD, sep + 1, 0x33FFFFFF);
    }

    @Override
    public void render(GuiGraphics g, int mx, int my, float pt) {
        super.render(g, mx, my, pt); // → renderBackground + all widgets

        int cx = cx(), cy = cy();

        // Preview texture on top of widgets
        drawPreviewTexture(g, cx, cy);

        // Status bar on top of widgets
        int sy = cy + PANEL_H - 22;
        g.fill(cx + PAD - 2, sy - 3, cx + PANEL_W - PAD, sy + 11, 0x88000000);
        g.drawString(font, statusText, cx + PAD, sy, statusColor, false);
        
        if (isDropdownOpen && currentTab == 0 && wId != null) {
            drawDropdown(g, mx, my);
        }
    }

    private java.util.List<String> getDropdownItems() {
        java.util.List<String> keys = cn.vanillaaa.xcore.core.AssetRegistry.INSTANCE.snapshot().stream()
                .map(cn.vanillaaa.xcore.core.CloudAssetDescriptor::assetId)
                .collect(java.util.stream.Collectors.toList());
        keys.sort(String::compareTo);
        keys.add(0, ""); // empty data option
        return keys;
    }

    private void drawDropdown(GuiGraphics g, int mx, int my) {
        int dropX = wId.getX();
        int dropY = wId.getY() + wId.getHeight();
        int dropW = wId.getWidth() + 24; // span to button
        java.util.List<String> items = getDropdownItems();
        int itemH = 14;
        int dropH = items.size() * itemH;

        // Ensure dropdown doesn't render off-screen if too many items (simple cutoff)
        if (dropH > 140) dropH = 140;
        int visibleCount = dropH / itemH;

        g.pose().pushPose();
        g.pose().translate(0, 0, 300); // bring to front
        g.fill(dropX, dropY, dropX + dropW, dropY + dropH, 0xEE000000);
        g.renderOutline(dropX, dropY, dropW, dropH, 0xFF555555);

        for (int i = 0; i < visibleCount; i++) {
            String item = items.get(i);
            int iy = dropY + i * itemH;
            boolean hover = mx >= dropX && mx <= dropX + dropW && my >= iy && my < iy + itemH;
            if (hover) {
                g.fill(dropX + 1, iy, dropX + dropW - 1, iy + itemH, 0x55FFFFFF);
            }
            g.drawString(font, item.isEmpty() ? "§8< New Asset / Empty >" : item, dropX + 4, iy + 3, 0xFFFFFF, false);
        }
        g.pose().popPose();
    }

    @Override
    public boolean mouseClicked(double mx, double my, int button) {
        if (isDropdownOpen && currentTab == 0 && wId != null && button == 0) {
            int dropX = wId.getX();
            int dropY = wId.getY() + wId.getHeight();
            int dropW = wId.getWidth() + 24;
            java.util.List<String> items = getDropdownItems();
            int itemH = 14;
            int maxVisible = 140 / itemH;
            int limit = Math.min(items.size(), maxVisible);
            int dropH = limit * itemH;

            if (mx >= dropX && mx <= dropX + dropW && my >= dropY && my < dropY + dropH) {
                int idx = (int) (my - dropY) / itemH;
                if (idx >= 0 && idx < items.size()) {
                    selectAssetId(items.get(idx));
                    return true; // consumed click
                }
            } else {
                isDropdownOpen = false; // close when clicking outside
            }
        }
        return super.mouseClicked(mx, my, button);
    }

    // ── Label drawers ──────────────────────────────────────────────────────────

    private void drawBasicLabels(GuiGraphics g, int cx, int cy) {
        int lx = cx + PAD, y = cy + CONTENT_Y + 2;
        lbl(g, "Asset ID:", lx, y);
        lbl(g, "Display Name:", lx, y + 26);
        lbl(g, "Texture:", lx, y + 52);
        lbl(g, "Version:", lx, y + 78);
    }

    private void drawDescriptionLabels(GuiGraphics g, int cx, int cy) {
        int lx = cx + PAD, y = cy + CONTENT_Y + 12;
        g.drawString(font, "§7Lore  §8(§6§o&color code§8 or §6§o§hex code §8supported)",
            lx, cy + CONTENT_Y - 2, 0xCCCCCC, false);
        for (int i = 0; i < 5; i++)
            lbl(g, "Line " + (i + 1) + ":", lx, y + i * 23);
    }

    private void drawAttributeLabels(GuiGraphics g, int cx, int cy) {
        int lx = cx + PAD, fx = lx + LBL_W + 4;
        int y  = cy + CONTENT_Y + 2;

        lbl(g, "Max Stack:", lx, y);
        g.drawString(font, "§81 – 64", fx + 52, y + 5, 0x666688, false);

        lbl(g, "Rarity:", lx, y + 28);
        // Rarity highlight + color strip
        int ry = y + 28;
        for (int i = 0; i < 4; i++) {
            int bx = fx + i * 59;
            if (i == sRarity) g.fill(bx - 2, ry - 1, bx + 57, ry + 17, 0xFF2244AA);
            // Colored strip below each button
            g.fill(bx, ry + 16, bx + 55, ry + 18, RARITY_COLORS[i] | 0xFF000000);
        }

        lbl(g, "Food:", lx, y + 56);
        if (sIsFood) {
            g.drawString(font, "§7Hunger:",     fx + 2,   y + 86, 0xBBBBBB, false);
            g.drawString(font, "§7Sat.:",       fx + 94 - 24, y + 86, 0xBBBBBB, false);
            g.drawString(font, "§7Sec.:",       fx + 178 - 24, y + 86, 0xBBBBBB, false);
        }
    }

    private void drawBlockLabels(GuiGraphics g, int cx, int cy) {
        if (!sIsBlock) return;
        int lx = cx + PAD, fx = lx + LBL_W + 4;
        int y  = cy + CONTENT_Y + 2;
        
        lbl(g, "Hardness:", lx, y + 26);
        lbl(g, "Resistance:", lx + 116, y + 26);
        
        lbl(g, "Luminance:", lx, y + 52);
        
        lbl(g, "Sound:", lx, y + 78);
        int sy = y + 78;
        for (int i = 0; i < 4; i++) {
            int bx = fx + i * 56;
            if (i == sBlockSound) g.fill(bx - 2, sy - 1, bx + 54, sy + 17, 0xFF4488AA);
        }
    }

    private void drawPreviewFrame(GuiGraphics g, int cx, int cy) {
        int px = cx + PANEL_W - PREV_SIZE - PAD;
        int py = cy + 26;
        // Outer glow
        g.fill(px - 3, py - 3, px + PREV_SIZE + 3, py + PREV_SIZE + 3, 0xFF2233AA);
        // Checker BG (4×4 tiles of 20px)
        for (int i = 0; i < 4; i++) for (int j = 0; j < 4; j++)
            g.fill(px + i * 20, py + j * 20,
                   px + i * 20 + 20, py + j * 20 + 20,
                   (i + j) % 2 == 0 ? 0xFF1A1A2A : 0xFF222234);
        g.drawCenteredString(font, "§8Preview", px + PREV_SIZE / 2, py + PREV_SIZE + 4, 0x666688);
    }

    private void drawPreviewTexture(GuiGraphics g, int cx, int cy) {
        int px = cx + PANEL_W - PREV_SIZE - PAD;
        int py = cy + 26;
        Optional<ResourceLocation> loc = DynamicTextureCache.INSTANCE.getLocation(PREVIEW_ID);
        if (loc.isPresent()) {
            g.blit(loc.get(), px, py, 0, 0, PREV_SIZE, PREV_SIZE, PREV_SIZE, PREV_SIZE);
        } else {
            g.drawCenteredString(font, "§7No Preview",
                px + PREV_SIZE / 2, py + PREV_SIZE / 2 - 4, 0x555577);
        }
    }

    // ── Utilities ──────────────────────────────────────────────────────────────

    private EditBox field(int x, int y, int w, String value, String hint) {
        EditBox box = new EditBox(font, x, y, w, ROW_H, Component.empty());
        box.setMaxLength(8192);
        box.setValue(value);
        if (!hint.isBlank())
            box.setHint(Component.literal(hint).withStyle(s -> s.withColor(0x555555)));
        return addRenderableWidget(box);
    }

    private void lbl(GuiGraphics g, String text, int x, int y) {
        g.drawString(font, "§7" + text, x, y + 5, 0xBBBBBB, false);
    }

    /** Horizontal gradient helper. */
    private void drawGradientH(GuiGraphics g, int x, int y, int w, int h, int colorL, int colorR) {
        g.fillGradient(x, y, x + w, y + h, colorL, colorR);
    }

    private void status(String text, int color) {
        this.statusText  = text;
        this.statusColor = color;
    }

    private String shortErr(Throwable e) {
        String m = e.getMessage();
        if (m == null) m = e.getClass().getSimpleName();
        return m.length() > 70 ? m.substring(0, 67) + "…" : m;
    }

    private int cx() { return (width  - PANEL_W) / 2; }
    private int cy() { return (height - PANEL_H) / 2; }

    @Override
    public boolean isPauseScreen() { return false; }

    @Override
    public boolean keyPressed(int key, int scan, int mods) {
        if (cn.vanillaaa.xcore.client.XCoreKeyMappings.OPEN_ADMIN_GUI.matches(key, scan)) {
            onClose(); return true;
        }
        return super.keyPressed(key, scan, mods);
    }
}
