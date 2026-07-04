package cn.vanillaaa.xcore.item;

import cn.vanillaaa.xcore.core.AssetRegistry;
import cn.vanillaaa.xcore.core.CloudAssetDescriptor;
import cn.vanillaaa.xcore.core.ItemMetaJson;
import cn.vanillaaa.xcore.item.component.CloudAssetComponent;
import cn.vanillaaa.xcore.item.component.XCoreDataComponents;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.UseAnim;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.state.BlockState;
import org.jetbrains.annotations.NotNull;

import java.util.List;

public class DynamicItem extends Item {

    public DynamicItem(Properties properties) {
        super(properties);
    }

    // ── Display Name ──────────────────────────────────────────────────────────

    @Override
    public @NotNull Component getName(@NotNull ItemStack stack) {
        CloudAssetDescriptor d = getDescriptor(stack);
        if (d != null && !d.displayName().isBlank()) {
            Component name = Component.literal(d.displayName());
            try {
                String r = ItemMetaJson.fromJson(d.metaJson()).getRarity();
                net.minecraft.world.item.Rarity rarity = net.minecraft.world.item.Rarity.valueOf(r);
                return name.copy().withStyle(rarity.color());
            } catch (Exception e) {
                return name;
            }
        }
        return super.getName(stack);
    }

    // ── Max Stack ─────────────────────────────────────────────────────────────

    @Override
    public int getMaxStackSize(@NotNull ItemStack stack) {
        CloudAssetDescriptor d = getDescriptor(stack);
        if (d != null) {
            return ItemMetaJson.fromJson(d.metaJson()).getMaxStack();
        }
        return super.getMaxStackSize(stack);
    }

    // ── Tooltip ───────────────────────────────────────────────────────────────

    @Override
    public void appendHoverText(@NotNull ItemStack stack, @NotNull TooltipContext context,
                                @NotNull List<Component> tooltipComponents,
                                @NotNull TooltipFlag tooltipFlag) {
        super.appendHoverText(stack, context, tooltipComponents, tooltipFlag);

        CloudAssetDescriptor d = getDescriptor(stack);
        if (d != null) {
            ItemMetaJson meta = ItemMetaJson.fromJson(d.metaJson());
            for (String line : meta.getLore()) {
                if (!line.isBlank()) {
                    tooltipComponents.add(Component.literal(line)
                            .withStyle(ChatFormatting.GRAY));
                }
            }

            if (tooltipFlag.isAdvanced()) {
                CloudAssetComponent comp = stack.get(XCoreDataComponents.CLOUD_ASSET);
                if (comp != null) {
                    tooltipComponents.add(Component.literal("§7[xCore] ID: " + comp.assetId())
                            .withStyle(ChatFormatting.DARK_GRAY));
                    tooltipComponents.add(Component.literal("§7[xCore] v: " + comp.assetVersion())
                            .withStyle(ChatFormatting.DARK_GRAY));
                    tooltipComponents.add(Component.literal("§7[xCore] Rarity: " + meta.getRarity())
                            .withStyle(ChatFormatting.DARK_GRAY));
                }
            }
        }
    }

    // ── Interaction ───────────────────────────────────────────────────────────

    private ItemMetaJson getMeta(ItemStack stack) {
        CloudAssetDescriptor d = getDescriptor(stack);
        if (d != null) {
            try {
                return ItemMetaJson.fromJson(d.metaJson());
            } catch (Exception ignored) {}
        }
        return null;
    }

