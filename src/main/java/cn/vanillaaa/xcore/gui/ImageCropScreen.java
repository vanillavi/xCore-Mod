package cn.vanillaaa.xcore.gui;

import com.mojang.blaze3d.platform.NativeImage;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;

import javax.imageio.ImageIO;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.util.Base64;
import java.util.function.Consumer;

public class ImageCropScreen extends Screen {

    private final String filePath;
    private final Consumer<String> onConfirm;
    private final Runnable onCancel;

    private ResourceLocation previewTexture;
    private int imgWidth;
    private int imgHeight;

    private boolean dragging = false;
    private int dragStartX, dragStartY;
    private int cropX, cropY, cropW, cropH;

    public ImageCropScreen(String filePath, Consumer<String> onConfirm, Runnable onCancel) {
        super(Component.literal("Crop Image"));
        this.filePath = filePath;
        this.onConfirm = onConfirm;
        this.onCancel = onCancel;
    }

    @Override
    protected void init() {
        super.init();

        try (FileInputStream fis = new FileInputStream(new File(filePath))) {
            NativeImage nativeImage = NativeImage.read(fis);
            this.imgWidth = nativeImage.getWidth();
            this.imgHeight = nativeImage.getHeight();
            DynamicTexture dynTex = new DynamicTexture(nativeImage);
            this.previewTexture = ResourceLocation.fromNamespaceAndPath("xcore", "temp_crop_" + System.currentTimeMillis());
            Minecraft.getInstance().getTextureManager().register(this.previewTexture, dynTex);
        } catch (Exception e) {
            e.printStackTrace();
            onCancel.run();
            return;
        }

        int cx = width / 2;
        int cy = height / 2;
        int panelRight = cx + 180;

        addRenderableWidget(Button.builder(Component.literal("Save (Original)"), b -> finishCrop(-1))
            .pos(panelRight, cy - 60).size(120, 20).build());

        addRenderableWidget(Button.builder(Component.literal("Save (64x64)"), b -> finishCrop(64))
            .pos(panelRight, cy - 30).size(120, 20).build());

        addRenderableWidget(Button.builder(Component.literal("Save (32x32)"), b -> finishCrop(32))
            .pos(panelRight, cy).size(120, 20).build());

        addRenderableWidget(Button.builder(Component.literal("Save (16x16)"), b -> finishCrop(16))
            .pos(panelRight, cy + 30).size(120, 20).build());

        addRenderableWidget(Button.builder(Component.literal("Cancel"), b -> onCancel.run())
            .pos(panelRight, cy + 80).size(120, 20).build());
            
        // Select all by default
        cropX = 0; cropY = 0; cropW = imgWidth; cropH = imgHeight;
    }

