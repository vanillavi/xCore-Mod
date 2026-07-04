package cn.vanillaaa.xcore.render;

import cn.vanillaaa.xcore.block.DynamicBlockEntity;
import cn.vanillaaa.xcore.texture.DynamicTextureCache;
import net.minecraft.client.renderer.block.model.BakedQuad;
import net.minecraft.client.renderer.block.model.ItemOverrides;
import net.minecraft.client.renderer.block.model.ItemTransforms;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.core.Direction;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.client.model.data.ModelData;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;

/**
 * 专门用于在世界中渲染的 Dynamic Block Model。
 * 通过提取 ModelData 中来自 BlockEntity 的 assetId，从缓存中返回正确的 6 个面的 Quads。
 */
public class DynamicBlockModel implements BakedModel {

    private final BakedModel originalBlockModel;

    public DynamicBlockModel(BakedModel originalBlockModel) {
        this.originalBlockModel = originalBlockModel;
    }

    @Override
    public @NotNull List<BakedQuad> getQuads(@Nullable BlockState state, @Nullable Direction side, @NotNull RandomSource rand, @NotNull ModelData data, @Nullable net.minecraft.client.renderer.RenderType renderType) {
        String assetId = data.get(DynamicBlockEntity.ASSET_ID_PROPERTY);

        if (assetId != null && !assetId.isEmpty()) {
            if (side == null) {
                return List.of(); // 面剔除：不返回无方向的面
            }
            List<BakedQuad> cachedQuads = DynamicTextureCache.INSTANCE.getBlockQuads(assetId, side);
            if (cachedQuads != null && !cachedQuads.isEmpty()) {
                return cachedQuads;
            }
        }
        
        // Fallback to error texture (barrier / original model)
        return originalBlockModel.getQuads(state, side, rand, data, renderType);
    }

    @Override
    public @NotNull List<BakedQuad> getQuads(@Nullable BlockState state, @Nullable Direction side, @NotNull RandomSource rand) {
        return originalBlockModel.getQuads(state, side, rand);
    }

    @Override
    public boolean useAmbientOcclusion() {
        return true; // 启用环境光遮蔽，呈现原版方块阴影
    }

    @Override
    public boolean isGui3d() {
        return originalBlockModel.isGui3d();
    }

    @Override
    public boolean usesBlockLight() {
        return originalBlockModel.usesBlockLight();
    }

    @Override
    public boolean isCustomRenderer() {
        return false;
    }

    @Override
    public @NotNull TextureAtlasSprite getParticleIcon() {
        return originalBlockModel.getParticleIcon();
    }

    @Override
    public @NotNull ItemTransforms getTransforms() {
        return originalBlockModel.getTransforms();
    }

    @Override
    public @NotNull ItemOverrides getOverrides() {
        return originalBlockModel.getOverrides();
    }
}
