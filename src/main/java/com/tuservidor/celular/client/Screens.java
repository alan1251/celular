package com.tuservidor.celular.client;

import com.tuservidor.celular.Net;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

import java.io.IOException;
import java.net.HttpURLConnection;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.*;
import java.util.stream.Stream;

final class Screens {
    /** Marco del teléfono. Todas las apps heredan de aquí. */
    static class Base extends Screen {
        static final int W = 180, H = 222;
        int x, y;

        Base(String title) { super(Component.literal(title)); }

        @Override protected void init() {
            x = (width - W) / 2;
            y = (height - H - 16) / 2 + 12; // deja lugar para la barra de estado
        }

        Button button(String text, int bx, int by, int w, Runnable action) {
            int color = switch (text) {
                case "Colgar", "Rechazar" -> 0xFFE5484D;
                case "Contestar", "Enviar", "Llamar" -> 0xFF2FA866;
                case "< Inicio" -> 0xFF3A3A55;
                default -> 0xFF5B5BD6;
            };
            return addRenderableWidget(new Ui.Flat(x + bx, y + by, w, 18, text, color, action));
        }

        void back() { button("< Inicio", 8, H - 24, 60, () -> go(new Home())); }

        void go(Screen s) { minecraft.setScreen(s); }

        void text(GuiGraphics g, String s, int ty) {
            g.drawCenteredString(font, s, x + W / 2, y + ty, 0xFFFFFF);
        }

        void content(GuiGraphics g) { }

        @Override public void render(GuiGraphics g, int mx, int my, float pt) {
            renderBackground(g);
            Ui.round(g, x - 7, y - 14, W + 14, H + 20, 16, 0xFF8A8D99);
            Ui.round(g, x - 5, y - 12, W + 10, H + 16, 14, 0xFF0B0B10);
            g.fillGradient(x, y - 2, x + W, y + H, Settings.top(), Settings.bottom());
            Ui.round(g, x, y - 10, W, 16, 8, Settings.top());
            Ui.round(g, x + W / 2 - 22, y - 12, 44, 8, 3, 0xFF0B0B10);
            g.drawString(font, clock(), x + 8, y - 7, 0xFFFFFF);
            g.fill(x + W - 24, y - 6, x + W - 10, y, 0xFFFFFFFF);
            g.fill(x + W - 10, y - 4, x + W - 8, y - 2, 0xFFFFFFFF);
            g.fill(x + W - 23, y - 5, x + W - 14, y - 1, 0xFF2FA866);
            text(g, title.getString(), 7);
            content(g);
            super.render(g, mx, my, pt);
        }

        /** Hora del mundo de Minecraft. */
        net.minecraft.client.gui.Font font() { return font; }

        String clock() {
            long t = (minecraft.level.getDayTime() + 6000) % 24000;
            return String.format("%02d:%02d", t / 1000, t % 1000 * 60 / 1000);
        }

        @Override public boolean isPauseScreen() { return false; }
    }

    static class Home extends Base {
        Home() { super(""); }

        private static int page;

        private void app(int col, int row, String name, int color, String[] art, Runnable action) {
            addRenderableWidget(new Ui.App(x + 12 + col * 60, y + 14 + row * 56, name, color, art, action));
        }

