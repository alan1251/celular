package com.tuservidor.celular.client;

import com.mojang.authlib.minecraft.MinecraftProfileTexture;
import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.tuservidor.celular.CelularMod;
import com.tuservidor.celular.Net;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.PlayerInfo;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.commands.Commands;
import net.minecraft.resources.ResourceLocation;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RegisterClientCommandsEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.loading.FMLPaths;

import javax.imageio.ImageIO;
import java.awt.Graphics2D;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.lang.reflect.Field;
import java.net.HttpURLConnection;
import java.net.URI;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.*;
import java.util.function.Consumer;

/** Skins propias y carga de imágenes desde un enlace o un archivo. */
@Mod.EventBusSubscriber(modid = CelularMod.ID, value = Dist.CLIENT)
public class Skins {
    record Skin(ResourceLocation texture, boolean slim) { }

    static final Map<String, Skin> skins = new HashMap<>();
    private static final Map<String, Original> originals = new HashMap<>();

    private record Original(PlayerInfo info, ResourceLocation texture, String model) { }

    static Path file() { return FMLPaths.CONFIGDIR.get().resolve("celular_skin.bin"); }

    /** Lee un enlace http(s) o un archivo en otro hilo; avisa en el hilo del juego (null si falla). */
    static void load(String link, Path path, Consumer<BufferedImage> done) {
        Thread t = new Thread(() -> {
            BufferedImage img = null;
            try (InputStream in = path != null ? Files.newInputStream(path) : connect(link)) {
                byte[] raw = in.readNBytes(8_000_001);
                if (raw.length <= 8_000_000) img = Images.decode(raw, 4096);
            } catch (Exception e) {
                img = null;
            }
            BufferedImage result = img;
            Minecraft.getInstance().execute(() -> done.accept(result));
        }, "celular-imagen");
        t.setDaemon(true);
        t.start();
    }

    private static InputStream connect(String link) throws IOException {
        URI uri = URI.create(link);
        if (!"https".equals(uri.getScheme()) && !"http".equals(uri.getScheme())) throw new IOException("enlace");
        HttpURLConnection c = (HttpURLConnection) uri.toURL().openConnection();
        c.setConnectTimeout(8000);
        c.setReadTimeout(8000);
        c.setRequestProperty("User-Agent", "CelularMod/1.0");
        return c.getInputStream();
    }

    /** Valida y envía una skin. Devuelve el mensaje para el jugador. */
    static String use(BufferedImage img, boolean slim) {
        if (img == null) return "No pude abrir esa imagen";
        if (img.getWidth() != 64 || (img.getHeight() != 64 && img.getHeight() != 32))
            return "La skin debe medir 64x64";
        BufferedImage skin = new BufferedImage(64, 64, BufferedImage.TYPE_INT_ARGB);
        Graphics2D g = skin.createGraphics();
        g.drawImage(img, 0, 0, null);
        if (img.getHeight() == 32) { // formato antiguo: copia pierna y brazo
            g.drawImage(img.getSubimage(0, 16, 16, 16), 16, 48, null);
            g.drawImage(img.getSubimage(40, 16, 16, 16), 32, 48, null);
        }
        g.dispose();
        try {
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            out.write(slim ? 1 : 0);
            ImageIO.write(skin, "png", out);
            byte[] data = out.toByteArray();
            if (data.length > 24000) return "Esa skin pesa demasiado";
            Files.write(file(), data);
            Net.toServer(Net.SKIN, "", data);
            return "¡Skin cambiada!";
        } catch (IOException e) {
            return "No se pudo guardar la skin";
        }
    }

    static void clear() {
        try {
            Files.deleteIfExists(file());
        } catch (IOException e) {
            Phone.notice("No se pudo borrar la skin guardada");
        }
        Net.toServer(Net.SKIN, "", new byte[0]);
    }

