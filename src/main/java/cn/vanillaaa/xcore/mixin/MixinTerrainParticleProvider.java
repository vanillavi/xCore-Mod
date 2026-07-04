package cn.vanillaaa.xcore.mixin;

import cn.vanillaaa.xcore.block.DynamicBlockEntity;
import cn.vanillaaa.xcore.block.DynamicBlockRegistrar;
import cn.vanillaaa.xcore.particle.DynamicBlockParticle;
import cn.vanillaaa.xcore.texture.DynamicTextureCache;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.particle.Particle;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(targets = "net.minecraft.client.particle.TerrainParticle$Provider")
public class MixinTerrainParticleProvider {

    @Inject(method = "createParticle(Lnet/minecraft/core/particles/BlockParticleOption;Lnet/minecraft/client/multiplayer/ClientLevel;DDDDDD)Lnet/minecraft/client/particle/Particle;", at = @At("HEAD"), cancellable = true)
    private void interceptDynamicBlockParticle(BlockParticleOption type, ClientLevel level, double x, double y, double z, double xSpeed, double ySpeed, double zSpeed, CallbackInfoReturnable<Particle> cir) {
        BlockState state = type.getState();
        if (state.is(DynamicBlockRegistrar.DYNAMIC_BLOCK.get())) {
            // Find BlockEntity to extract assetId. Sprint particles are typically spawned near the block.
            // BlockPos is usually close to (x, y, z), but for sprinting, y is above the block (e.g., 64.1 when walking on 63).
            // We search downwards up to 2 blocks to reliably find the DynamicBlockEntity.
            BlockPos pos = BlockPos.containing(x, y - 0.1, z);
            DynamicBlockEntity targetBe = null;
            for (int i = 0; i <= 2; i++) {
                if (level.getBlockEntity(pos.below(i)) instanceof DynamicBlockEntity be) {
                    targetBe = be;
                    pos = pos.below(i);
                    break;
                }
            }
            
            if (targetBe != null) {
                String assetId = targetBe.getAssetId();
                if (assetId != null && !assetId.isEmpty()) {
                    ResourceLocation loc = DynamicTextureCache.buildLocation(assetId);
                    DynamicBlockParticle p = new DynamicBlockParticle(level, x, y, z, xSpeed, ySpeed, zSpeed, loc, pos, false);
                    p.updatePosition(pos);
                    cir.setReturnValue(p);
                }
            }
        }
    }
}
