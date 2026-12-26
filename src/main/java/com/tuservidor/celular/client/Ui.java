package com.tuservidor.celular.client;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.network.chat.Component;

/** Dibujos y botones con estilo de celular. */
final class Ui {
    /** Rectángulo con esquinas redondeadas. */
    static void round(GuiGraphics g, int x, int y, int w, int h, int r, int color) {
        for (int i = 0; i < r; i++) {
            double dy = r - i - 0.5;
            int in = r - (int) Math.round(Math.sqrt(r * r - dy * dy));
            g.fill(x + in, y + i, x + w - in, y + i + 1, color);
            g.fill(x + in, y + h - i - 1, x + w - in, y + h - i, color);
        }
        g.fill(x, y + r, x + w, y + h - r, color);
    }

    static class Flat extends Button {
        private final int color;

        Flat(int x, int y, int w, int h, String text, int color, Runnable action) {
            super(x, y, w, h, Component.literal(text), b -> action.run(), DEFAULT_NARRATION);
            this.color = color;
        }

        @Override public void renderWidget(GuiGraphics g, int mx, int my, float pt) {
            if (isHoveredOrFocused()) round(g, getX() - 1, getY() - 1, width + 2, height + 2, 7, 0xFFFFFFFF);
            round(g, getX(), getY(), width, height, 6, color);
            g.drawCenteredString(Minecraft.getInstance().font, getMessage(), getX() + width / 2,
                    getY() + (height - 8) / 2, 0xFFFFFF);
        }
    }

    /** Ícono de app: dibujo de 8x8 y nombre debajo. */
    static class App extends Button {
        private final int color;
        private final String[] art;

        App(int x, int y, String text, int color, String[] art, Runnable action) {
            super(x, y, 36, 36, Component.literal(text), b -> action.run(), DEFAULT_NARRATION);
            this.color = color;
            this.art = art;
        }

        @Override public void renderWidget(GuiGraphics g, int mx, int my, float pt) {
            int up = isHoveredOrFocused() ? 2 : 0;
            round(g, getX() + 1, getY() + 2, 36, 36, 9, 0x66000000);
            round(g, getX(), getY() - up, 36, 36, 9, color);
            for (int row = 0; row < 8; row++)
                for (int col = 0; col < 8; col++)
                    if (art[row].charAt(col) == '#') {
                        int px = getX() + 6 + col * 3, py = getY() + 6 - up + row * 3;
                        g.fill(px, py, px + 3, py + 3, 0xFFFFFFFF);
                    }
            g.drawCenteredString(Minecraft.getInstance().font, getMessage(), getX() + 18, getY() + 40, 0xFFFFFF);
        }
    }

    static final String[] CALC = {"########", "#......#", "########", "#.#.#.##", "########", "#.#.#.##", "########", "#.#.#.##"};
    static final String[] NOTE = {".######.", ".#....#.", ".#.##.#.", ".#....#.", ".#.##.#.", ".#....#.", ".######.", "........"};
    static final String[] CLOCK = {"..####..", ".#....#.", "#..#...#", "#..#...#", "#..###.#", "#......#", ".#....#.", "..####.."};
    static final String[] WEATHER = {"....#...", "..#...#.", "...###..", "..##.##.", ".#######", "########", "########", "........"};
    static final String[] COMPASS = {"...##...", "..####..", ".######.", "...##...", "...##...", "...##...", "...##...", "........"};
    static final String[] MUSIC = {"...#####", "...#...#", "...#...#", "...#...#", "...#...#", ".###.###", "####.###", ".##..##."};
    static final String[] GEAR = {"...##...", ".#.##.#.", "..####..", "###..###", "###..###", "..####..", ".#.##.#.", "...##..."};
    static final String[] CHAT = {"........", ".######.", "########", "########", "########", ".######.", ".##.....", ".#......"};
    static final String[] CAMERA = {"........", "..###...", "########", "###..###", "##....##", "###..###", "########", "........"};
    static final String[] SELFIE = {"..####..", ".######.", ".#.##.#.", ".######.", ".#....#.", "..####..", ".######.", "########"};
    static final String[] PHOTOS = {"########", "#......#", "#....#.#", "#......#", "#..#...#", "#.###.##", "########", "########"};
    static final String[] USER = {"...##...", "..####..", "..####..", "...##...", "........", ".######.", "########", "########"};
    static final String[] SNAKE = {"........", ".#####..", ".#......", ".#####..", ".....#..", ".#####..", "........", "......#."};
    static final String[] NUM = {"###..###", "..#..#.#", "###..#.#", "#....#.#", "###..###", "........", "########", "........"};
}
