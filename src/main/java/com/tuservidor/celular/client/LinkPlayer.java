package com.tuservidor.celular.client;

import com.mojang.blaze3d.audio.OggAudioStream;
import javazoom.jl.decoder.Bitstream;
import javazoom.jl.decoder.Decoder;
import javazoom.jl.decoder.Header;
import javazoom.jl.decoder.SampleBuffer;
import com.mojang.logging.LogUtils;
import net.minecraft.client.Minecraft;
import net.minecraftforge.fml.loading.FMLPaths;
import org.slf4j.Logger;

import javax.sound.sampled.AudioFormat;
import javax.sound.sampled.AudioInputStream;
import javax.sound.sampled.AudioSystem;
import javax.sound.sampled.SourceDataLine;
import java.io.BufferedInputStream;
import java.io.IOException;
import java.net.HttpURLConnection;
import java.net.URI;
import java.nio.ByteBuffer;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.regex.Pattern;

/** Reproduce un enlace directo a MP3, OGG o WAV. Solo lo escucha este jugador. */
final class LinkPlayer {
    private static final Logger LOGGER = LogUtils.getLogger();
    static volatile String status = "Nada sonando";
    static volatile int volume = 6; // 0 a 10
    private static volatile int current;

    private static Path saved() { return FMLPaths.CONFIGDIR.get().resolve("celular_musica.txt"); }

    static String lastLink() {
        try {
            return Files.exists(saved()) ? Files.readString(saved()).trim() : "";
        } catch (IOException e) {
            return "";
        }
    }

    static void stop() {
        current++;
        status = "Nada sonando";
    }

    static void play(String link) {
        int id = ++current;
        status = "Cargando...";
        Thread t = new Thread(() -> run(link, id), "celular-musica");
        t.setDaemon(true);
        t.start();
    }

    private static void run(String link, int id) {
        try {
            HttpURLConnection c = connect(direct(link));
            try (BufferedInputStream in = new BufferedInputStream(c.getInputStream(), 65536)) {
                in.mark(16);
                String head = new String(in.readNBytes(12), "ISO-8859-1");
                in.reset();
                if (head.startsWith("<")) throw new IOException("Es una página, no un audio");
                if (head.length() == 12 && head.substring(4, 8).equals("ftyp"))
                    throw new IOException("M4A/MP4 no sirve, usa MP3");
                Files.writeString(saved(), link);
                if (head.startsWith("OggS")) ogg(in, id);
                else if (head.startsWith("RIFF")) wav(in, id);
                else mp3(in, id);
            }
            if (id == current) status = "Terminó la canción";
        } catch (Throwable e) { // también errores de clases, para que no quede en "Cargando"
            LOGGER.error("No se pudo reproducir {}", link, e);
            if (id != current) return;
            String why = e instanceof IOException && e.getMessage() != null ? e.getMessage()
                    : e.getClass().getSimpleName();
            status = why.length() > 30 ? why.substring(0, 30) : why;
            Minecraft.getInstance().execute(() -> Phone.notice("Música: " + why));
        }
    }

    /** Convierte enlaces para compartir de Dropbox y Drive en descargas directas. */
    private static String direct(String link) {
        link = link.trim().replace(" ", "%20");
        if (link.contains("dropbox.com")) return link.replace("dl=0", "dl=1");
        var drive = Pattern.compile("drive\\.google\\.com/file/d/([\\w-]+)").matcher(link);
        return drive.find() ? "https://drive.google.com/uc?export=download&id=" + drive.group(1) : link;
    }

    /** Sigue las redirecciones, incluso de http a https. */
    private static HttpURLConnection connect(String link) throws IOException {
        URI uri = URI.create(link);
        for (int i = 0; i < 6; i++) {
            if (!"https".equals(uri.getScheme()) && !"http".equals(uri.getScheme()))
                throw new IOException("Enlace no válido");
            if (uri.getHost() != null && (uri.getHost().contains("youtu") || uri.getHost().contains("spotify")))
                throw new IOException("YouTube/Spotify no sirven");
            HttpURLConnection c = (HttpURLConnection) uri.toURL().openConnection();
            c.setConnectTimeout(8000);
            c.setReadTimeout(15000);
            c.setInstanceFollowRedirects(false);
            c.setRequestProperty("User-Agent", "Mozilla/5.0 CelularMod/1.0");
            int code = c.getResponseCode();
            if (code >= 300 && code < 400 && c.getHeaderField("Location") != null) {
                uri = uri.resolve(c.getHeaderField("Location"));
                continue;
            }
            if (code != 200) throw new IOException("El sitio respondió " + code);
            return c;
        }
        throw new IOException("Demasiadas redirecciones");
    }

    private static SourceDataLine open(AudioFormat f) throws Exception {
        SourceDataLine line = AudioSystem.getSourceDataLine(f);
        line.open(f);
        line.start();
        status = "Sonando tu enlace";
        return line;
    }

    /** Escribe PCM de 16 bits aplicando el volumen. */
    private static void write(SourceDataLine line, byte[] pcm, int length) {
        for (int i = 0; i + 1 < length; i += 2) {
            int s = (short) ((pcm[i] & 0xFF) | pcm[i + 1] << 8) * volume / 10;
            pcm[i] = (byte) s;
            pcm[i + 1] = (byte) (s >> 8);
        }
        line.write(pcm, 0, length - length % line.getFormat().getFrameSize());
    }

    private static void mp3(BufferedInputStream in, int id) throws Exception {
        Bitstream stream = new Bitstream(in);
        Decoder decoder = new Decoder();
        SourceDataLine line = null;
        try {
            Header header;
            while (id == current && (header = stream.readFrame()) != null) {
                SampleBuffer out = (SampleBuffer) decoder.decodeFrame(header, stream);
                if (line == null)
                    line = open(new AudioFormat(out.getSampleFrequency(), 16, out.getChannelCount(), true, false));
                byte[] pcm = new byte[out.getBufferLength() * 2];
                for (int i = 0; i < out.getBufferLength(); i++) {
                    pcm[2 * i] = (byte) out.getBuffer()[i];
                    pcm[2 * i + 1] = (byte) (out.getBuffer()[i] >> 8);
                }
                write(line, pcm, pcm.length);
                stream.closeFrame();
            }
            if (line == null && id == current) throw new IOException("Ese archivo no es audio");
        } finally {
            if (line != null) line.close();
        }
    }

    private static void ogg(BufferedInputStream in, int id) throws Exception {
        try (OggAudioStream ogg = new OggAudioStream(in);
             SourceDataLine line = open(ogg.getFormat())) {
            while (id == current) {
                ByteBuffer buf = ogg.read(8192);
                if (!buf.hasRemaining()) break;
                byte[] pcm = new byte[buf.remaining()];
                buf.get(pcm);
                write(line, pcm, pcm.length);
            }
        }
    }

    private static void wav(BufferedInputStream in, int id) throws Exception {
        try (AudioInputStream raw = AudioSystem.getAudioInputStream(in)) {
            AudioFormat f = new AudioFormat(raw.getFormat().getSampleRate(), 16, raw.getFormat().getChannels(), true, false);
            try (AudioInputStream pcm = AudioSystem.getAudioInputStream(f, raw);
                 SourceDataLine line = open(f)) {
                byte[] buf = new byte[8192];
                int n;
                while (id == current && (n = pcm.read(buf)) > 0) write(line, buf, n);
            }
        }
    }
}
