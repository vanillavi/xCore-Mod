package cn.vanillaaa.xcore.gui;

import cn.vanillaaa.xcore.core.DynamicEffect;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.effect.MobEffect;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.function.Consumer;

public class EffectEditorScreen extends Screen {

    private final Screen parent;
    private final List<DynamicEffect> originalEffects;
    private final Consumer<List<DynamicEffect>> onSave;

    private List<EffectEntry> allEffects = new ArrayList<>();
    
    // UI states
    private int scrollOffset = 0;
    private static final int VISIBLE_ITEMS = 8;
    private static final int ITEM_HEIGHT = 20;

    private EffectEntry selectedEntry = null;

    // Right panel widgets
    private EditBox wDuration;
    private EditBox wAmplifier;
    private Button wOnConsumeBtn;
    private Button wOnStepBtn;

    public EffectEditorScreen(Screen parent, List<DynamicEffect> effects, Consumer<List<DynamicEffect>> onSave) {
        super(Component.literal("Edit Effects"));
        this.parent = parent;
        this.originalEffects = effects;
        this.onSave = onSave;
    }

    @Override
    protected void init() {
        super.init();
        
        // Initialize effect list on first load
        if (allEffects.isEmpty()) {
            List<ResourceLocation> keys = new ArrayList<>(BuiltInRegistries.MOB_EFFECT.keySet());
            keys.sort(Comparator.comparing(ResourceLocation::toString));
            for (ResourceLocation key : keys) {
                DynamicEffect existing = originalEffects.stream().filter(e -> e.getEffectId().equals(key.toString())).findFirst().orElse(null);
                if (existing != null) {
                    allEffects.add(new EffectEntry(key.toString(), true, existing.getDuration(), existing.getAmplifier(), existing.isOnConsume(), existing.isOnStep()));
                } else {
                    allEffects.add(new EffectEntry(key.toString(), false, 200, 0, true, false));
                }
            }
        }

        int cx = width / 2;
        int cy = height / 2;
        
        // Buttons
        addRenderableWidget(Button.builder(Component.literal("Save & Close"), b -> saveAndClose())
            .pos(cx + 40, cy + 90).size(100, 20).build());

        addRenderableWidget(Button.builder(Component.literal("Cancel"), b -> minecraft.setScreen(parent))
            .pos(cx - 140, cy + 90).size(100, 20).build());
            
        // Right Panel Widgets
        int rx = cx + 20;
        int ry = cy - 70;
        
        wDuration = new EditBox(font, rx + 60, ry, 80, 16, Component.literal("Duration"));
        wDuration.setFilter(s -> s.matches("\\d*"));
        wDuration.setResponder(s -> { if (selectedEntry != null) { try { selectedEntry.duration = Integer.parseInt(s); } catch (Exception ignored) {} } });
        addRenderableWidget(wDuration);

        wAmplifier = new EditBox(font, rx + 60, ry + 24, 80, 16, Component.literal("Amplifier"));
        wAmplifier.setFilter(s -> s.matches("\\d*"));
        wAmplifier.setResponder(s -> { if (selectedEntry != null) { try { selectedEntry.amplifier = Integer.parseInt(s); } catch (Exception ignored) {} } });
        addRenderableWidget(wAmplifier);

        wOnConsumeBtn = addRenderableWidget(Button.builder(Component.literal(""), b -> {
            if (selectedEntry != null) {
                selectedEntry.onConsume = !selectedEntry.onConsume;
                updateRightPanel();
            }
        }).pos(rx, ry + 48).size(140, 16).build());

        wOnStepBtn = addRenderableWidget(Button.builder(Component.literal(""), b -> {
            if (selectedEntry != null) {
                selectedEntry.onStep = !selectedEntry.onStep;
                updateRightPanel();
            }
        }).pos(rx, ry + 68).size(140, 16).build());
        
        updateRightPanel();
    }

    private void saveAndClose() {
        List<DynamicEffect> result = new ArrayList<>();
        for (EffectEntry e : allEffects) {
            if (e.enabled) {
                result.add(new DynamicEffect(e.id, e.duration, e.amplifier, e.onConsume, e.onStep));
            }
        }
        onSave.accept(result);
        minecraft.setScreen(parent);
    }

