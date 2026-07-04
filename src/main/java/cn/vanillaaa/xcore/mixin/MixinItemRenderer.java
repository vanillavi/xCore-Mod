package cn.vanillaaa.xcore.mixin;

import cn.vanillaaa.xcore.item.component.CloudAssetComponent;
import cn.vanillaaa.xcore.item.component.XCoreDataComponents;
import cn.vanillaaa.xcore.texture.DynamicTextureCache;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.block.model.BakedQuad;
import net.minecraft.client.renderer.entity.ItemRenderer;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.RandomSource;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.util.List;
import java.util.Optional;

/**
 * 拦截原版的 ItemRenderer，实现动态纹理的原生 3D 渲染。
 */
@Mixin(ItemRenderer.class)
public abstract class MixinItemRenderer {

    @Shadow
    public abstract void renderQuadList(PoseStack poseStack, VertexConsumer consumer, List<BakedQuad> quads, ItemStack stack, int combinedLight, int combinedOverlay);

    @Inject(
            method = "render(Lnet/minecraft/world/item/ItemStack;Lnet/minecraft/world/item/ItemDisplayContext;ZLcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;IILnet/minecraft/client/resources/model/BakedModel;)V",
            at = @At(value = "INVOKE", target = "Lnet/minecraft/client/renderer/entity/ItemRenderer;renderModelLists(Lnet/minecraft/client/resources/model/BakedModel;Lnet/minecraft/world/item/ItemStack;IILcom/mojang/blaze3d/vertex/PoseStack;Lcom/mojang/blaze3d/vertex/VertexConsumer;)V"),
            cancellable = true
    )
    private void xcore$interceptRenderModelLists(ItemStack stack, ItemDisplayContext displayContext, boolean leftHanded, PoseStack poseStack, MultiBufferSource bufferSource, int combinedLight, int combinedOverlay, BakedModel bakedModel, CallbackInfo ci) {
        CloudAssetComponent comp = stack.get(XCoreDataComponents.CLOUD_ASSET);
        if (comp != null) {
            Optional<ResourceLocation> texLoc = DynamicTextureCache.INSTANCE.getLocation(comp.assetId());
            if (texLoc.isPresent()) {
                // 原版默认使用方块图集 (BLOCK_ATLAS)，我们将其替换为我们的动态独立纹理
                // 使用 entityCutout 确保透明像素被丢弃 (discard)，防止渲染出方形饼状背景
                RenderType renderType = RenderType.entityCutout(texLoc.get());
                VertexConsumer consumer = ItemRenderer.getFoilBuffer(bufferSource, renderType, true, stack.hasFoil());

                // 获取是否配置为方块
                boolean isBlock = DynamicTextureCache.INSTANCE.isBlock(comp.assetId());
                
                // 根据 isBlock 获取对应的由生成器创建的模型 Quads
                List<BakedQuad> customQuads = isBlock ? 
                        DynamicTextureCache.INSTANCE.getBlockQuads(comp.assetId()) : 
                        DynamicTextureCache.INSTANCE.getItemQuads(comp.assetId());

                if (customQuads != null && !customQuads.isEmpty()) {
                    // 直接调用 renderQuadList，绕过 renderModelLists 及其内部可能对 null sprite 的强制覆写拦截 (如 QuadBakingVertexConsumer)
                    this.renderQuadList(poseStack, consumer, customQuads, stack, combinedLight, combinedOverlay);
                } else {
                    // 如果缓存中还没有 Quads (例如刚刚开始下载)，则渲染默认模型作为后备
                    RandomSource randomsource = RandomSource.create();
                    for (Direction direction : Direction.values()) {
                        randomsource.setSeed(42L);
                        this.renderQuadList(poseStack, consumer, bakedModel.getQuads((BlockState)null, direction, randomsource), stack, combinedLight, combinedOverlay);
                    }
                    randomsource.setSeed(42L);
                    this.renderQuadList(poseStack, consumer, bakedModel.getQuads((BlockState)null, (Direction)null, randomsource), stack, combinedLight, combinedOverlay);
                }

                // 【关键修复】手动出栈，防止矩阵栈溢出导致的 F5 崩溃和字体错位
                poseStack.popPose();
                
                ci.cancel();
            }
        }
    }
}
