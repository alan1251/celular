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
            y = (height - H) / 2;
        }

        Button button(String text, int bx, int by, int w, Runnable action) {
            return addRenderableWidget(Button.builder(Component.literal(text), b -> action.run())
                    .bounds(x + bx, y + by, w, 18).build());
        }

        void back() { button("< Inicio", 8, H - 24, 60, () -> go(new Home())); }

        void go(Screen s) { minecraft.setScreen(s); }

        void text(GuiGraphics g, String s, int ty) {
            g.drawCenteredString(font, s, x + W / 2, y + ty, 0xFFFFFF);
        }

        void content(GuiGraphics g) { }

        @Override public void render(GuiGraphics g, int mx, int my, float pt) {
            renderBackground(g);
            g.fill(x - 5, y - 5, x + W + 5, y + H + 5, 0xFF111111);
            g.fill(x, y, x + W, y + H, 0xFF1E3A5F);
            text(g, title.getString(), 6);
            content(g);
            super.render(g, mx, my, pt);
        }

        @Override public boolean isPauseScreen() { return false; }
    }

    static class Home extends Base {
        Home() { super("Mi Celular"); }

        @Override protected void init() {
            super.init();
            button("Contactos", 10, 26, 160, () -> go(new Contacts(null)));
            button("Cámara", 10, 48, 78, () -> Phone.takePhoto(false));
            button("Selfie", 92, 48, 78, () -> Phone.takePhoto(true));
            button("Fotos", 10, 70, 160, () -> go(new Gallery()));
            button("Mi avatar", 10, 92, 160, () -> go(new Avatar()));
            button("Viborita", 10, 122, 78, () -> go(new Games.Snake()));
            button("2048", 92, 122, 78, () -> go(new Games.G2048()));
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
            input = new EditBox(font, x + 8, y + H - 46, 120, 18, Component.literal("Mensaje"));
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
            var lines = new ArrayList<net.minecraft.util.FormattedCharSequence>();
            for (String s : Phone.chats.getOrDefault(name, List.of()))
                lines.addAll(font.split(Component.literal(s), W - 16));
            int from = Math.max(0, lines.size() - 14);
            for (int i = from; i < lines.size(); i++)
                g.drawString(font, lines.get(i), x + 8, y + 22 + (i - from) * 11, 0xFFFFFF);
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
                if (data != null) go(new Contacts(data));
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
            shown = data == null ? null : Images.texture(Images.decode(data, 640));
        }

        @Override void content(GuiGraphics g) {
            if (shown != null) shown.draw(g, x + 10, y + 40, 160, 90);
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
            url = new EditBox(font, x + 10, y + 130, 160, 18, Component.literal("URL"));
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
            Images.Tex a = Phone.avatars.get(minecraft.player.getGameProfile().getName());
            if (a != null) a.draw(g, x + 58, y + 30, 64, 64);
            text(g, status, 110);
        }
    }
}
