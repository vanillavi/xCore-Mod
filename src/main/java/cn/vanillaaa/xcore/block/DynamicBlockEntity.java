package cn.vanillaaa.xcore.block;

import cn.vanillaaa.xcore.item.component.CloudAssetComponent;
import cn.vanillaaa.xcore.item.component.XCoreDataComponents;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.Connection;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.client.model.data.ModelData;
import net.neoforged.neoforge.client.model.data.ModelProperty;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

public class DynamicBlockEntity extends BlockEntity {

    public static final ModelProperty<String> ASSET_ID_PROPERTY = new ModelProperty<>();

    private String assetId = "";
    private ModelData modelData = null;

    public DynamicBlockEntity(BlockPos pos, BlockState state) {
        super(DynamicBlockEntityRegistrar.DYNAMIC_BLOCK_ENTITY.get(), pos, state);
    }

    public void setAssetId(String assetId) {
        this.assetId = assetId;
        this.modelData = null; // Invalidate cached ModelData
        this.setChanged();
        if (this.level != null) {
            this.level.sendBlockUpdated(this.worldPosition, this.getBlockState(), this.getBlockState(), 3);
            this.requestModelDataUpdate();
            this.level.getLightEngine().checkBlock(this.worldPosition);
        }
    }

    public String getAssetId() {
        return assetId;
    }

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        tag.putString("AssetId", assetId);
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        this.assetId = tag.getString("AssetId");
        this.modelData = null; // Invalidate cached ModelData
        this.requestModelDataUpdate();
    }

    @Override
    public @NotNull ModelData getModelData() {
        if (this.modelData == null) {
            this.modelData = ModelData.builder().with(ASSET_ID_PROPERTY, this.assetId).build();
        }
        return this.modelData;
    }

    @Nullable
    @Override
    public ClientboundBlockEntityDataPacket getUpdatePacket() {
        return ClientboundBlockEntityDataPacket.create(this);
    }

    @Override
    public @NotNull CompoundTag getUpdateTag(HolderLookup.Provider registries) {
        CompoundTag tag = new CompoundTag();
        saveAdditional(tag, registries);
        return tag;
    }

    @Override
    public void handleUpdateTag(CompoundTag tag, HolderLookup.Provider lookupProvider) {
        super.handleUpdateTag(tag, lookupProvider);
        loadAdditional(tag, lookupProvider);
    }

    @Override
    public void onDataPacket(Connection net, ClientboundBlockEntityDataPacket pkt, HolderLookup.Provider lookupProvider) {
        super.onDataPacket(net, pkt, lookupProvider);
        CompoundTag tag = pkt.getTag();
        if (tag != null) {
            handleUpdateTag(tag, lookupProvider);
        }
    }
}
