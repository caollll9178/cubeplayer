package com.cubeplayer.client.audio;

import net.minecraft.client.Minecraft;

import java.util.UUID;

/**
 * 客户端处理附近的共享播放：按距离衰减音量，本地有同名歌曲才播放。
 */
public final class ClientMusicSync {

    public static void apply(UUID owner, String track, int positionMs, int volume, boolean playing,
                             double x, double y, double z) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || track == null || track.isEmpty()) {
            return;
        }
        if (mc.player.getUUID().equals(owner)) {
            return;
        }
        double radius = com.cubeplayer.network.ModNetwork.RADIUS;
        double distSq = mc.player.distanceToSqr(x, y, z);
        if (distSq > radius * radius) {
            return;
        }
        double factor = 1.0 - Math.sqrt(distSq) / radius;
        if (playing) {
            int scaled = (int) Math.round(volume * Math.max(0.12, factor));
            RemotePlayback.play(track, positionMs, scaled);
        } else {
            RemotePlayback.stop(track);
        }
    }

    private ClientMusicSync() {
    }
}
