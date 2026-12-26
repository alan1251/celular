package com.tuservidor.celular.client;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;

import java.math.BigDecimal;
import java.math.MathContext;

final class Apps {
    /** Texto grande centrado. */
    static void big(Screens.Base s, GuiGraphics g, String t, int ty, float size) {
        g.pose().pushPose();
        g.pose().translate(s.x + Screens.Base.W / 2f, s.y + ty, 0);
        g.pose().scale(size, size, 1);
        g.drawCenteredString(s.font(), t, 0, 0, 0xFFFFFF);
        g.pose().popPose();
    }

    static class Lock extends Screens.Base {
        Lock() { super(""); }

        @Override protected void init() {
            super.init();
            button("Desbloquear", 30, 188, 120, () -> go(new Screens.Home()));
        }

        @Override void content(GuiGraphics g) {
            big(this, g, clock(), 30, 4);
            text(g, "Día " + (minecraft.level.getDayTime() / 24000 + 1), 70);
            if (Phone.unread > 0) {
                Ui.round(g, x + 16, y + 100, W - 32, 28, 8, 0x77000000);
                text(g, "Mensajes sin leer: " + Phone.unread, 110);
            }
        }
    }

    static class Calculator extends Screens.Base {
        private static final String[] KEYS = {"C", "+/-", "%", "/", "7", "8", "9", "x",
                "4", "5", "6", "-", "1", "2", "3", "+", "0", ".", "<", "="};
        private String shown = "0", op = "";
        private BigDecimal saved;
        private boolean fresh = true;

        Calculator() { super("Calculadora"); }

        @Override protected void init() {
            super.init();
            for (int i = 0; i < KEYS.length; i++) {
                String k = KEYS[i];
                button(k, 10 + i % 4 * 41, 68 + i / 4 * 22, 37, () -> { press(k); setFocused(null); });
            }
            back();
        }

        private BigDecimal value() {
            try {
                return new BigDecimal(shown);
            } catch (NumberFormatException e) {
                return BigDecimal.ZERO;
            }
        }

        private void solve() {
            if (saved == null || op.isEmpty()) return;
            BigDecimal b = value();
            if (op.equals("/") && b.signum() == 0) {
                shown = "Error";
            } else {
                BigDecimal r = switch (op) {
                    case "+" -> saved.add(b, MathContext.DECIMAL64);
                    case "-" -> saved.subtract(b, MathContext.DECIMAL64);
                    case "x" -> saved.multiply(b, MathContext.DECIMAL64);
                    default -> saved.divide(b, MathContext.DECIMAL64);
                };
                shown = r.signum() == 0 ? "0" : r.stripTrailingZeros().toString();
            }
            saved = null;
            op = "";
            fresh = true;
        }

        private void press(String k) {
            if (k.matches("[0-9.]")) {
                if (fresh) shown = "0";
                fresh = false;
                if (k.equals(".")) {
                    if (!shown.contains(".")) shown += ".";
                } else if (shown.length() < 16) {
                    shown = shown.equals("0") ? k : shown + k;
                }
                return;
            }
            switch (k) {
                case "C" -> { shown = "0"; saved = null; op = ""; fresh = true; }
                case "<" -> { if (!fresh) shown = shown.length() > 1 ? shown.substring(0, shown.length() - 1) : "0"; }
                case "+/-" -> shown = value().negate().toString();
                case "%" -> shown = value().movePointLeft(2).toString();
                case "=" -> solve();
                default -> { solve(); saved = value(); op = k; fresh = true; }
            }
        }

        @Override void content(GuiGraphics g) {
            Ui.round(g, x + 10, y + 24, 160, 38, 8, 0x88000000);
            big(this, g, shown, 35, shown.length() > 12 ? 1 : 2);
        }
    }

    static class Notes extends Screens.Base {
        private EditBox input;

        Notes() { super("Notas"); }

