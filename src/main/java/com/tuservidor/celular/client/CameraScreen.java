package com.tuservidor.celular.client;

import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;

import java.awt.image.BufferedImage;

/** Visor a pantalla completa: arrastra para apuntar, Espacio para disparar. */
final class CameraScreen extends Screen {
    private static final String[] FILTERS = {"Normal", "B/N", "Sepia", "Vívido"};
    private static final int[] TINTS = {0, 0x30808080, 0x38A06A28, 0x14FF3080};
    static int zoom = 1;
    private static int filter;
    private final CameraType before = Minecraft.getInstance().options.getCameraType();
    private boolean selfie;
    private long flash;
    boolean shoot;

    CameraScreen(boolean selfie) {
        super(Component.literal("Cámara"));
        this.selfie = selfie;
        zoom = 1;
    }

    @Override protected void init() {
        applyView();
        int cx = width / 2, by = height - 30;
        add(cx - 150, by, 52, "Zoom " + zoom + "x", () -> zoom = zoom == 4 ? 1 : zoom * 2);
        add(cx - 94, by, 56, FILTERS[filter], () -> filter = (filter + 1) % FILTERS.length);
        add(cx + 38, by, 56, selfie ? "Frontal" : "Trasera", () -> { selfie = !selfie; applyView(); });
        add(cx + 98, by, 52, "Salir", () -> minecraft.setScreen(new Screens.Home()));
        addRenderableWidget(new Ui.Flat(cx - 20, by - 8, 40, 30, "FOTO", 0xFFE5484D, this::shoot));
    }

    private void add(int x, int y, int w, String text, Runnable action) {
        addRenderableWidget(new Ui.Flat(x, y, w, 18, text, 0xAA222230, () -> { action.run(); rebuildWidgets(); }));
    }

    private void applyView() {
        minecraft.options.setCameraType(selfie ? CameraType.THIRD_PERSON_FRONT : CameraType.FIRST_PERSON);
    }

    private void shoot() {
        shoot = true;
        setFocused(null);
    }

    /** Aplica el filtro y avisa que la foto se tomó. */
    BufferedImage finish(BufferedImage img) {
        for (int y = 0; filter != 0 && y < img.getHeight(); y++)
            for (int x = 0; x < img.getWidth(); x++) {
                int c = img.getRGB(x, y);
                int r = c >> 16 & 255, g = c >> 8 & 255, b = c & 255;
                int gray = (r * 30 + g * 59 + b * 11) / 100;
                if (filter == 1) r = g = b = gray;
                else if (filter == 2) { r = gray + 40; g = gray + 18; b = gray - 12; }
                else { r = gray + (r - gray) * 3 / 2; g = gray + (g - gray) * 3 / 2; b = gray + (b - gray) * 3 / 2; }
                img.setRGB(x, y, clamp(r) << 16 | clamp(g) << 8 | clamp(b));
            }
        flash = System.currentTimeMillis();
        minecraft.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.SPYGLASS_USE, 1.6F, 1.0F));
        return img;
    }

    private static int clamp(int v) { return Math.max(0, Math.min(255, v)); }

    @Override public boolean keyPressed(int key, int scan, int mods) {
        if (key == 32) { shoot(); return true; }
        return super.keyPressed(key, scan, mods);
    }

    @Override public boolean mouseDragged(double mx, double my, int button, double dx, double dy) {
        minecraft.player.turn(dx * 3 / zoom, dy * 3 / zoom);
        return true;
    }

    @Override public boolean mouseScrolled(double mx, double my, double delta) {
        zoom = delta > 0 ? Math.min(4, zoom * 2) : Math.max(1, zoom / 2);
        rebuildWidgets();
        return true;
    }

    @Override public void render(GuiGraphics g, int mx, int my, float pt) {
        if (TINTS[filter] != 0) g.fill(0, 0, width, height, TINTS[filter]);
        for (int i = 1; i < 3; i++) { // cuadrícula de tercios
            g.fill(width * i / 3, 0, width * i / 3 + 1, height, 0x55FFFFFF);
            g.fill(0, height * i / 3, width, height * i / 3 + 1, 0x55FFFFFF);
        }
        int cx = width / 2, cy = height / 2;
        for (int sx = -1; sx <= 1; sx += 2)
            for (int sy = -1; sy <= 1; sy += 2) { // marco de enfoque
                g.fill(Math.min(cx + sx * 30, cx + sx * 20), cy + sy * 30, Math.max(cx + sx * 30, cx + sx * 20), cy + sy * 30 + 1, 0xFFFFD60A);
                g.fill(cx + sx * 30, Math.min(cy + sy * 30, cy + sy * 20), cx + sx * 30 + 1, Math.max(cy + sy * 30, cy + sy * 20), 0xFFFFD60A);
            }
        g.fill(0, 0, width, 18, 0x99000000);
        g.fill(0, height - 44, width, height, 0x99000000);
        g.drawCenteredString(font, "Arrastra: apuntar   Rueda: zoom   Espacio: foto", cx, 5, 0xFFFFFF);
        long since = System.currentTimeMillis() - flash;
        if (since < 250) g.fill(0, 0, width, height, (int) (255 - since) << 24 | 0xFFFFFF);
        super.render(g, mx, my, pt);
    }

    @Override public void removed() {
        minecraft.options.setCameraType(before);
        shoot = false;
    }

    @Override public boolean isPauseScreen() { return false; }
}
