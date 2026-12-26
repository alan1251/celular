package com.tuservidor.celular.client;

import com.tuservidor.celular.CelularMod;
import com.tuservidor.celular.Net;
import net.minecraftforge.client.event.RenderGuiOverlayEvent;
import net.minecraftforge.client.event.RenderHandEvent;
import net.minecraftforge.client.event.ViewportEvent;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.ClientPlayerNetworkEvent;
import net.minecraftforge.client.event.RenderGuiEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.loading.FMLPaths;

import java.awt.image.BufferedImage;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.*;

/** Estado del celular en el cliente. */
@Mod.EventBusSubscriber(modid = CelularMod.ID, value = Dist.CLIENT)
public class Phone {
    enum Call { NONE, CALLING, RINGING, ACTIVE }

    static final Map<String, List<String>> chats = new HashMap<>();
    static final Map<String, Images.Tex> avatars = new HashMap<>();
    static Call call = Call.NONE;
    static String peer = "";
    static boolean video, camera;
    static int unread;
    static Images.Tex frame;

    private static int ticks;
    private static boolean sendFrame;

    public static void open() {
        Minecraft.getInstance().setScreen(call == Call.NONE ? new Apps.Lock() : new Screens.InCall());
    }

    static Path photoDir() { return FMLPaths.GAMEDIR.get().resolve("celular_fotos"); }
    static Path avatarFile() { return FMLPaths.CONFIGDIR.get().resolve("celular_avatar.jpg"); }

    static Path savePhoto(byte[] jpg) {
        try {
            Files.createDirectories(photoDir());
            Path p = photoDir().resolve(System.currentTimeMillis() + ".jpg");
            Files.write(p, jpg);
            return p;
        } catch (IOException e) {
            notice("No se pudo guardar la foto");
            return null;
        }
    }

