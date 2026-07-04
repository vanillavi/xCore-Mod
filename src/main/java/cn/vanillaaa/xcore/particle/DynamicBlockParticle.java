package cn.vanillaaa.xcore.particle;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexFormat;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.particle.ParticleRenderType;
import net.minecraft.client.particle.TextureSheetParticle;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.texture.TextureManager;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.shapes.VoxelShape;
import net.minecraft.util.Mth;

public class DynamicBlockParticle extends TextureSheetParticle {
    private final ResourceLocation texture;
    private final float uo;
    private final float vo;
    private BlockPos pos;

    public DynamicBlockParticle(ClientLevel level, double x, double y, double z, double vx, double vy, double vz, ResourceLocation texture, BlockPos pos, boolean isItem) {
        super(level, x, y, z, vx, vy, vz);
        this.texture = texture;
        this.pos = pos;
        this.gravity = 1.0F;
        this.quadSize /= 2.0F;
        this.lifetime = (int)(4.0F / (this.random.nextFloat() * 0.9F + 0.1F));
        
        // Emulate TerrainParticle random 4x4 slice grid mapping
        this.uo = this.random.nextFloat() * 3.0F;
        this.vo = this.random.nextFloat() * 3.0F;
        
        if (isItem) {
            this.rCol = 1.0F;
            this.gCol = 1.0F;
            this.bCol = 1.0F;
        } else {
            this.rCol = 0.6F;
            this.gCol = 0.6F;
            this.bCol = 0.6F;
            // TerrainParticle updatePosition() logic will later apply biome colors to this 0.6F base
        }
        
        this.gravity = 1.0F; // Ensure gravity is standard for particles
    }

    /**
     * Emulates BreakingItemParticle's velocity transformation perfectly.
     */
    public cn.vanillaaa.xcore.particle.DynamicBlockParticle applyItemPhysics(double xSpeed, double ySpeed, double zSpeed) {
        this.xd *= 0.1D;
        this.yd *= 0.1D;
        this.zd *= 0.1D;
        this.xd += xSpeed;
        this.yd += ySpeed;
        this.zd += zSpeed;
        return this;
    }

    public DynamicBlockParticle updatePosition(BlockPos pos) {
        this.pos = pos;
        if (this.pos.getY() == this.pos.getY()) {
            this.pos = pos; // Dummy logic to match TerrainParticle signature
        }
        return this;
    }

    public DynamicBlockParticle setPower(float power) {
        this.xd *= (double)power;
        this.yd *= (double)power;
        this.zd *= (double)power;
        return this;
    }

    @Override
    public DynamicBlockParticle scale(float scale) {
        this.quadSize *= scale;
        return this;
    }

    private static final java.util.Map<ResourceLocation, ParticleRenderType> RENDER_TYPE_CACHE = new java.util.concurrent.ConcurrentHashMap<>();

