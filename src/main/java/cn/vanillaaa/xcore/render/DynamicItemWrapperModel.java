package cn.vanillaaa.xcore.render;

import cn.vanillaaa.xcore.item.component.CloudAssetComponent;
import cn.vanillaaa.xcore.item.component.XCoreDataComponents;
import cn.vanillaaa.xcore.texture.DynamicTextureCache;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.block.model.BakedQuad;
import net.minecraft.client.renderer.block.model.ItemOverrides;
import net.minecraft.client.renderer.block.model.ItemTransforms;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.core.Direction;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.state.BlockState;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.List;

/**
 * 包装原始 xcore:dynamic_item 的 BakedModel。
 * 主要利用 ItemOverrides 拦截基于 ItemStack 的渲染，
 * 动态根据 isBlock 属性切换底层模型，以此将正确的 ItemTransforms（如大小、手持旋转）提供给 ItemRenderer。
 * 注意：实际渲染的 Quads 已经由 MixinItemRenderer 完全接管。
 */
public class DynamicItemWrapperModel implements BakedModel {

    private final BakedModel originalItemModel;
    private final BakedModel originalBlockModel;
    private final DynamicItemOverrides overrides;

    public DynamicItemWrapperModel(BakedModel originalItemModel, BakedModel originalBlockModel) {
        this.originalItemModel = originalItemModel;
        this.originalBlockModel = originalBlockModel;
        this.overrides = new DynamicItemOverrides();
    }

    @Override
    public @NotNull List<BakedQuad> getQuads(@Nullable BlockState state, @Nullable Direction side, @NotNull RandomSource rand) {
        return originalItemModel.getQuads(state, side, rand);
    }

    @Override
    public boolean useAmbientOcclusion() {
        return originalItemModel.useAmbientOcclusion();
    }

    @Override
    public boolean isGui3d() {
        return originalItemModel.isGui3d();
    }

    @Override
    public boolean usesBlockLight() {
        return originalItemModel.usesBlockLight();
    }

    @Override
    public boolean isCustomRenderer() {
        return false;
    }

    @Override
    public @NotNull TextureAtlasSprite getParticleIcon() {
        return originalItemModel.getParticleIcon();
    }

    @Override
    public @NotNull ItemTransforms getTransforms() {
        return originalItemModel.getTransforms();
    }

    @Override
    public @NotNull ItemOverrides getOverrides() {
        return overrides;
    }

    private class DynamicItemOverrides extends ItemOverrides {
        @Override
        public @Nullable BakedModel resolve(@NotNull BakedModel model, @NotNull ItemStack stack, @Nullable ClientLevel level, @Nullable LivingEntity entity, int seed) {
            CloudAssetComponent comp = stack.get(XCoreDataComponents.CLOUD_ASSET);
            if (comp == null || !DynamicTextureCache.INSTANCE.isLoaded(comp.assetId())) {
                return originalItemModel;
            }

            boolean isBlock = DynamicTextureCache.INSTANCE.isBlock(comp.assetId());
            
            // 核心原版化逻辑：如果设为 isBlock，直接返回带有方块 Transform 和特性的模型
            // 这样原版 ItemRenderer 的 poseStack 将进行完美的方块位移和缩放
            return isBlock ? originalBlockModel : originalItemModel;
        }
    }
}
