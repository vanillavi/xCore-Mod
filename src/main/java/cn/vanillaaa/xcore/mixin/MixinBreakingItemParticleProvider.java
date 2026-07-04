package cn.vanillaaa.xcore.mixin;

import cn.vanillaaa.xcore.item.DynamicItemRegistrar;
import cn.vanillaaa.xcore.item.component.CloudAssetComponent;
import cn.vanillaaa.xcore.item.component.XCoreDataComponents;
import cn.vanillaaa.xcore.particle.DynamicBlockParticle;
import cn.vanillaaa.xcore.texture.DynamicTextureCache;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.particle.Particle;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ItemParticleOption;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(targets = "net.minecraft.client.particle.BreakingItemParticle$Provider")
public class MixinBreakingItemParticleProvider {

    @Inject(method = "createParticle(Lnet/minecraft/core/particles/ItemParticleOption;Lnet/minecraft/client/multiplayer/ClientLevel;DDDDDD)Lnet/minecraft/client/particle/Particle;", at = @At("HEAD"), cancellable = true)
    private void interceptDynamicItemParticle(ItemParticleOption type, ClientLevel level, double x, double y, double z, double xSpeed, double ySpeed, double zSpeed, CallbackInfoReturnable<Particle> cir) {
        ItemStack stack = type.getItem();
        if (stack.is(DynamicItemRegistrar.DYNAMIC_ITEM.get())) {
            CloudAssetComponent comp = stack.get(XCoreDataComponents.CLOUD_ASSET);
            if (comp != null && DynamicTextureCache.INSTANCE.isLoaded(comp.assetId())) {
                ResourceLocation loc = DynamicTextureCache.buildLocation(comp.assetId());
                // We use DynamicBlockParticle to emulate BreakingItemParticle's random UV slicing perfectly.
                // We pass 0,0,0 for initial velocity to let the base Particle class generate the random normalized blast vector,
                // and then applyItemPhysics scales it by 0.1 and adds the actual player speed, EXACTLY like BreakingItemParticle does.
                DynamicBlockParticle p = new DynamicBlockParticle(level, x, y, z, 0.0D, 0.0D, 0.0D, loc, BlockPos.containing(x, y, z), true)
                        .applyItemPhysics(xSpeed, ySpeed, zSpeed);
                cir.setReturnValue(p);
            }
        }
    }
}
