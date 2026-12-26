package com.tuservidor.celular.client;

import net.minecraftforge.fml.loading.FMLPaths;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

/** Ajustes y notas que se guardan en la carpeta config. */
final class Settings {
    static final String[] NAMES = {"Noche", "Atardecer", "Bosque", "Rosa", "Negro"};
    private static final int[][] COLORS = {
            {0xFF2B2158, 0xFF12486B}, {0xFF5A1E4A, 0xFFB0522A}, {0xFF123524, 0xFF2E6B45},
            {0xFF7A2E5C, 0xFFC2628F}, {0xFF101014, 0xFF23232B}};
    static int wallpaper;
    static boolean silent;
    static final List<String> notes = new ArrayList<>();

    static int top() { return COLORS[wallpaper][0]; }
    static int bottom() { return COLORS[wallpaper][1]; }

    private static Path file(String name) { return FMLPaths.CONFIGDIR.get().resolve(name); }

    static {
        try {
            if (Files.exists(file("celular_ajustes.txt"))) {
                String[] v = Files.readString(file("celular_ajustes.txt")).trim().split(",");
                wallpaper = Math.floorMod(Integer.parseInt(v[0]), COLORS.length);
                silent = Boolean.parseBoolean(v[1]);
            }
            if (Files.exists(file("celular_notas.txt")))
                notes.addAll(Files.readAllLines(file("celular_notas.txt"), StandardCharsets.UTF_8));
        } catch (IOException | RuntimeException e) {
            Phone.notice("No se pudieron leer los ajustes");
        }
    }

    static void save() {
        try {
            Files.writeString(file("celular_ajustes.txt"), wallpaper + "," + silent);
            Files.write(file("celular_notas.txt"), notes, StandardCharsets.UTF_8);
        } catch (IOException e) {
            Phone.notice("No se pudo guardar");
        }
    }
}
