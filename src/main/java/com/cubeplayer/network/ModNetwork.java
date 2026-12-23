package com.cubeplayer.network;

import com.cubeplayer.CubePlayer;
import net.minecraft.resources.ResourceLocation;
import net.minecraftforge.network.NetworkDirection;
import net.minecraftforge.network.NetworkRegistry;
import net.minecraftforge.network.simple.SimpleChannel;

/**
 * 网络通道：目前只用来同步“谁在附近放哪首歌/进度/音量”。
 */
public final class ModNetwork {

    /** 附近播放半径（格）。 */
    public static final double RADIUS = 32.0;

    private static final String VERSION = "1";

    public static final SimpleChannel CHANNEL = NetworkRegistry.ChannelBuilder
            .named(ResourceLocation.tryBuild(CubePlayer.MODID, "main"))
            .networkProtocolVersion(() -> VERSION)
            .clientAcceptedVersions(VERSION::equals)
            .serverAcceptedVersions(VERSION::equals)
            .simpleChannel();

    public static void register() {
        int id = 0;
        CHANNEL.messageBuilder(MusicSyncC2SPacket.class, id++, NetworkDirection.PLAY_TO_SERVER)
                .encoder(MusicSyncC2SPacket::encode)
                .decoder(MusicSyncC2SPacket::new)
                .consumerMainThread((msg, ctxSupplier) ->
                        msg.handle(ctxSupplier.get().getSender()))
                .add();
        CHANNEL.messageBuilder(MusicSyncS2CPacket.class, id++, NetworkDirection.PLAY_TO_CLIENT)
                .encoder(MusicSyncS2CPacket::encode)
                .decoder(MusicSyncS2CPacket::new)
                .consumerMainThread((msg, ctxSupplier) -> msg.handle())
                .add();
    }

    private ModNetwork() {
    }
}
