package cn.vanillaaa.xcore.core;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonParseException;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * 物品元数据 POJO，序列化存储在 {@link CloudAssetDescriptor#metaJson()} 字段中。
 *
 * <p>使用 Gson 做 JSON 序列化，字段名即 JSON key。
 * 所有字段均有合理的默认值；反序列化后调用 {@link #fixDefaults()} 修正 null / 越界值。
 *
 * <h3>字段说明</h3>
 * <ul>
 *   <li>{@code lore} — 物品描述行列表，支持 Minecraft §color 格式码</li>
 *   <li>{@code maxStack} — 最大堆叠数量（1–64）</li>
 *   <li>{@code rarity} — 稀有度：COMMON / UNCOMMON / RARE / EPIC</li>
 *   <li>{@code isFood} — 是否可食用</li>
 *   <li>{@code foodValue} — 食用后回复的饥饿格数（半格×2）</li>
 *   <li>{@code saturation} — 饱和度系数（0.0–3.6）</li>
 *   <li>{@code effects} — 物品附带的动态效果列表</li>
 * </ul>
 */
public final class ItemMetaJson {

    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();

    // ── Fields ────────────────────────────────────────────────────────────────

    // Suppress Gson "final field" warning — Gson uses unsafe field injection
    @SuppressWarnings("FieldMayBeFinal")
    private List<String> lore       = new ArrayList<>();
    private int          maxStack   = 64;
    private String       rarity     = "COMMON";
    private boolean      isBlock    = false;
    private boolean      isBlockDust = false;
    // ── Food Attributes ──
    private boolean isFood = false;
    private int foodValue = 4;
    private float saturation = 0.6f;
    private float eatSeconds = 1.6f; // Default vanilla eating time (32 ticks)
    private boolean canAlwaysEat = false;
    private boolean isDrink = false;

    // Block Specific Properties
    private float        blockHardness   = 1.5f;
    private float        blockResistance = 6.0f;
    private int          blockLight      = 0;
    private String       blockSound      = "STONE"; // STONE, WOOD, METAL, GLASS, etc.
    private boolean      blockSolid      = true;

    // Effects
    private List<DynamicEffect> effects = new ArrayList<>();

    // Private constructor — use factory methods
    private ItemMetaJson() {}

    // ── Factory ───────────────────────────────────────────────────────────────

    /** 返回一个所有字段均为默认值的实例。 */
    public static ItemMetaJson defaults() {
        return new ItemMetaJson();
    }

    /**
     * 从 JSON 字符串反序列化。
     *
     * <p>若字符串为空、为 {@code "{}"} 或解析失败，返回 {@link #defaults()}。
     *
     * @param json JSON 字符串
     * @return 解析并修正后的 ItemMetaJson 实例
     */
    public static ItemMetaJson fromJson(String json) {
        if (json == null || json.isBlank() || "{}".equals(json.strip())) {
            return defaults();
        }
        try {
            ItemMetaJson meta = GSON.fromJson(json, ItemMetaJson.class);
            if (meta == null) return defaults();
            meta.fixDefaults();
            return meta;
        } catch (JsonParseException e) {
            return defaults();
        }
    }

    /** 序列化为 JSON 字符串。 */
    public String toJson() {
        return GSON.toJson(this);
    }

    /**
     * 修正反序列化后可能为 null 或越界的字段（Gson unsafe 注入不会调用构造器）。
     */
    private void fixDefaults() {
        if (lore == null)    lore = new ArrayList<>();
        if (effects == null) effects = new ArrayList<>();
        if (maxStack  < 1)  maxStack  = 1;
        if (maxStack  > 64) maxStack  = 64;
        if (rarity == null || rarity.isBlank()) rarity = "COMMON";
        if (foodValue < 0)  foodValue = 0;
        if (saturation < 0) saturation = 0f;
    }

    // ── Getters / Setters ─────────────────────────────────────────────────────

    public List<String> getLore() {
        return lore == null ? Collections.emptyList() : Collections.unmodifiableList(lore);
    }

    public void setLore(List<String> lore) {
        this.lore = lore == null ? new ArrayList<>() : new ArrayList<>(lore);
    }

    public int getMaxStack() { return Math.max(1, Math.min(64, maxStack)); }
    public void setMaxStack(int v) { this.maxStack = Math.max(1, Math.min(64, v)); }

    public String getRarity() { return rarity == null ? "COMMON" : rarity; }
    public void setRarity(String r) { this.rarity = r; }

    public float getBlockHardness() { return blockHardness; }
    public void setBlockHardness(float blockHardness) { this.blockHardness = blockHardness; }
    
    public float getBlockResistance() { return blockResistance; }
    public void setBlockResistance(float blockResistance) { this.blockResistance = blockResistance; }
    
    public int getBlockLight() { return blockLight; }
    public void setBlockLight(int blockLight) { this.blockLight = blockLight; }
    
    public String getBlockSound() { return blockSound == null ? "STONE" : blockSound; }
    public void setBlockSound(String blockSound) { this.blockSound = blockSound; }
    
    public boolean isBlock() { return isBlock; }
    public void setBlock(boolean isBlock) { this.isBlock = isBlock; }

    public boolean isBlockDust() { return isBlockDust; }
    public void setBlockDust(boolean isBlockDust) { this.isBlockDust = isBlockDust; }
    
    public boolean isBlockSolid() { return blockSolid; }
    public void setBlockSolid(boolean blockSolid) { this.blockSolid = blockSolid; }

    public boolean isFood() { return isFood; }
    public void setFood(boolean b) { this.isFood = b; }

    public int getFoodValue() { return foodValue; }
    public void setFoodValue(int v) { this.foodValue = Math.max(0, Math.min(20, v)); }

    public float getSaturation() { return saturation; }
    public void setSaturation(float v) { this.saturation = Math.max(0, Math.min(4f, v)); }
    
    public float getEatSeconds() { return eatSeconds; }
    public void setEatSeconds(float s) { this.eatSeconds = Math.max(0f, Math.min(60f, s)); }
    
    public boolean isCanAlwaysEat() { return canAlwaysEat; }
    public void setCanAlwaysEat(boolean b) { this.canAlwaysEat = b; }
    
    public boolean isDrink() { return isDrink; }
    public void setDrink(boolean b) { this.isDrink = b; }
    
    public List<DynamicEffect> getEffects() { return effects == null ? Collections.emptyList() : effects; }
    public void setEffects(List<DynamicEffect> effects) { this.effects = effects == null ? new ArrayList<>() : new ArrayList<>(effects); }
}
