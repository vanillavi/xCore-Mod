package cn.vanillaaa.xcore.block;

import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

import static cn.vanillaaa.xcore.xCore.MODID;

public class DynamicBlockEntityRegistrar {

    public static final DeferredRegister<BlockEntityType<?>> BLOCK_ENTITIES =
            DeferredRegister.create(BuiltInRegistries.BLOCK_ENTITY_TYPE, MODID);

    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<DynamicBlockEntity>> DYNAMIC_BLOCK_ENTITY =
            BLOCK_ENTITIES.register("dynamic_block_entity", () ->
                    BlockEntityType.Builder.of(DynamicBlockEntity::new, DynamicBlockRegistrar.DYNAMIC_BLOCK.get()).build(null));

    public static void register(IEventBus modEventBus) {
        BLOCK_ENTITIES.register(modEventBus);
    }
}