        @Override protected void init() {
            super.init();
            input = new EditBox(font, x + 11, y + H - 41, 112, 10, Component.literal("Nota"));
            input.setBordered(false);
            input.setMaxLength(28);
            addRenderableWidget(input);
            setInitialFocus(input);
            button("Guardar", 130, H - 46, 46, this::add);
            for (int i = 0; i < Settings.notes.size() && i < 6; i++) {
                int at = i;
                button("X", 152, 24 + i * 22, 20, () -> {
                    Settings.notes.remove(at);
                    Settings.save();
                    rebuildWidgets();
                });
            }
            back();
        }

        private void add() {
            String t = input.getValue().trim();
            if (t.isEmpty() || Settings.notes.size() >= 6) return;
            Settings.notes.add(t);
            Settings.save();
            rebuildWidgets();
        }

        @Override public void tick() { input.tick(); }

        @Override public boolean keyPressed(int key, int scan, int mods) {
            if (key == 257 || key == 335) { add(); return true; }
            return super.keyPressed(key, scan, mods);
        }

        @Override void content(GuiGraphics g) {
            Ui.round(g, x + 6, y + H - 46, 122, 18, 7, 0xFF15152A);
            for (int i = 0; i < Settings.notes.size() && i < 6; i++) {
                Ui.round(g, x + 6, y + 24 + i * 22, 142, 18, 5, 0xFFE9C85A);
                g.drawString(font, Settings.notes.get(i), x + 10, y + 29 + i * 22, 0x222222, false);
            }
        }
    }

    static class Clock extends Screens.Base {
        private static long start, total;
        static long alarm;

        Clock() { super("Reloj"); }

        @Override protected void init() {
            super.init();
            button(start == 0 ? "Iniciar" : "Pausar", 10, 96, 78, () -> {
                if (start == 0) start = System.currentTimeMillis();
                else { total += System.currentTimeMillis() - start; start = 0; }
                rebuildWidgets();
            });
            button("A cero", 92, 96, 78, () -> { start = 0; total = 0; rebuildWidgets(); });
            int[] minutes = {1, 5, 10};
            for (int i = 0; i < 3; i++) {
                int m = minutes[i];
                button(m + " min", 10 + i * 55, 162, 50, () -> alarm = System.currentTimeMillis() + m * 60_000L);
            }
            back();
        }

        @Override void content(GuiGraphics g) {
            long t = total + (start == 0 ? 0 : System.currentTimeMillis() - start);
            text(g, "Cronómetro", 30);
            big(this, g, String.format("%02d:%02d.%d", t / 60000, t / 1000 % 60, t / 100 % 10), 56, 3);
            text(g, "Temporizador", 128);
            long left = Math.max(0, alarm - System.currentTimeMillis() + 999) / 1000;
            text(g, alarm == 0 ? "Elige un tiempo" : String.format("%02d:%02d", left / 60, left % 60), 144);
        }
    }

    static class Weather extends Screens.Base {
        Weather() { super("Clima"); }

        @Override protected void init() {
            super.init();
            back();
        }

        @Override void content(GuiGraphics g) {
            var level = minecraft.level;
            BlockPos pos = minecraft.player.blockPosition();
            String sky = level.isThundering() ? "Tormenta" : level.isRaining() ? "Lluvia" : "Despejado";
            big(this, g, sky, 50, 2.5f);
            text(g, "Bioma: " + level.getBiome(pos).unwrapKey().map(k -> k.location().getPath()).orElse("?"), 100);
            text(g, "Día " + (level.getDayTime() / 24000 + 1), 116);
            text(g, "Hora " + clock(), 132);
        }
    }

    static class Compass extends Screens.Base {
        Compass() { super("Brújula"); }

        @Override protected void init() {
            super.init();
            back();
        }