        @Override protected void init() {
            super.init();
            if (page == 0) {
                app(0, 0, "Chats", 0xFF2FA866, Ui.CHAT, () -> go(new Contacts(null)));
                app(1, 0, "Cámara", 0xFF555B6E, Ui.CAMERA, () -> go(new CameraScreen(false)));
                app(2, 0, "Selfie", 0xFFD6409F, Ui.SELFIE, () -> go(new CameraScreen(true)));
                app(0, 1, "Fotos", 0xFFF2A007, Ui.PHOTOS, () -> go(new Gallery()));
                app(1, 1, "Avatar", 0xFF3E8BFF, Ui.USER, () -> go(new Avatar()));
                app(2, 1, "Música", 0xFFE5484D, Ui.MUSIC, () -> go(new Apps.Music()));
                app(0, 2, "Reloj", 0xFF222233, Ui.CLOCK, () -> go(new Apps.Clock()));
                app(1, 2, "Clima", 0xFF2D9CDB, Ui.WEATHER, () -> go(new Apps.Weather()));
                app(2, 2, "Ajustes", 0xFF6B7080, Ui.GEAR, () -> go(new Apps.Options()));
            } else {
                app(0, 0, "Calcu", 0xFFE8702A, Ui.CALC, () -> go(new Apps.Calculator()));
                app(1, 0, "Notas", 0xFFD9A820, Ui.NOTE, () -> go(new Apps.Notes()));
                app(2, 0, "Brújula", 0xFF8A4FD6, Ui.COMPASS, () -> go(new Apps.Compass()));
                app(0, 1, "Viborita", 0xFF1F8A4C, Ui.SNAKE, () -> go(new Games.Snake()));
                app(1, 1, "2048", 0xFFB5651D, Ui.NUM, () -> go(new Games.G2048()));
            }
            button(page == 0 ? "Más >" : "< Volver", 50, H - 24, 80, () -> {
                page = 1 - page;
                rebuildWidgets();
            });
        }

        @Override void content(GuiGraphics g) {
            if (Phone.unread > 0 && page == 0) text(g, "Sin leer: " + Phone.unread, 182);
        }
    }

    /** Si photo no es null, sirve para elegir a quién enviar esa foto. */
    static class Contacts extends Base {
        private final byte[] photo;
        private final List<String> names = new ArrayList<>();
        private int page;

        Contacts(byte[] photo) {
            super(photo == null ? "Contactos" : "Enviar foto a...");
            this.photo = photo;
        }

        @Override protected void init() {
            super.init();
            if (photo == null) Phone.unread = 0;
            names.clear();
            String me = minecraft.player.getGameProfile().getName();
            minecraft.getConnection().getOnlinePlayers().forEach(p -> {
                if (!p.getProfile().getName().equals(me)) names.add(p.getProfile().getName());
            });
            Collections.sort(names);
            page = Math.min(page, Math.max(0, (names.size() - 1) / 6));
            for (int i = 0; i < 6 && page * 6 + i < names.size(); i++) {
                String n = names.get(page * 6 + i);
                button(n, 30, 24 + i * 26, 140, () -> {
                    if (photo == null) go(new Chat(n));
                    else {
                        Net.toServer(Net.PHOTO, n, photo);
                        Phone.addChat(n, "Enviaste una foto");
                        go(new Chat(n));
                    }
                });
            }
            back();
            if (names.size() > 6) button("Más >", 112, H - 24, 60, () -> {
                page = (page + 1) % ((names.size() + 5) / 6);
                rebuildWidgets();
            });
        }

        @Override void content(GuiGraphics g) {
            if (names.isEmpty()) text(g, "No hay otros jugadores", 90);
            for (int i = 0; i < 6 && page * 6 + i < names.size(); i++) {
                Images.Tex a = Phone.avatars.get(names.get(page * 6 + i));
                if (a != null) a.draw(g, x + 8, y + 24 + i * 26, 18, 18);
            }
        }
    }

    static class Chat extends Base {
        private final String name;
        private EditBox input;

        Chat(String name) {
            super(name);
            this.name = name;
        }

        @Override protected void init() {
            super.init();
            input = new EditBox(font, x + 11, y + H - 41, 112, 10, Component.literal("Mensaje"));
            input.setBordered(false);
            input.setMaxLength(200);
            addRenderableWidget(input);
            setInitialFocus(input);
            button("Enviar", 132, H - 46, 42, this::send);
            back();
            button("Llamar", 70, H - 24, 48, () -> Phone.startCall(name, false));
            button("Video", 122, H - 24, 50, () -> Phone.startCall(name, true));
        }

        @Override public void tick() { input.tick(); }

        private void send() {
            String t = input.getValue().trim();
            if (t.isEmpty()) return;
            Net.toServer(Net.MSG, name, t.getBytes(StandardCharsets.UTF_8));
            Phone.addChat(name, "Yo: " + t);
            input.setValue("");
        }

