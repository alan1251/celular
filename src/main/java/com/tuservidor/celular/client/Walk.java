package com.tuservidor.celular.client;

import com.mojang.blaze3d.platform.InputConstants;
import com.tuservidor.celular.CelularMod;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.player.Input;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.MovementInputUpdateEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/** Permite caminar con el celular abierto, salvo al escribir o jugar. */
@Mod.EventBusSubscriber(modid = CelularMod.ID, value = Dist.CLIENT)
public class Walk {
    private static boolean down(KeyMapping key) {
        var k = key.getKey();
        return k.getType() == InputConstants.Type.KEYSYM && k.getValue() > 0
                && InputConstants.isKeyDown(Minecraft.getInstance().getWindow().getWindow(), k.getValue());
    }

    @SubscribeEvent
    public static void move(MovementInputUpdateEvent e) {
        Minecraft mc = Minecraft.getInstance();
        var screen = mc.screen;
        boolean camera = screen instanceof CameraScreen;
        if (!camera && !(screen instanceof Screens.Base)) return;
        if (screen instanceof Games.Snake || screen instanceof Games.G2048) return;
        if (screen.getFocused() instanceof EditBox) return;

        Input in = e.getInput();
        in.up = down(mc.options.keyUp);
        in.down = down(mc.options.keyDown);
        in.left = down(mc.options.keyLeft);
        in.right = down(mc.options.keyRight);
        in.jumping = !camera && down(mc.options.keyJump); // en la cámara, Espacio saca la foto
        in.shiftKeyDown = down(mc.options.keyShift);
        float speed = in.shiftKeyDown ? 0.3F : 1.0F;
        in.forwardImpulse = ((in.up ? 1 : 0) - (in.down ? 1 : 0)) * speed;
        in.leftImpulse = ((in.left ? 1 : 0) - (in.right ? 1 : 0)) * speed;
        if (in.up && down(mc.options.keySprint)) e.getEntity().setSprinting(true);
    }
}
