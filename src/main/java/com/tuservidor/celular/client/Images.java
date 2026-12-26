package com.tuservidor.celular.client;

import com.mojang.blaze3d.platform.NativeImage;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.resources.ResourceLocation;

import javax.imageio.ImageIO;
import javax.imageio.ImageReader;
import javax.imageio.stream.ImageInputStream;
import java.awt.Graphics2D;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.util.Iterator;

final class Images {
    /** Textura lista para dibujar. Llamar close() al descartarla. */
    record Tex(ResourceLocation id, int w, int h) {
        void draw(GuiGraphics g, int x, int y, int dw, int dh) {
            g.blit(id, x, y, dw, dh, 0, 0, w, h, w, h);
        }
        void close() { Minecraft.getInstance().getTextureManager().release(id); }
    }

    static BufferedImage scale(BufferedImage src, int w, int h) {
        BufferedImage out = new BufferedImage(w, h, BufferedImage.TYPE_INT_RGB);
        Graphics2D g = out.createGraphics();
        g.drawImage(src, 0, 0, w, h, null);
        g.dispose();
        return out;
    }

    static byte[] jpg(BufferedImage img) {
        try {
            ByteArrayOutputStream o = new ByteArrayOutputStream();
            ImageIO.write(img, "jpg", o);
            return o.toByteArray();
        } catch (IOException e) {
            return new byte[0];
        }
    }

    /** Devuelve null si no es una imagen o es demasiado grande. */
    static BufferedImage decode(byte[] data, int maxSide) {
        try (ImageInputStream in = ImageIO.createImageInputStream(new ByteArrayInputStream(data))) {
            Iterator<ImageReader> it = ImageIO.getImageReaders(in);
            if (!it.hasNext()) return null;
            ImageReader r = it.next();
            try {
                r.setInput(in);
                if (r.getWidth(0) > maxSide || r.getHeight(0) > maxSide) return null;
                return r.read(0);
            } finally {
                r.dispose();
            }
        } catch (Exception e) {
            return null;
        }
    }

    static BufferedImage fromNative(NativeImage n) {
        BufferedImage img = new BufferedImage(n.getWidth(), n.getHeight(), BufferedImage.TYPE_INT_RGB);
        for (int y = 0; y < n.getHeight(); y++)
            for (int x = 0; x < n.getWidth(); x++) {
                int c = n.getPixelRGBA(x, y); // formato ABGR
                img.setRGB(x, y, (c & 0xFF) << 16 | (c & 0xFF00) | (c >> 16 & 0xFF));
            }
        return img;
    }

    static Tex texture(BufferedImage img) {
        if (img == null) return null;
        NativeImage n = new NativeImage(img.getWidth(), img.getHeight(), false);
        for (int y = 0; y < img.getHeight(); y++)
            for (int x = 0; x < img.getWidth(); x++) {
                int c = img.getRGB(x, y);
                n.setPixelRGBA(x, y, 0xFF000000 | (c & 0xFF) << 16 | (c & 0xFF00) | (c >> 16 & 0xFF));
            }
        ResourceLocation id = Minecraft.getInstance().getTextureManager().register("celular", new DynamicTexture(n));
        return new Tex(id, img.getWidth(), img.getHeight());
    }
}