    @Override
    public void renderBackground(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        super.renderBackground(g, mouseX, mouseY, partialTick);

        if (previewTexture == null) return;

        int cx = width / 2;
        int cy = height / 2;

        // Render image area (fit within 256x256 bounding box on left side)
        int boxSize = 256;
        int imgRenderW, imgRenderH;
        if (imgWidth > imgHeight) {
            imgRenderW = boxSize;
            imgRenderH = (int) ((float) imgHeight / imgWidth * boxSize);
        } else {
            imgRenderH = boxSize;
            imgRenderW = (int) ((float) imgWidth / imgHeight * boxSize);
        }

        int imgRenderX = cx - 50 - imgRenderW / 2;
        int imgRenderY = cy - imgRenderH / 2;

        g.fill(imgRenderX - 2, imgRenderY - 2, imgRenderX + imgRenderW + 2, imgRenderY + imgRenderH + 2, 0xFFFFFFFF);
        g.blit(previewTexture, imgRenderX, imgRenderY, 0, 0, imgRenderW, imgRenderH, imgRenderW, imgRenderH);

        // Draw crop overlay
        if (cropW > 0 && cropH > 0) {
            int cxRender = imgRenderX + (int) ((float) cropX / imgWidth * imgRenderW);
            int cyRender = imgRenderY + (int) ((float) cropY / imgHeight * imgRenderH);
            int cwRender = (int) ((float) cropW / imgWidth * imgRenderW);
            int chRender = (int) ((float) cropH / imgHeight * imgRenderH);

            // Darken outside
            g.fill(imgRenderX, imgRenderY, imgRenderX + imgRenderW, cyRender, 0x88000000); // Top
            g.fill(imgRenderX, cyRender + chRender, imgRenderX + imgRenderW, imgRenderY + imgRenderH, 0x88000000); // Bottom
            g.fill(imgRenderX, cyRender, cxRender, cyRender + chRender, 0x88000000); // Left
            g.fill(cxRender + cwRender, cyRender, imgRenderX + imgRenderW, cyRender + chRender, 0x88000000); // Right

            // Box border
            g.fill(cxRender, cyRender, cxRender + cwRender, cyRender + 1, 0xFF00FF00); // Top
            g.fill(cxRender, cyRender + chRender - 1, cxRender + cwRender, cyRender + chRender, 0xFF00FF00); // Bottom
            g.fill(cxRender, cyRender, cxRender + 1, cyRender + chRender, 0xFF00FF00); // Left
            g.fill(cxRender + cwRender - 1, cyRender, cxRender + cwRender, cyRender + chRender, 0xFF00FF00); // Right
        }

        g.drawString(font, "Hold Shift for free-form crop", imgRenderX, imgRenderY - 15, 0xAAAAAA, false);
        g.drawString(font, "Current Crop: " + cropW + "x" + cropH, imgRenderX, imgRenderY + imgRenderH + 5, 0xAAAAAA, false);
    }

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        super.render(g, mouseX, mouseY, partialTick);
    }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        if (button == 0 && previewTexture != null) {
            int boxSize = 256;
            int imgRenderW = imgWidth > imgHeight ? boxSize : (int) ((float) imgWidth / imgHeight * boxSize);
            int imgRenderH = imgWidth > imgHeight ? (int) ((float) imgHeight / imgWidth * boxSize) : boxSize;
            int imgRenderX = width / 2 - 50 - imgRenderW / 2;
            int imgRenderY = height / 2 - imgRenderH / 2;

            if (mouseX >= imgRenderX && mouseX <= imgRenderX + imgRenderW &&
                mouseY >= imgRenderY && mouseY <= imgRenderY + imgRenderH) {
                dragging = true;
                dragStartX = (int) ((mouseX - imgRenderX) / imgRenderW * imgWidth);
                dragStartY = (int) ((mouseY - imgRenderY) / imgRenderH * imgHeight);
                cropX = dragStartX;
                cropY = dragStartY;
                cropW = 0;
                cropH = 0;
                return true;
            }
        }
        return super.mouseClicked(mouseX, mouseY, button);
    }

    @Override
    public boolean mouseDragged(double mouseX, double mouseY, int button, double dragX, double dragY) {
        if (dragging && previewTexture != null) {
            int boxSize = 256;
            int imgRenderW = imgWidth > imgHeight ? boxSize : (int) ((float) imgWidth / imgHeight * boxSize);
            int imgRenderH = imgWidth > imgHeight ? (int) ((float) imgHeight / imgWidth * boxSize) : boxSize;
            int imgRenderX = width / 2 - 50 - imgRenderW / 2;
            int imgRenderY = height / 2 - imgRenderH / 2;

            int currentX = (int) ((mouseX - imgRenderX) / imgRenderW * imgWidth);
            int currentY = (int) ((mouseY - imgRenderY) / imgRenderH * imgHeight);
            
            currentX = Math.max(0, Math.min(imgWidth, currentX));
            currentY = Math.max(0, Math.min(imgHeight, currentY));

            int newW = Math.abs(currentX - dragStartX);
            int newH = Math.abs(currentY - dragStartY);

            if (!hasShiftDown()) {
                // Lock 1:1
                int size = Math.min(newW, newH);
                newW = size;
                newH = size;
            }

            cropX = currentX < dragStartX ? dragStartX - newW : dragStartX;
            cropY = currentY < dragStartY ? dragStartY - newH : dragStartY;
            cropW = newW;
            cropH = newH;
            
            return true;
        }
        return super.mouseDragged(mouseX, mouseY, button, dragX, dragY);
    }

    @Override
    public boolean mouseReleased(double mouseX, double mouseY, int button) {
        if (dragging && button == 0) {
            dragging = false;
            // Validate
            if (cropW <= 0 || cropH <= 0) {
                cropX = 0; cropY = 0; cropW = imgWidth; cropH = imgHeight;
            }
            return true;
        }
        return super.mouseReleased(mouseX, mouseY, button);
    }

    private void finishCrop(int targetSize) {
        try {
            BufferedImage img = ImageIO.read(new File(filePath));
            if (img == null) {
                onCancel.run();
                return;
            }

            // Crop
            BufferedImage cropped = img.getSubimage(cropX, cropY, cropW, cropH);

            // Resize if needed
            BufferedImage finalImg = cropped;
            if (targetSize > 0 && (cropW != targetSize || cropH != targetSize)) {
                finalImg = new BufferedImage(targetSize, targetSize, BufferedImage.TYPE_INT_ARGB);
                Graphics2D g2d = finalImg.createGraphics();
                g2d.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_NEAREST_NEIGHBOR);
                g2d.drawImage(cropped, 0, 0, targetSize, targetSize, null);
                g2d.dispose();
            }

            ByteArrayOutputStream baos = new ByteArrayOutputStream();
            ImageIO.write(finalImg, "png", baos);
            String base64 = Base64.getEncoder().encodeToString(baos.toByteArray());
            
            onConfirm.accept("data:image/png;base64," + base64);
        } catch (Exception e) {
            e.printStackTrace();
            onCancel.run();
        }
    }
}