    @Override
    public ParticleRenderType getRenderType() {
        return RENDER_TYPE_CACHE.computeIfAbsent(this.texture, tex -> new ParticleRenderType() {
            @Override
            public com.mojang.blaze3d.vertex.BufferBuilder begin(Tesselator tesselator, TextureManager textureManager) {
                RenderSystem.depthMask(true);
                RenderSystem.setShaderTexture(0, tex);
                RenderSystem.enableBlend();
                RenderSystem.defaultBlendFunc();
                return tesselator.begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.PARTICLE);
            }

            @Override
            public String toString() {
                return "XCORE_DYNAMIC_BLOCK_" + tex.toString();
            }
        });
    }

    @Override
    protected float getU0() {
        return (this.uo + 1.0F) / 4.0F;
    }

    @Override
    protected float getU1() {
        return this.uo / 4.0F;
    }

    @Override
    protected float getV0() {
        return this.vo / 4.0F;
    }

    @Override
    protected float getV1() {
        return (this.vo + 1.0F) / 4.0F;
    }

    @Override
    protected int getLightColor(float partialTick) {
        int i = super.getLightColor(partialTick);
        return i == 0 && this.level.hasChunkAt(this.pos) ? LevelRenderer.getLightColor(this.level, this.pos) : i;
    }

    // --- Static Helpers to inject directly into IClientBlockExtensions ---

    public static void addVanillaLikeDestroyEffects(BlockState state, net.minecraft.world.level.Level level, BlockPos pos, net.minecraft.client.particle.ParticleEngine manager, ResourceLocation texture) {
        if (!state.isAir() && level instanceof ClientLevel clientLevel) {
            VoxelShape voxelshape = state.getShape(level, pos);
            voxelshape.forAllBoxes((minX, minY, minZ, maxX, maxY, maxZ) -> {
                double d1 = Math.min(1.0D, maxX - minX);
                double d2 = Math.min(1.0D, maxY - minY);
                double d3 = Math.min(1.0D, maxZ - minZ);
                int i = Math.max(2, Mth.ceil(d1 / 0.25D));
                int j = Math.max(2, Mth.ceil(d2 / 0.25D));
                int k = Math.max(2, Mth.ceil(d3 / 0.25D));

                for(int l = 0; l < i; ++l) {
                    for(int i1 = 0; i1 < j; ++i1) {
                        for(int j1 = 0; j1 < k; ++j1) {
                            double d4 = ((double)l + 0.5D) / (double)i;
                            double d5 = ((double)i1 + 0.5D) / (double)j;
                            double d6 = ((double)j1 + 0.5D) / (double)k;
                            double d7 = d4 * d1 + minX;
                            double d8 = d5 * d2 + minY;
                            double d9 = d6 * d3 + minZ;
                            manager.add(new DynamicBlockParticle(clientLevel, (double)pos.getX() + d7, (double)pos.getY() + d8, (double)pos.getZ() + d9, d4 - 0.5D, d5 - 0.5D, d6 - 0.5D, texture, pos, false).updatePosition(pos));
                        }
                    }
                }
            });
        }
    }

    public static void addVanillaLikeHitEffects(BlockState state, net.minecraft.world.level.Level level, BlockPos pos, Direction side, net.minecraft.client.particle.ParticleEngine manager, ResourceLocation texture) {
        if (state.getRenderShape() != net.minecraft.world.level.block.RenderShape.INVISIBLE && level instanceof ClientLevel clientLevel) {
            AABB aabb = state.getShape(level, pos).bounds();
            double minX = aabb.minX; double minY = aabb.minY; double minZ = aabb.minZ;
            double maxX = aabb.maxX; double maxY = aabb.maxY; double maxZ = aabb.maxZ;
            double d0 = pos.getX() + clientLevel.random.nextDouble() * (maxX - minX - 0.2D) + 0.1D + minX;
            double d1 = pos.getY() + clientLevel.random.nextDouble() * (maxY - minY - 0.2D) + 0.1D + minY;
            double d2 = pos.getZ() + clientLevel.random.nextDouble() * (maxZ - minZ - 0.2D) + 0.1D + minZ;
            
            if (side == Direction.DOWN) d1 = pos.getY() + minY - 0.1D;
            if (side == Direction.UP) d1 = pos.getY() + maxY + 0.1D;
            if (side == Direction.NORTH) d2 = pos.getZ() + minZ - 0.1D;
            if (side == Direction.SOUTH) d2 = pos.getZ() + maxZ + 0.1D;
            if (side == Direction.WEST) d0 = pos.getX() + minX - 0.1D;
            if (side == Direction.EAST) d0 = pos.getX() + maxX + 0.1D;
            
            DynamicBlockParticle p = new DynamicBlockParticle(clientLevel, d0, d1, d2, 0.0D, 0.0D, 0.0D, texture, pos, false);
            p.updatePosition(pos).setPower(0.2F).scale(0.6F);
            manager.add(p);
        }
    }
}