    static void notice(String text) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player != null) mc.player.displayClientMessage(Component.literal("[Celular] " + text), false);
    }

    private static void beep() {
        if (Settings.silent) return;
        Minecraft.getInstance().getSoundManager()
                .play(SimpleSoundInstance.forUI(SoundEvents.NOTE_BLOCK_BELL.value(), 1.5F));
    }

    static void addChat(String with, String line) {
        List<String> list = chats.computeIfAbsent(with, k -> new ArrayList<>());
        list.add(line);
        if (list.size() > 100) list.remove(0);
    }

    static void startCall(String name, boolean withVideo) {
        call = Call.CALLING;
        peer = name;
        video = withVideo;
        camera = withVideo;
        Net.toServer(Net.CALL, name, new byte[]{(byte) (withVideo ? 1 : 0)});
        Minecraft.getInstance().setScreen(new Screens.InCall());
    }

    static void accept() {
        Net.toServer(Net.ACCEPT, peer, new byte[0]);
        call = Call.ACTIVE;
        camera = video;
        Voice.start(peer);
    }

    static void hangup() {
        Net.toServer(Net.HANGUP, peer, new byte[0]);
        reset();
    }

    private static void reset() {
        Voice.stop();
        call = Call.NONE;
        if (frame != null) frame.close();
        frame = null;
    }

    public static void receive(Net p) {
        Minecraft mc = Minecraft.getInstance();
        String from = p.peer();
        switch (p.type()) {
            case Net.MSG -> {
                String t = new String(p.data(), StandardCharsets.UTF_8);
                if (t.length() > 200) return;
                addChat(from, from + ": " + t);
                unread++;
                notice("Mensaje de " + from + ": " + t);
                beep();
            }
            case Net.PHOTO -> {
                BufferedImage img = Images.decode(p.data(), 640);
                if (img == null) return;
                savePhoto(Images.jpg(img));
                unread++;
                addChat(from, from + " te envió una foto (mira Fotos)");
                notice(from + " te envió una foto");
                beep();
            }
            case Net.CALL -> {
                call = Call.RINGING;
                peer = from;
                video = p.data().length > 0 && p.data()[0] == 1;
                notice((video ? "Videollamada de " : "Llamada de ") + from + ". Abre el celular para contestar.");
            }
            case Net.ACCEPT -> {
                if (call != Call.CALLING || !from.equals(peer)) return;
                call = Call.ACTIVE;
                Voice.start(peer);
            }
            case Net.HANGUP -> {
                if (call == Call.NONE || !from.equalsIgnoreCase(peer)) return;
                reset();
                notice("Llamada con " + from + " terminada u ocupado");
                if (mc.screen instanceof Screens.InCall) mc.setScreen(new Screens.Home());
            }
            case Net.AUDIO -> {
                if (call == Call.ACTIVE && from.equals(peer)) Voice.play(p.data());
            }
            case Net.VIDEO -> {
                if (call != Call.ACTIVE || !from.equals(peer) || !video) return;
                BufferedImage img = Images.decode(p.data(), 320);
                if (img == null) return;
                if (frame != null) frame.close();
                frame = Images.texture(img);
            }
            case Net.SKIN -> Skins.receive(from, p.data());
            case Net.AVATAR -> {
                BufferedImage img = Images.decode(p.data(), 64);
                if (img == null) return;
                Images.Tex old = avatars.put(from, Images.texture(img));
                if (old != null) old.close();
            }
            default -> { }
        }
    }

    /** Se dispara después de dibujar el mundo y antes del HUD: la imagen sale sin menús. */
    @SubscribeEvent
    public static void capture(RenderGuiEvent.Pre e) {
        Minecraft mc = Minecraft.getInstance();
        CameraScreen cam = mc.screen instanceof CameraScreen s ? s : null;
        boolean photo = cam != null && cam.shoot;
        if (!photo && !sendFrame) return;
        BufferedImage full;
        try (var n = Screenshot.takeScreenshot(mc.getMainRenderTarget())) {
            full = Images.fromNative(n);
        }
        if (photo) {
            cam.shoot = false;
            int w = Math.min(1280, full.getWidth());
            BufferedImage shot = cam.finish(Images.scale(full, w, full.getHeight() * w / full.getWidth()));
            if (savePhoto(Images.jpg(shot)) != null) notice("¡Foto guardada!");
        }
        if (sendFrame) {
            sendFrame = false;
            Net.toServer(Net.VIDEO, peer, Images.jpg(Images.scale(full, 160, 90)));
        }
    }

    // Mientras la cámara está abierta no se ven el HUD ni la mano, y funciona el zoom
    @SubscribeEvent
    public static void hideHud(RenderGuiOverlayEvent.Pre e) {
        if (Minecraft.getInstance().screen instanceof CameraScreen) e.setCanceled(true);
    }

    @SubscribeEvent
    public static void hideHand(RenderHandEvent e) {
        if (Minecraft.getInstance().screen instanceof CameraScreen) e.setCanceled(true);
    }

    @SubscribeEvent
    public static void zoom(ViewportEvent.ComputeFov e) {
        if (Minecraft.getInstance().screen instanceof CameraScreen) e.setFOV(e.getFOV() / CameraScreen.zoom);
    }

    @SubscribeEvent
    public static void tick(TickEvent.ClientTickEvent e) {
        if (e.phase != TickEvent.Phase.END) return;
        ticks++;
        Skins.apply();
        if (Apps.Clock.alarm != 0 && System.currentTimeMillis() >= Apps.Clock.alarm) {
            Apps.Clock.alarm = 0;
            notice("¡Se acabó el tiempo!");
            beep();
        }
        if (call == Call.RINGING && ticks % 30 == 0) beep();
        if (call == Call.ACTIVE && video && camera && ticks % 5 == 0) sendFrame = true; // 4 imágenes/s
    }

    @SubscribeEvent
    public static void login(ClientPlayerNetworkEvent.LoggingIn e) {
        try {
            if (Files.exists(avatarFile())) Net.toServer(Net.AVATAR, "", Files.readAllBytes(avatarFile()));
            if (Files.exists(Skins.file())) Net.toServer(Net.SKIN, "", Files.readAllBytes(Skins.file()));
        } catch (IOException ex) {
            notice("No se pudo cargar tu avatar o skin");
        }
    }

    @SubscribeEvent
    public static void logout(ClientPlayerNetworkEvent.LoggingOut e) {
        reset();
        sendFrame = false;
        LinkPlayer.stop();
        Apps.Music.stopDisc();
        chats.clear();
        Skins.reset();
        unread = 0;
        Apps.Clock.alarm = 0;
        avatars.values().forEach(Images.Tex::close);
        avatars.clear();
    }
}
