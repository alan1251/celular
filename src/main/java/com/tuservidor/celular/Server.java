package com.tuservidor.celular;

import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.event.server.ServerStoppedEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.HashMap;
import java.util.Map;

/** El servidor reenvía todo y controla quién está en llamada con quién. */
@Mod.EventBusSubscriber(modid = CelularMod.ID)
public class Server {
    private static final Map<String, String> ringing = new HashMap<>(); // destino -> quien llama
    private static final Map<String, String> calls = new HashMap<>();   // en ambos sentidos
    private static final Map<String, byte[]> avatars = new HashMap<>();

    private static final Map<String, byte[]> skins = new HashMap<>();

    static void receive(ServerPlayer from, Net p) {
        String me = from.getGameProfile().getName();
        if (p.type() == Net.AVATAR) {
            if (p.data().length > 12000) return;
            avatars.put(me, p.data());
            for (ServerPlayer o : from.server.getPlayerList().getPlayers()) Net.toPlayer(o, Net.AVATAR, me, p.data());
            return;
        }
        if (p.type() == Net.SKIN) {
            if (p.data().length > 24000) return;
            if (p.data().length == 0) skins.remove(me);
            else skins.put(me, p.data());
            for (ServerPlayer o : from.server.getPlayerList().getPlayers()) Net.toPlayer(o, Net.SKIN, me, p.data());
            return;
        }
        if (p.type() == Net.HANGUP) { end(from, me); return; }
        if (!from.getInventory().contains(CelularMod.CELULAR.get().getDefaultInstance())) return;

        ServerPlayer to = from.server.getPlayerList().getPlayerByName(p.peer());
        if (to == null || to == from) {
            if (p.type() == Net.CALL) Net.toPlayer(from, Net.HANGUP, p.peer(), new byte[0]);
            return;
        }
        String other = to.getGameProfile().getName();
        switch (p.type()) {
            case Net.MSG, Net.PHOTO -> Net.toPlayer(to, p.type(), me, p.data());
            case Net.CALL -> {
                if (busy(me) || busy(other)) { Net.toPlayer(from, Net.HANGUP, other, new byte[0]); return; }
                ringing.put(other, me);
                Net.toPlayer(to, Net.CALL, me, p.data());
            }
            case Net.ACCEPT -> {
                if (!ringing.remove(me, other)) return;
                calls.put(me, other);
                calls.put(other, me);
                Net.toPlayer(to, Net.ACCEPT, me, p.data());
            }
            case Net.AUDIO, Net.VIDEO -> {
                if (other.equals(calls.get(me))) Net.toPlayer(to, p.type(), me, p.data());
            }
            default -> { }
        }
    }

    private static boolean busy(String n) {
        return calls.containsKey(n) || ringing.containsKey(n) || ringing.containsValue(n);
    }

    private static void end(ServerPlayer from, String me) {
        String other = calls.remove(me);
        if (other != null) calls.remove(other);
        if (other == null) other = ringing.remove(me);
        if (other == null) {
            for (Map.Entry<String, String> e : ringing.entrySet())
                if (e.getValue().equals(me)) other = e.getKey();
            if (other != null) ringing.remove(other);
        }
        if (other == null) return;
        ServerPlayer o = from.server.getPlayerList().getPlayerByName(other);
        if (o != null) Net.toPlayer(o, Net.HANGUP, me, new byte[0]);
    }

    @SubscribeEvent
    public static void join(PlayerEvent.PlayerLoggedInEvent e) {
        if (e.getEntity() instanceof ServerPlayer p) {
            avatars.forEach((n, d) -> Net.toPlayer(p, Net.AVATAR, n, d));
            skins.forEach((n, d) -> Net.toPlayer(p, Net.SKIN, n, d));
        }
    }

    @SubscribeEvent
    public static void leave(PlayerEvent.PlayerLoggedOutEvent e) {
        if (e.getEntity() instanceof ServerPlayer p) end(p, p.getGameProfile().getName());
    }

    @SubscribeEvent
    public static void stop(ServerStoppedEvent e) {
        ringing.clear();
        calls.clear();
        avatars.clear();
        skins.clear();
    }
}