        @Override public boolean keyPressed(int key, int scan, int mods) {
            if (key == 257 || key == 335) { send(); return true; }
            return super.keyPressed(key, scan, mods);
        }

        @Override void content(GuiGraphics g) {
            Ui.round(g, x + 6, y + H - 46, 122, 18, 7, 0xFF15152A);
            Images.Tex a = Phone.avatars.get(name);
            if (a != null) a.draw(g, x + 8, y + 3, 16, 16);
            List<String> all = Phone.chats.getOrDefault(name, List.of());
            int top = y + 22, bottom = y + H - 50;
            for (int i = all.size() - 1; i >= 0; i--) { // del más nuevo hacia arriba
                String m = all.get(i);
                boolean mine = m.startsWith("Yo: "), theirs = m.startsWith(name + ": ");
                if (mine) m = m.substring(4);
                else if (theirs) m = m.substring(name.length() + 2);
                var lines = font.split(Component.literal(m), 118);
                int bw = lines.stream().mapToInt(font::width).max().orElse(0) + 10;
                int bh = lines.size() * 10 + 6;
                bottom -= bh;
                if (bottom < top) break;
                int bx = mine ? x + W - 8 - bw : theirs ? x + 8 : x + (W - bw) / 2;
                Ui.round(g, bx, bottom, bw, bh, 5, mine ? 0xFF2FA866 : theirs ? 0xFF4A4A68 : 0x66000000);
                for (int k = 0; k < lines.size(); k++)
                    g.drawString(font, lines.get(k), bx + 5, bottom + 4 + k * 10, 0xFFFFFF);
                bottom -= 3;
            }
        }
    }

    static class InCall extends Base {
        private Phone.Call shown;

        InCall() { super("Llamada"); }

        @Override protected void init() {
            super.init();
            shown = Phone.call;
            if (shown == Phone.Call.RINGING) {
                button("Contestar", 10, 170, 78, () -> { Phone.accept(); rebuildWidgets(); });
                button("Rechazar", 92, 170, 78, this::end);
                return;
            }
            if (shown == Phone.Call.ACTIVE) {
                button(Voice.muted ? "Activar mic" : "Silenciar", 10, 150, 78, () -> {
                    Voice.muted = !Voice.muted;
                    rebuildWidgets();
                });
                if (Phone.video) button(Phone.camera ? "Apagar cám." : "Encender cám.", 92, 150, 78, () -> {
                    Phone.camera = !Phone.camera;
                    rebuildWidgets();
                });
            }
            button("Colgar", 10, 172, 160, this::end);
            back();
        }

        private void end() {
            Phone.hangup();
            go(new Home());
        }

        @Override public void tick() {
            if (shown != Phone.call) rebuildWidgets();
        }

        @Override void content(GuiGraphics g) {
            text(g, Phone.peer, 22);
            text(g, switch (Phone.call) {
                case CALLING -> "Llamando...";
                case RINGING -> Phone.video ? "Videollamada entrante" : "Llamada entrante";
                case ACTIVE -> "En llamada";
                default -> "Sin llamada";
            }, 34);
            Images.Tex a = Phone.avatars.get(Phone.peer);
            if (Phone.video && Phone.frame != null) Phone.frame.draw(g, x + 10, y + 48, 160, 90);
            else if (a != null) a.draw(g, x + 58, y + 60, 64, 64);
            text(g, Voice.error, 138);
        }
    }

    static class Gallery extends Base {
        private List<Path> photos = new ArrayList<>();
        private int index;
        private Images.Tex shown;

        Gallery() { super("Fotos"); }

