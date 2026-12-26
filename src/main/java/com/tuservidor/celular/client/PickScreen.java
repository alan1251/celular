package com.tuservidor.celular.client;

import com.tuservidor.celular.Net;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.network.chat.Component;
import org.lwjgl.util.tinyfd.TinyFileDialogs;

import java.awt.image.BufferedImage;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

/** Elige el avatar o la skin: archivo del PC, arrastrando, o con un enlace. */
final class PickScreen extends Screens.Base {
    private final boolean skin;
    private boolean slim;
    private EditBox url;
    private String status = "O arrastra una imagen aquí";

    PickScreen(boolean skin) {
        super(skin ? "Mi skin" : "Mi avatar");
        this.skin = skin;
    }

    @Override protected void init() {
        super.init();
        String typed = url == null ? "" : url.getValue();
        url = new EditBox(font, x + 16, y + 110, 148, 10, Component.literal("Enlace"));
        url.setBordered(false);
        url.setMaxLength(1000);
        url.setValue(typed);
        addRenderableWidget(url);
        setInitialFocus(url);
        button("Usar enlace", 10, 128, 160, () -> load(url.getValue().trim(), null));
        button("Elegir archivo del PC", 10, 149, 160, this::browse);
        if (skin) {
            button(slim ? "Brazos: finos" : "Brazos: normales", 10, 170, 106, () -> {
                slim = !slim;
                rebuildWidgets();
            });
            button("Quitar", 120, 170, 50, () -> {
                Skins.clear();
                status = "Skin original";
            });
        }
        back();
    }

    private void browse() {
        // Abre el selector del sistema; el juego espera hasta que se cierre
        String chosen = TinyFileDialogs.tinyfd_openFileDialog("Elige una imagen", "", null, null, false);
        if (chosen != null) load(null, Path.of(chosen));
    }

    @Override public void onFilesDrop(List<Path> paths) {
        if (!paths.isEmpty()) load(null, paths.get(0));
    }

    private void load(String link, Path path) {
        status = "Cargando...";
        Skins.load(link, path, this::use);
    }

    private void use(BufferedImage img) {
        if (skin) {
            status = Skins.use(img, slim);
            return;
        }
        if (img == null) {
            status = "No pude abrir esa imagen";
            return;
        }
        byte[] small = Images.jpg(Images.scale(img, 64, 64));
        try {
            Files.write(Phone.avatarFile(), small);
            Net.toServer(Net.AVATAR, "", small);
            status = "¡Avatar actualizado!";
        } catch (IOException e) {
            status = "No se pudo guardar";
        }
    }

    @Override public void tick() { url.tick(); }

    @Override void content(GuiGraphics g) {
        String me = minecraft.player.getGameProfile().getName();
        Ui.round(g, x + 54, y + 20, 72, 72, 12, 0x66000000);
        if (skin) {
            Skins.Skin s = Skins.skins.get(me);
            if (s != null) g.blit(s.texture(), x + 58, y + 24, 64, 64, 8, 8, 8, 8, 64, 64);
        } else {
            Images.Tex a = Phone.avatars.get(me);
            if (a != null) a.draw(g, x + 58, y + 24, 64, 64);
        }
        text(g, status, 96);
        Ui.round(g, x + 10, y + 105, 160, 18, 7, 0xFF15152A);
    }
}
