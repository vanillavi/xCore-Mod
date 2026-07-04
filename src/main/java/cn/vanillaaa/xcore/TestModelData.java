package cn.vanillaaa.xcore;
import net.neoforged.neoforge.client.model.data.ModelData;
import net.neoforged.neoforge.client.model.data.ModelProperty;
import net.minecraft.client.resources.model.BakedModel;
public class TestModelData {
    public void test(BakedModel m, ModelData d) {
        m.getQuads(null, null, null, d, null);
    }
}
