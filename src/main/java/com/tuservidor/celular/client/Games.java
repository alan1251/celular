package com.tuservidor.celular.client;

import net.minecraft.client.gui.GuiGraphics;

import java.util.*;

final class Games {
    // Códigos de teclas: flechas 262-265 y W A S D
    private static int direction(int key) {
        return switch (key) {
            case 262, 68 -> 0; // derecha
            case 264, 83 -> 1; // abajo
            case 263, 65 -> 2; // izquierda
            case 265, 87 -> 3; // arriba
            default -> -1;
        };
    }

    static class Snake extends Screens.Base {
        private static final int N = 16, S = 10;
        private final Deque<Integer> body = new ArrayDeque<>();
        private final Random random = new Random();
        private int dir, next, food, ticks;
        private boolean over;

        Snake() {
            super("Viborita");
            reset();
        }

        private void reset() {
            body.clear();
            body.add(8 * N + 4);
            dir = next = 0;
            over = false;
            placeFood();
        }

        private void placeFood() {
            do food = random.nextInt(N * N); while (body.contains(food));
        }

        @Override protected void init() {
            super.init();
            back();
            button("Reiniciar", 108, H - 24, 64, () -> { reset(); setFocused(null); });
        }

        @Override public boolean keyPressed(int key, int scan, int mods) {
            int d = direction(key);
            if (d < 0) return super.keyPressed(key, scan, mods);
            if (d != (dir + 2) % 4) next = d;
            return true;
        }

        @Override public void tick() {
            if (over || ++ticks % 4 != 0) return;
            dir = next;
            int head = body.peekFirst();
            int hx = head % N + (dir == 0 ? 1 : dir == 2 ? -1 : 0);
            int hy = head / N + (dir == 1 ? 1 : dir == 3 ? -1 : 0);
            int cell = hy * N + hx;
            if (hx < 0 || hy < 0 || hx >= N || hy >= N) { over = true; return; }
            if (cell != food) body.removeLast();
            if (body.contains(cell)) { over = true; return; }
            body.addFirst(cell);
            if (cell == food && body.size() < N * N) placeFood();
        }

        private void cell(GuiGraphics g, int c, int color) {
            int cx = x + 10 + c % N * S, cy = y + 22 + c / N * S;
            Ui.round(g, cx, cy, S, S, 3, color);
        }

        @Override void content(GuiGraphics g) {
            for (int i = 0; i < N * N; i++) {
                int cx = x + 10 + i % N * S, cy = y + 22 + i / N * S;
                g.fill(cx, cy, cx + S, cy + S, (i % N + i / N) % 2 == 0 ? 0xFF15152A : 0xFF1C1C36);
            }
            body.forEach(c -> cell(g, c, 0xFF55DD55));
            cell(g, food, 0xFFFF5555);
            text(g, (over ? "¡Perdiste! " : "") + "Puntos: " + (body.size() - 1), 184);
        }
    }

    static class G2048 extends Screens.Base {
        private final int[] b = new int[16];
        private final Random random = new Random();
        private int score;

        G2048() {
            super("2048");
            reset();
        }

        private void reset() {
            Arrays.fill(b, 0);
            score = 0;
            spawn();
            spawn();
        }

        private void spawn() {
            List<Integer> free = new ArrayList<>();
            for (int i = 0; i < 16; i++) if (b[i] == 0) free.add(i);
            if (!free.isEmpty()) b[free.get(random.nextInt(free.size()))] = random.nextInt(10) == 0 ? 4 : 2;
        }

        private static int index(int dir, int line, int i) {
            return switch (dir) {
                case 0 -> line * 4 + 3 - i;
                case 1 -> (3 - i) * 4 + line;
                case 2 -> line * 4 + i;
                default -> i * 4 + line;
            };
        }

        private void move(int dir) {
            boolean moved = false;
            for (int line = 0; line < 4; line++) {
                int[] out = new int[4];
                int n = 0;
                boolean canMerge = false;
                for (int i = 0; i < 4; i++) {
                    int v = b[index(dir, line, i)];
                    if (v == 0) continue;
                    if (canMerge && out[n - 1] == v) {
                        out[n - 1] *= 2;
                        score += out[n - 1];
                        canMerge = false;
                    } else {
                        out[n++] = v;
                        canMerge = true;
                    }
                }
                for (int i = 0; i < 4; i++) {
                    int at = index(dir, line, i);
                    moved |= b[at] != out[i];
                    b[at] = out[i];
                }
            }
            if (moved) spawn();
        }

        @Override protected void init() {
            super.init();
            back();
            button("Reiniciar", 108, H - 24, 64, () -> { reset(); setFocused(null); });
        }

        @Override public boolean keyPressed(int key, int scan, int mods) {
            int d = direction(key);
            if (d < 0) return super.keyPressed(key, scan, mods);
            move(d);
            return true;
        }

        @Override void content(GuiGraphics g) {
            for (int i = 0; i < 16; i++) {
                int cx = x + 10 + i % 4 * 40, cy = y + 22 + i / 4 * 40;
                int level = b[i] == 0 ? 0 : Integer.numberOfTrailingZeros(b[i]);
                Ui.round(g, cx, cy, 38, 38, 6, b[i] == 0 ? 0xFF333344 : 0xFF000000 | 0xEE8833 - level * 0x000A02);
                if (b[i] != 0) g.drawCenteredString(font, String.valueOf(b[i]), cx + 19, cy + 15, 0xFFFFFF);
            }
            text(g, "Puntos: " + score, 185);
        }
    }
}