    @Override
    public @NotNull InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);
        ItemMetaJson meta = getMeta(stack);
        if (meta != null && meta.isFood()) {
            if (player.canEat(meta.isCanAlwaysEat())) {
                player.startUsingItem(hand);
                return InteractionResultHolder.consume(stack);
            } else {
                return InteractionResultHolder.fail(stack);
            }
        }
        return super.use(level, player, hand);
    }

    @Override
    public int getUseDuration(ItemStack stack, LivingEntity entity) {
        ItemMetaJson meta = getMeta(stack);
        if (meta != null && meta.isFood()) {
            return (int) (meta.getEatSeconds() * 20.0f);
        }
        return super.getUseDuration(stack, entity);
    }

    @Override
    public UseAnim getUseAnimation(ItemStack stack) {
        ItemMetaJson meta = getMeta(stack);
        if (meta != null && meta.isFood()) {
            return meta.isDrink() ? UseAnim.DRINK : UseAnim.EAT;
        }
        return super.getUseAnimation(stack);
    }

    @Override
    public ItemStack finishUsingItem(ItemStack stack, Level level, LivingEntity entityLiving) {
        ItemMetaJson meta = getMeta(stack);
        if (meta != null && meta.isFood()) {
            if (entityLiving instanceof Player player) {
                player.getFoodData().eat(meta.getFoodValue(), meta.getSaturation());
                
                // Apply dynamic effects
                for (cn.vanillaaa.xcore.core.DynamicEffect eff : meta.getEffects()) {
                    if (eff.isOnConsume()) {
                        net.minecraft.core.Holder<net.minecraft.world.effect.MobEffect> mobEffectHolder = 
                            net.minecraft.core.registries.BuiltInRegistries.MOB_EFFECT.getHolder(net.minecraft.resources.ResourceLocation.parse(eff.getEffectId())).orElse(null);
                        if (mobEffectHolder != null) {
                            player.addEffect(new net.minecraft.world.effect.MobEffectInstance(mobEffectHolder, eff.getDuration(), eff.getAmplifier()));
                        }
                    }
                }
                
                // 播放饮用或食用完毕的打嗝声
                net.minecraft.sounds.SoundEvent sound = meta.isDrink() ? 
                    net.minecraft.sounds.SoundEvents.GENERIC_DRINK : player.getEatingSound(stack);
                
                level.playSound(null, player.getX(), player.getY(), player.getZ(),
                        sound, SoundSource.PLAYERS, 0.5F, level.random.nextFloat() * 0.1F + 0.9F);
                        
                // 触发原版的食用完毕事件
                net.neoforged.neoforge.event.EventHooks.onItemUseFinish(entityLiving, stack.copy(), getUseDuration(stack, entityLiving), stack);

                if (!player.getAbilities().instabuild) {
                    stack.shrink(1);
                }
            }
            return stack;
        }
        return super.finishUsingItem(stack, level, entityLiving);
    }

    @Override
    public @NotNull InteractionResult useOn(UseOnContext context) {
        ItemStack stack = context.getItemInHand();
        ItemMetaJson meta = getMeta(stack);
        
        if (meta == null) return InteractionResult.PASS;

        if (meta.isBlock()) {
            // 如果同时是食物且玩家未潜行，且没有指向方块？
            // 实际上 useOn 只会在点击方块时触发。如果潜行，我们也可以选择让其强制进入吃食物逻辑。
            if (meta.isFood() && context.getPlayer() != null && context.getPlayer().isCrouching()) {
                return InteractionResult.PASS; // 潜行时点击地面，不放方块，触发 use 逻辑（吃）
            }

            BlockPlaceContext placeContext = new BlockPlaceContext(context);
            if (!placeContext.canPlace()) return InteractionResult.PASS;

            Level level = context.getLevel();
            BlockPos pos = placeContext.getClickedPos();
            
            Block block = cn.vanillaaa.xcore.block.DynamicBlockRegistrar.DYNAMIC_BLOCK.get();
            BlockState placementState = block.getStateForPlacement(placeContext);

            // Vanilla collision check
            if (placementState != null && meta.isBlockSolid()) {
                net.minecraft.world.phys.shapes.CollisionContext collisionContext = 
                    context.getPlayer() == null ? net.minecraft.world.phys.shapes.CollisionContext.empty() 
                                                : net.minecraft.world.phys.shapes.CollisionContext.of(context.getPlayer());
                if (!level.isUnobstructed(placementState, pos, collisionContext)) {
                    return InteractionResult.FAIL;
                }
            }

            if (placementState != null && level.setBlock(pos, placementState, 11)) {
                // Set the assetId in the BlockEntity
                net.minecraft.world.level.block.entity.BlockEntity be = level.getBlockEntity(pos);
                if (be instanceof cn.vanillaaa.xcore.block.DynamicBlockEntity dbe) {
                    CloudAssetComponent comp = stack.get(XCoreDataComponents.CLOUD_ASSET);
                    if (comp != null) dbe.setAssetId(comp.assetId());
                }

                // Play sound
                SoundType soundType = placementState.getSoundType(level, pos, context.getPlayer());
                level.playSound(context.getPlayer(), pos, soundType.getPlaceSound(), SoundSource.BLOCKS, (soundType.getVolume() + 1.0F) / 2.0F, soundType.getPitch() * 0.8F);

                // Consume item
                Player player = context.getPlayer();
                if (player != null && !player.getAbilities().instabuild) {
                    stack.shrink(1);
                }
                return InteractionResult.sidedSuccess(level.isClientSide);
            }
        }
        
        // 如果只是 Food 不是 Block，useOn 不处理，交给 use()
        return super.useOn(context);
    }

    // ── Helper ────────────────────────────────────────────────────────────────

    private static CloudAssetDescriptor getDescriptor(ItemStack stack) {
        CloudAssetComponent comp = stack.get(XCoreDataComponents.CLOUD_ASSET);
        if (comp == null) return null;
        return AssetRegistry.INSTANCE.get(comp.assetId());
    }
}
