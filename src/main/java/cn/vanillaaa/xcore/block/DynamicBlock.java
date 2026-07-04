package cn.vanillaaa.xcore.block;

import cn.vanillaaa.xcore.core.AssetRegistry;
import cn.vanillaaa.xcore.core.CloudAssetDescriptor;
import cn.vanillaaa.xcore.core.ItemMetaJson;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.BaseEntityBlock;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import com.mojang.serialization.MapCodec;

public class DynamicBlock extends BaseEntityBlock {

    public static final MapCodec<DynamicBlock> CODEC = simpleCodec(DynamicBlock::new);

    public DynamicBlock(Properties properties) {
        super(properties);
    }

    @Override
    protected @NotNull MapCodec<? extends BaseEntityBlock> codec() {
        return CODEC;
    }

    @Nullable
    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new DynamicBlockEntity(pos, state);
    }

    @Override
    public @NotNull RenderShape getRenderShape(BlockState state) {
        return RenderShape.ENTITYBLOCK_ANIMATED; // 手动接管渲染，跳过区块网格构建以避免图集限制
    }

    // --- Dynamic Characteristics based on AssetId ---

    private ItemMetaJson getMeta(BlockGetter level, BlockPos pos) {
        BlockEntity be = level.getBlockEntity(pos);
        if (be instanceof DynamicBlockEntity dbe) {
            String assetId = dbe.getAssetId();
            if (assetId != null && !assetId.isEmpty()) {
                CloudAssetDescriptor desc = AssetRegistry.INSTANCE.get(assetId);
                if (desc != null) {
                    try {
                        return ItemMetaJson.fromJson(desc.metaJson());
                    } catch (Exception ignored) {
                    }
                }
            }
        }
        return null;
    }

    @Override
    public net.minecraft.world.item.ItemStack getCloneItemStack(LevelReader level, BlockPos pos, BlockState state) {
        BlockEntity be = level.getBlockEntity(pos);
        if (be instanceof DynamicBlockEntity dbe) {
            String assetId = dbe.getAssetId();
            if (assetId != null && !assetId.isEmpty()) {
                CloudAssetDescriptor desc = AssetRegistry.INSTANCE.get(assetId);
                if (desc != null) {
                    net.minecraft.world.item.ItemStack drop = new net.minecraft.world.item.ItemStack(cn.vanillaaa.xcore.item.DynamicItemRegistrar.DYNAMIC_ITEM.get());
                    drop.set(cn.vanillaaa.xcore.item.component.XCoreDataComponents.CLOUD_ASSET,
                            new cn.vanillaaa.xcore.item.component.CloudAssetComponent(desc.assetId(), desc.assetVersion()));
                    return drop;
                }
            }
        }
        return net.minecraft.world.item.ItemStack.EMPTY;
    }

    @Override
    public @NotNull java.util.List<net.minecraft.world.item.ItemStack> getDrops(BlockState state, net.minecraft.world.level.storage.loot.LootParams.Builder params) {
        net.minecraft.world.level.block.entity.BlockEntity be = params.getOptionalParameter(net.minecraft.world.level.storage.loot.parameters.LootContextParams.BLOCK_ENTITY);
        if (be instanceof DynamicBlockEntity dbe) {
            String assetId = dbe.getAssetId();
            if (assetId != null && !assetId.isEmpty()) {
                CloudAssetDescriptor desc = AssetRegistry.INSTANCE.get(assetId);
                if (desc != null) {
                    net.minecraft.world.item.ItemStack drop = new net.minecraft.world.item.ItemStack(cn.vanillaaa.xcore.item.DynamicItemRegistrar.DYNAMIC_ITEM.get());
                    drop.set(cn.vanillaaa.xcore.item.component.XCoreDataComponents.CLOUD_ASSET,
                            new cn.vanillaaa.xcore.item.component.CloudAssetComponent(desc.assetId(), desc.assetVersion()));
                    return java.util.List.of(drop);
                }
            }
        }
        return java.util.List.of();
    }

    @Override
    public float getDestroyProgress(BlockState state, Player player, BlockGetter level, BlockPos pos) {
        ItemMetaJson meta = getMeta(level, pos);
        float hardness = meta != null ? meta.getBlockHardness() : 1.5f;
        if (hardness == -1.0F) {
            return 0.0F; // Indestructible
        } else {
            // Very simplified generic tool check for destroy progress
            int speedMultiplier = player.hasCorrectToolForDrops(state) ? 30 : 100;
            return player.getDestroySpeed(state) / hardness / (float)speedMultiplier;
        }
    }

    @Override
    public float getExplosionResistance(BlockState state, BlockGetter level, BlockPos pos, net.minecraft.world.level.Explosion explosion) {
        ItemMetaJson meta = getMeta(level, pos);
        return meta != null ? meta.getBlockResistance() : 6.0f;
    }

    @Override
    public int getLightEmission(BlockState state, BlockGetter level, BlockPos pos) {
        ItemMetaJson meta = getMeta(level, pos);
        return meta != null ? meta.getBlockLight() : 0;
    }

    @Override
    public @NotNull SoundType getSoundType(BlockState state, LevelReader level, BlockPos pos, @Nullable net.minecraft.world.entity.Entity entity) {
        ItemMetaJson meta = getMeta(level, pos);
        String soundStr = meta != null ? meta.getBlockSound() : "STONE";
        return switch (soundStr.toUpperCase()) {
            case "WOOD" -> SoundType.WOOD;
            case "GRAVEL" -> SoundType.GRAVEL;
            case "GRASS" -> SoundType.GRASS;
            case "METAL" -> SoundType.METAL;
            case "GLASS" -> SoundType.GLASS;
            case "WOOL" -> SoundType.WOOL;
            case "SAND" -> SoundType.SAND;
            case "SNOW" -> SoundType.SNOW;
            case "SLIME" -> SoundType.SLIME_BLOCK;
            default -> SoundType.STONE;
        };
    }

    @Override
    public @NotNull VoxelShape getCollisionShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        ItemMetaJson meta = getMeta(level, pos);
        boolean isSolid = meta != null ? meta.isBlockSolid() : true;
        return isSolid ? Shapes.block() : Shapes.empty();
    }
    
    @Override
    public @NotNull VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        return Shapes.block(); // Visual shape is always a block
    }

    @Override
    public void stepOn(net.minecraft.world.level.Level level, BlockPos pos, BlockState state, net.minecraft.world.entity.Entity entity) {
        super.stepOn(level, pos, state, entity);
        if (!level.isClientSide() && entity instanceof net.minecraft.world.entity.LivingEntity living) {
            ItemMetaJson meta = getMeta(level, pos);
            if (meta != null && meta.getEffects() != null) {
                for (cn.vanillaaa.xcore.core.DynamicEffect eff : meta.getEffects()) {
                    if (eff.isOnStep()) {
                        net.minecraft.core.Holder<net.minecraft.world.effect.MobEffect> mobEffectHolder = 
                            net.minecraft.core.registries.BuiltInRegistries.MOB_EFFECT.getHolder(net.minecraft.resources.ResourceLocation.parse(eff.getEffectId())).orElse(null);
                        if (mobEffectHolder != null) {
                            living.addEffect(new net.minecraft.world.effect.MobEffectInstance(mobEffectHolder, eff.getDuration(), eff.getAmplifier()));
                        }
                    }
                }
            }
        }
    }
}