    @Override
    public void renderBackground(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        super.renderBackground(g, mouseX, mouseY, partialTick);

        int cx = width / 2;
        int cy = height / 2;
        
        // Background panels
        g.fill(cx - 150, cy - 100, cx + 150, cy + 85, 0xAA000000);
        g.drawString(font, "Select Effects (Scrollable)", cx - 140, cy - 90, 0xFFFFFF, false);
        g.drawString(font, "Effect Properties", cx + 20, cy - 90, 0xFFFFFF, false);

        // List background
        g.fill(cx - 140, cy - 75, cx, cy - 75 + VISIBLE_ITEMS * ITEM_HEIGHT, 0xFF222222);

        // Draw list
        int lx = cx - 138;
        int ly = cy - 73;
        for (int i = 0; i < VISIBLE_ITEMS; i++) {
            int index = scrollOffset + i;
            if (index >= allEffects.size()) break;
            EffectEntry entry = allEffects.get(index);
            
            int itemY = ly + i * ITEM_HEIGHT;
            boolean hovered = mouseX >= lx && mouseX <= cx - 2 && mouseY >= itemY && mouseY < itemY + ITEM_HEIGHT;
            
            if (entry == selectedEntry) {
                g.fill(lx, itemY, cx - 2, itemY + ITEM_HEIGHT, 0xFF444444);
            } else if (hovered) {
                g.fill(lx, itemY, cx - 2, itemY + ITEM_HEIGHT, 0xFF333333);
            }
            
            String chk = entry.enabled ? "☑" : "☐";
            int color = entry.enabled ? 0x55FF55 : 0xAAAAAA;
            
            String shortName = entry.id.replace("minecraft:", "");
            g.drawString(font, chk + " " + shortName, lx + 4, itemY + 4, color, false);
        }
        
        // Scrollbar
        int maxScroll = Math.max(0, allEffects.size() - VISIBLE_ITEMS);
        if (maxScroll > 0) {
            int barHeight = Math.max(10, (VISIBLE_ITEMS * ITEM_HEIGHT * VISIBLE_ITEMS) / allEffects.size());
            int barY = ly + (scrollOffset * (VISIBLE_ITEMS * ITEM_HEIGHT - barHeight)) / maxScroll;
            g.fill(cx - 5, barY, cx - 2, barY + barHeight, 0xFF888888);
        }
    }

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        super.render(g, mouseX, mouseY, partialTick);

        int cx = width / 2;
        int cy = height / 2;

        // Draw right panel labels (they can be drawn on top of the background)
        if (selectedEntry != null) {
            int rx = cx + 20;
            int ry = cy - 70;
            g.drawString(font, "Dur.(ticks):", rx, ry + 4, 0xFFFFFF, false);
            g.drawString(font, "Amplifier:", rx, ry + 28, 0xFFFFFF, false);
        } else {
            g.drawString(font, "Select an effect from", cx + 20, cy - 40, 0x888888, false);
            g.drawString(font, "the list to edit.", cx + 20, cy - 25, 0x888888, false);
        }
    }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        int cx = width / 2;
        int cy = height / 2;
        int lx = cx - 138;
        int ly = cy - 73;

        if (mouseX >= lx && mouseX <= cx - 2 && mouseY >= ly && mouseY < ly + VISIBLE_ITEMS * ITEM_HEIGHT) {
            int i = (int) (mouseY - ly) / ITEM_HEIGHT;
            int index = scrollOffset + i;
            if (index < allEffects.size()) {
                EffectEntry clicked = allEffects.get(index);
                // If clicked precisely on checkbox [ ] area (approx 20px wide)
                if (mouseX < lx + 20) {
                    clicked.enabled = !clicked.enabled;
                }
                selectedEntry = clicked;
                updateRightPanel();
                return true;
            }
        }

        return super.mouseClicked(mouseX, mouseY, button);
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double scrollX, double scrollY) {
        int maxScroll = Math.max(0, allEffects.size() - VISIBLE_ITEMS);
        if (maxScroll > 0) {
            scrollOffset -= (int) Math.signum(scrollY);
            scrollOffset = Math.max(0, Math.min(maxScroll, scrollOffset));
            return true;
        }
        return super.mouseScrolled(mouseX, mouseY, scrollX, scrollY);
    }

    private void updateRightPanel() {
        if (selectedEntry != null) {
            wDuration.visible = true;
            wAmplifier.visible = true;
            wOnConsumeBtn.visible = true;
            wOnStepBtn.visible = true;
            
            wDuration.setValue(String.valueOf(selectedEntry.duration));
            wAmplifier.setValue(String.valueOf(selectedEntry.amplifier));
            wOnConsumeBtn.setMessage(Component.literal(selectedEntry.onConsume ? "☑ On Eat/Drink" : "☐ On Eat/Drink"));
            wOnStepBtn.setMessage(Component.literal(selectedEntry.onStep ? "☑ On Block Step" : "☐ On Block Step"));
        } else {
            wDuration.visible = false;
            wAmplifier.visible = false;
            wOnConsumeBtn.visible = false;
            wOnStepBtn.visible = false;
        }
    }

    private static class EffectEntry {
        String id;
        boolean enabled;
        int duration;
        int amplifier;
        boolean onConsume;
        boolean onStep;

        public EffectEntry(String id, boolean enabled, int duration, int amplifier, boolean onConsume, boolean onStep) {
            this.id = id;
            this.enabled = enabled;
            this.duration = duration;
            this.amplifier = amplifier;
            this.onConsume = onConsume;
            this.onStep = onStep;
        }
    }
}