        @Override protected void init() {
            super.init();
            try (Stream<Path> s = Files.list(Phone.photoDir())) {
                photos = new ArrayList<>(s.filter(p -> p.toString().endsWith(".jpg"))
                        .sorted(Comparator.reverseOrder()).toList());
            } catch (IOException e) {
                photos = new ArrayList<>();
            }
            button("<", 10, 150, 30, () -> move(-1));
            button(">", 140, 150, 30, () -> move(1));
            button("Compartir", 46, 150, 88, () -> {
                byte[] data = read();
                var img = data == null ? null : Images.decode(data, 4096);
                // Para enviar se achica: los paquetes del juego tienen un límite
                if (img != null) go(new Contacts(Images.jpg(Images.scale(img, 320, img.getHeight() * 320 / img.getWidth()))));
            });
            back();
            load();
        }

        private void move(int d) {
            if (photos.isEmpty()) return;
            index = Math.floorMod(index + d, photos.size());
            load();
        }

        private byte[] read() {
            try {
                return photos.isEmpty() ? null : Files.readAllBytes(photos.get(index));
            } catch (IOException e) {
                return null;
            }
        }

        private void load() {
            if (shown != null) shown.close();
            byte[] data = read();
            shown = data == null ? null : Images.texture(Images.decode(data, 4096));
        }

        @Override void content(GuiGraphics g) {
            if (shown != null) {
                float k = Math.min(160f / shown.w(), 100f / shown.h());
                int w = (int) (shown.w() * k), h = (int) (shown.h() * k);
                shown.draw(g, x + (W - w) / 2, y + 30 + (100 - h) / 2, w, h);
            }
            text(g, photos.isEmpty() ? "Aún no hay fotos" : (index + 1) + " / " + photos.size(), 136);
        }

        @Override public void removed() {
            if (shown != null) shown.close();
            shown = null;
        }
    }

    static class Avatar extends Base {
        private EditBox url;
        private volatile String status = "Pega un enlace PNG o JPG";

        Avatar() { super("Mi avatar"); }

        @Override protected void init() {
            super.init();
            url = new EditBox(font, x + 16, y + 135, 148, 10, Component.literal("URL"));
            url.setBordered(false);
            url.setMaxLength(500);
            setInitialFocus(url);
            addRenderableWidget(url);
            button("Usar este avatar", 10, 154, 160, () -> download(url.getValue().trim()));
            back();
        }

        @Override public void tick() { url.tick(); }

        /** Solo tu PC descarga la URL; a los demás les llega la imagen pequeña. */
        private void download(String link) {
            status = "Descargando...";
            var mc = minecraft;
            Thread t = new Thread(() -> {
                try {
                    URI uri = URI.create(link);
                    if (!"https".equals(uri.getScheme()) && !"http".equals(uri.getScheme()))
                        throw new IOException("enlace");
                    HttpURLConnection c = (HttpURLConnection) uri.toURL().openConnection();
                    c.setConnectTimeout(8000);
                    c.setReadTimeout(8000);
                    c.setRequestProperty("User-Agent", "CelularMod/1.0");
                    byte[] raw;
                    try (var in = c.getInputStream()) {
                        raw = in.readNBytes(5_000_001);
                    }
                    var img = raw.length > 5_000_000 ? null : Images.decode(raw, 4096);
                    if (img == null) throw new IOException("imagen");
                    byte[] small = Images.jpg(Images.scale(img, 64, 64));
                    mc.execute(() -> {
                        try {
                            Files.write(Phone.avatarFile(), small);
                            Net.toServer(Net.AVATAR, "", small);
                            status = "¡Avatar actualizado!";
                        } catch (IOException e) {
                            status = "No se pudo guardar";
                        }
                    });
                } catch (Exception e) {
                    status = "No sirve ese enlace";
                }
            }, "celular-avatar");
            t.setDaemon(true);
            t.start();
        }

        @Override void content(GuiGraphics g) {
            Ui.round(g, x + 10, y + 130, 160, 18, 7, 0xFF15152A);
            Ui.round(g, x + 54, y + 26, 72, 72, 12, 0x66000000);
            Images.Tex a = Phone.avatars.get(minecraft.player.getGameProfile().getName());
            if (a != null) a.draw(g, x + 58, y + 30, 64, 64);
            text(g, status, 110);
        }
    }
}
