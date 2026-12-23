package com.cubeplayer.client;

import com.cubeplayer.CubePlayer;
import com.cubeplayer.client.audio.MusicPlayer;
import com.cubeplayer.network.MusicSyncC2SPacket;
import com.cubeplayer.network.ModNetwork;
import net.minecraft.client.Minecraft;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.event.lifecycle.FMLClientSetupEvent;

/**
 * 客户端初始化：把本地播放状态上报给服务端，用于附近共享播放。
 */
@Mod.EventBusSubscriber(modid = CubePlayer.MODID, value = Dist.CLIENT, bus = Mod.EventBusSubscriber.Bus.MOD)
public final class ClientMusicSender {

    @SubscribeEvent
    public static void onClientSetup(FMLClientSetupEvent event) {
        com.cubeplayer.client.book.BookLibrary.ensureBundled();
        MusicPlayer.setActivityListener((name, positionMs, playing) -> {
            if (Minecraft.getInstance().getConnection() == null) {
                return;
            }
            ModNetwork.CHANNEL.sendToServer(
                    new MusicSyncC2SPacket(name, positionMs, MusicPlayer.volume(), playing));
        });
    }

    private ClientMusicSender() {
    }
}
