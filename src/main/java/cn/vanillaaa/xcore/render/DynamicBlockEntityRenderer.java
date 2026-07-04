package cn.vanillaaa.xcore.render;

import cn.vanillaaa.xcore.block.DynamicBlockEntity;
import cn.vanillaaa.xcore.texture.DynamicTextureCache;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.block.BlockRenderDispatcher;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.client.model.data.ModelData;
import org.jetbrains.annotations.NotNull;

import java.util.Optional;

public class DynamicBlockEntityRenderer implements BlockEntityRenderer<DynamicBlockEntity> {

    public DynamicBlockEntityRenderer(BlockEntityRendererProvider.Context context) {
        // Constructor is required by the factory
    }

    @Override
    public void render(@NotNull DynamicBlockEntity blockEntity, float partialTick, @NotNull PoseStack poseStack, @NotNull MultiBufferSource bufferSource, int packedLight, int packedOverlay) {
        String assetId = blockEntity.getAssetId();
        if (assetId == null || assetId.isEmpty()) {
            return;
        }

        Optional<ResourceLocation> textureLocOpt = DynamicTextureCache.INSTANCE.getLocation(assetId);
        if (textureLocOpt.isEmpty()) {
            return;
        }
        ResourceLocation texLoc = textureLocOpt.get();

        BlockState state = blockEntity.getBlockState();
        BlockRenderDispatcher dispatcher = Minecraft.getInstance().getBlockRenderer();
        
        // 获取我们在 ModifyBakingResult 中注入的 DynamicBlockModel
        BakedModel model = dispatcher.getBlockModel(state);

        // 创建自定义的渲染通道，指向下载的贴图
        RenderType renderType = RenderType.entityCutout(texLoc);
        VertexConsumer vertexConsumer = bufferSource.getBuffer(renderType);

        // 构建 ModelData，传递 assetId
        ModelData modelData = blockEntity.getModelData();

        // 委托给原版的 BlockModelRenderer 进行渲染
        // 这将自动计算环境光遮蔽 (AO) 和平滑光照 (Smooth Lighting)
        dispatcher.getModelRenderer().renderModel(
                poseStack.last(),
                vertexConsumer,
                state,
                model,
                1.0F, 1.0F, 1.0F, // r, g, b
                packedLight,
                packedOverlay,
                modelData,
                renderType
        );
    }
    
    @Override
    public boolean shouldRenderOffScreen(DynamicBlockEntity blockEntity) {
        return false;
    }

    @Override
    public int getViewDistance() {
        return 256; // 增加默认的视距（默认通常为 64），向原版方块视距看齐
    }
}