    static void receive(String name, byte[] data) {
        remove(name);
        if (data.length < 2 || data.length > 24000) return;
        BufferedImage img = Images.decode(Arrays.copyOfRange(data, 1, data.length), 64);
        if (img == null || img.getWidth() != 64 || img.getHeight() != 64) return;
        NativeImage n = new NativeImage(64, 64, false);
        for (int y = 0; y < 64; y++)
            for (int x = 0; x < 64; x++) {
                int c = img.getRGB(x, y);
                // La capa base siempre es opaca; la capa exterior puede ser transparente
                boolean base = (y < 16 && x < 32) || (y >= 16 && y < 32) || (y >= 48 && x >= 16 && x < 48);
                int a = base ? 255 : c >>> 24;
                n.setPixelRGBA(x, y, a << 24 | (c & 0xFF) << 16 | (c & 0xFF00) | (c >> 16 & 0xFF));
            }
        ResourceLocation id = Minecraft.getInstance().getTextureManager().register("celular_skin", new DynamicTexture(n));
        skins.put(name, new Skin(id, data[0] == 1));
    }

    private static void remove(String name) {
        Original o = originals.remove(name);
        if (o != null) {
            Map<MinecraftProfileTexture.Type, ResourceLocation> map = textures(o.info());
            if (o.texture() == null) map.remove(MinecraftProfileTexture.Type.SKIN);
            else map.put(MinecraftProfileTexture.Type.SKIN, o.texture());
            setModel(o.info(), o.model());
        }
        Skin old = skins.remove(name);
        if (old != null) Minecraft.getInstance().getTextureManager().release(old.texture());
    }

    /** Se llama cada tick: Minecraft puede volver a poner la skin original al descargarla. */
    static void apply() {
        var connection = Minecraft.getInstance().getConnection();
        if (connection == null) return;
        skins.forEach((name, skin) -> {
            PlayerInfo info = connection.getPlayerInfo(name);
            if (info == null) return;
            info.getSkinLocation(); // inicia la descarga de la skin original
            var map = textures(info);
            originals.putIfAbsent(name, new Original(info, map.get(MinecraftProfileTexture.Type.SKIN), (String) get(info, String.class)));
            map.put(MinecraftProfileTexture.Type.SKIN, skin.texture());
            setModel(info, skin.slim() ? "slim" : "default");
        });
    }

    static void reset() {
        new ArrayList<>(skins.keySet()).forEach(Skins::remove);
        originals.clear();
    }

    // PlayerInfo no permite cambiar la skin: se busca el campo por su tipo
    private static Field field(Class<?> type) {
        for (Field f : PlayerInfo.class.getDeclaredFields())
            if (f.getType() == type) {
                f.setAccessible(true);
                return f;
            }
        throw new IllegalStateException("PlayerInfo sin campo " + type);
    }

    private static Object get(PlayerInfo info, Class<?> type) {
        try {
            return field(type).get(info);
        } catch (IllegalAccessException e) {
            throw new IllegalStateException(e);
        }
    }

    @SuppressWarnings("unchecked")
    private static Map<MinecraftProfileTexture.Type, ResourceLocation> textures(PlayerInfo info) {
        return (Map<MinecraftProfileTexture.Type, ResourceLocation>) get(info, Map.class);
    }

    private static void setModel(PlayerInfo info, String model) {
        try {
            field(String.class).set(info, model);
        } catch (IllegalAccessException e) {
            throw new IllegalStateException(e);
        }
    }

    /** /skin <enlace> [slim]   y   /skin off */
    @SubscribeEvent
    public static void commands(RegisterClientCommandsEvent e) {
        e.getDispatcher().register(Commands.literal("skin")
                .then(Commands.argument("enlace", StringArgumentType.greedyString()).executes(ctx -> {
                    String[] a = StringArgumentType.getString(ctx, "enlace").trim().split(" ");
                    if (a[0].equalsIgnoreCase("off")) {
                        clear();
                        Phone.notice("Volviste a tu skin original");
                    } else {
                        boolean slim = a.length > 1 && a[1].equalsIgnoreCase("slim");
                        Phone.notice("Descargando skin...");
                        load(a[0], null, img -> Phone.notice(use(img, slim)));
                    }
                    return 1;
                })));
    }
}