        @Override void content(GuiGraphics g) {
            var p = minecraft.player;
            Ui.round(g, x + 45, y + 30, 90, 90, 45, 0x88000000);
            // La aguja apunta al norte según hacia dónde miras
            double a = Math.toRadians(180 - p.getYRot());
            for (int i = 0; i < 38; i++) {
                int px = x + 90 + (int) Math.round(Math.sin(a) * i);
                int py = y + 75 - (int) Math.round(Math.cos(a) * i);
                g.fill(px - 1, py - 1, px + 2, py + 2, i > 26 ? 0xFFE5484D : 0xFFFFFFFF);
            }
            BlockPos pos = p.blockPosition();
            text(g, "X " + pos.getX() + "   Y " + pos.getY() + "   Z " + pos.getZ(), 136);
            String dir = switch (p.getDirection()) {
                case NORTH -> "Norte";
                case SOUTH -> "Sur";
                case EAST -> "Este";
                default -> "Oeste";
            };
            text(g, "Miras al " + dir, 152);
        }
    }

    static class Music extends Screens.Base {
        private static final String[] NAMES = {"Cat", "Blocks", "Chirp", "Far", "Mall", "Stal"};
        private static final SoundEvent[] SONGS = {SoundEvents.MUSIC_DISC_CAT, SoundEvents.MUSIC_DISC_BLOCKS,
                SoundEvents.MUSIC_DISC_CHIRP, SoundEvents.MUSIC_DISC_FAR, SoundEvents.MUSIC_DISC_MALL,
                SoundEvents.MUSIC_DISC_STAL};
        private static SoundInstance disc;
        private EditBox url;

        Music() { super("Música"); }

        @Override protected void init() {
            super.init();
            url = new EditBox(font, x + 16, y + 39, 148, 10, Component.literal("Enlace"));
            url.setBordered(false);
            url.setMaxLength(1000);
            url.setValue(LinkPlayer.lastLink());
            addRenderableWidget(url);
            button("Reproducir", 10, 56, 100, () -> {
                stopDisc();
                LinkPlayer.play(url.getValue().trim());
            });
            button("Parar", 114, 56, 56, () -> { stopDisc(); LinkPlayer.stop(); });
            button("Vol -", 10, 78, 50, () -> LinkPlayer.volume = Math.max(0, LinkPlayer.volume - 1));
            button("Vol +", 120, 78, 50, () -> LinkPlayer.volume = Math.min(10, LinkPlayer.volume + 1));
            for (int i = 0; i < NAMES.length; i++) {
                int n = i;
                button(NAMES[i], 10 + i % 2 * 82, 122 + i / 2 * 22, 78, () -> {
                    stopDisc();
                    LinkPlayer.stop();
                    disc = SimpleSoundInstance.forUI(SONGS[n], 1.0F, 1.0F);
                    LinkPlayer.status = "Disco: " + NAMES[n];
                    minecraft.getSoundManager().play(disc);
                });
            }
            back();
        }

        static void stopDisc() {
            if (disc != null) net.minecraft.client.Minecraft.getInstance().getSoundManager().stop(disc);
            disc = null;
        }

        @Override public void tick() { url.tick(); }

        @Override void content(GuiGraphics g) {
            text(g, LinkPlayer.status, 22);
            Ui.round(g, x + 10, y + 34, 160, 18, 7, 0xFF15152A);
            text(g, "Volumen " + LinkPlayer.volume, 83);
            text(g, "Discos del juego", 106);
        }
    }

    static class Options extends Screens.Base {
        Options() { super("Ajustes"); }

        @Override protected void init() {
            super.init();
            button("Fondo: " + Settings.NAMES[Settings.wallpaper], 10, 40, 160, () -> {
                Settings.wallpaper = (Settings.wallpaper + 1) % Settings.NAMES.length;
                Settings.save();
                rebuildWidgets();
            });
            button(Settings.silent ? "Modo silencio: SÍ" : "Modo silencio: NO", 10, 66, 160, () -> {
                Settings.silent = !Settings.silent;
                Settings.save();
                rebuildWidgets();
            });
            back();
        }
    }
}
