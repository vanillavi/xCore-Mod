package cn.vanillaaa.xcore.block;

import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.registries.DeferredBlock;
import net.neoforged.neoforge.registries.DeferredRegister;

import static cn.vanillaaa.xcore.xCore.MODID;

public class DynamicBlockRegistrar {

    public static final DeferredRegister.Blocks BLOCKS = DeferredRegister.createBlocks(MODID);

    public static final DeferredBlock<Block> DYNAMIC_BLOCK = BLOCKS.register("dynamic_block",
            () -> new DynamicBlock(BlockBehaviour.Properties.of()
                    .strength(1.5f, 6.0f)
                    .noOcclusion() // 默认不进行遮挡，除非由 Block 的属性重载
                    .dynamicShape() // 表明其形状是动态的
            )
    );

    public static void register(IEventBus modEventBus) {
        BLOCKS.register(modEventBus);
    }
}
