package com.tuservidor.celular;

import com.tuservidor.celular.client.Phone;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.DistExecutor;
import net.minecraftforge.network.NetworkEvent;
import net.minecraftforge.network.NetworkRegistry;
import net.minecraftforge.network.PacketDistributor;
import net.minecraftforge.network.simple.SimpleChannel;

import java.util.function.Supplier;

/** Un solo paquete: tipo, nombre del otro jugador y datos. */
public record Net(byte type, String peer, byte[] data) {
    public static final byte MSG = 0, CALL = 1, ACCEPT = 2, HANGUP = 3, AUDIO = 4, VIDEO = 5, PHOTO = 6, AVATAR = 7, SKIN = 8;
    /** Minecraft limita los paquetes del cliente a 32767 bytes. */
    public static final int MAX = 30000;

    private static final SimpleChannel CHANNEL = NetworkRegistry.newSimpleChannel(
            new ResourceLocation(CelularMod.ID, "main"), () -> "1", "1"::equals, "1"::equals);

    static void register() {
        CHANNEL.registerMessage(0, Net.class, Net::write, Net::read, Net::handle);
    }

    private void write(FriendlyByteBuf b) {
        b.writeByte(type);
        b.writeUtf(peer, 16);
        b.writeByteArray(data);
    }

    private static Net read(FriendlyByteBuf b) {
        return new Net(b.readByte(), b.readUtf(16), b.readByteArray(MAX));
    }

    private void handle(Supplier<NetworkEvent.Context> sup) {
        NetworkEvent.Context ctx = sup.get();
        ServerPlayer sender = ctx.getSender();
        ctx.enqueueWork(() -> {
            if (sender != null) Server.receive(sender, this);
            else DistExecutor.unsafeRunWhenOn(Dist.CLIENT, () -> () -> Phone.receive(this));
        });
        ctx.setPacketHandled(true);
    }

    public static void toServer(byte type, String peer, byte[] data) {
        if (data.length <= MAX) CHANNEL.sendToServer(new Net(type, peer, data));
    }

    static void toPlayer(ServerPlayer p, byte type, String peer, byte[] data) {
        CHANNEL.send(PacketDistributor.PLAYER.with(() -> p), new Net(type, peer, data));
    }
}
