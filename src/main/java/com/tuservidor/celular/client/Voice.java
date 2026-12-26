package com.tuservidor.celular.client;

import com.tuservidor.celular.Net;
import net.minecraft.client.Minecraft;

import javax.sound.sampled.AudioFormat;
import javax.sound.sampled.AudioSystem;
import javax.sound.sampled.SourceDataLine;
import javax.sound.sampled.TargetDataLine;

/** Voz a 8 kHz comprimida con mu-law. El micrófono solo se abre durante una llamada. */
final class Voice {
    private static final AudioFormat FORMAT = new AudioFormat(8000, 16, 1, true, false);
    static volatile boolean muted;
    static String error = "";
    private static volatile boolean running;
    private static SourceDataLine out;

    static void start(String peer) {
        stop();
        muted = false;
        error = "";
        try {
            out = AudioSystem.getSourceDataLine(FORMAT);
            out.open(FORMAT, 8000);
            out.start();
        } catch (Exception e) {
            error = "No hay salida de audio";
        }
        running = true;
        Thread t = new Thread(() -> record(peer), "celular-mic");
        t.setDaemon(true);
        current = t;
        t.start();
    }

    private static void record(String peer) {
        Thread self = Thread.currentThread();
        try (TargetDataLine mic = AudioSystem.getTargetDataLine(FORMAT)) {
            mic.open(FORMAT, 6400);
            mic.start();
            byte[] pcm = new byte[1600]; // 100 ms
            while (running && current == self) {
                int n = mic.read(pcm, 0, pcm.length);
                if (muted || n <= 0) continue;
                byte[] enc = new byte[n / 2];
                for (int i = 0; i < enc.length; i++)
                    enc[i] = encode((short) ((pcm[2 * i] & 0xFF) | pcm[2 * i + 1] << 8));
                Minecraft.getInstance().execute(() -> {
                    if (running && current == self) Net.toServer(Net.AUDIO, peer, enc);
                });
            }
        } catch (Exception e) {
            error = "No se pudo usar el micrófono";
        }
    }

    private static volatile Thread current;

    static void play(byte[] enc) {
        if (out == null || enc.length > 1600) return;
        byte[] pcm = new byte[enc.length * 2];
        for (int i = 0; i < enc.length; i++) {
            short s = decode(enc[i]);
            pcm[2 * i] = (byte) s;
            pcm[2 * i + 1] = (byte) (s >> 8);
        }
        if (out.available() >= pcm.length) out.write(pcm, 0, pcm.length); // nunca bloquea el juego
    }

    static void stop() {
        running = false;
        current = null;
        if (out != null) out.close();
        out = null;
    }

    private static byte encode(short s) {
        int sign = s < 0 ? 0x80 : 0;
        int m = Math.min(Math.abs((int) s), 32635) + 132;
        int exp = 31 - Integer.numberOfLeadingZeros(m) - 7;
        return (byte) ~(sign | exp << 4 | (m >> (exp + 3) & 0x0F));
    }

    private static short decode(byte b) {
        int u = ~b & 0xFF;
        int m = (((u & 0x0F) << 3) + 132) << (u >> 4 & 7);
        return (short) ((u & 0x80) != 0 ? 132 - m : m - 132);
    }
}
