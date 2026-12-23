package com.cubeplayer.network;

import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.network.PacketDistributor;

/**
 * 客户端 -> 服务端：上报本地播放状态（歌名、进度、音量、是否在放）。
 */
public class MusicSyncC2SPacket {

    private final String track;
    private final int positionMs;
    private final int volume;
    private final boolean playing;

    public MusicSyncC2SPacket(String track, int positionMs, int volume, boolean playing) {
        this.track = track == null ? "" : track;
        this.positionMs = Math.max(0, positionMs);
        this.volume = Math.max(0, Math.min(100, volume));
        this.playing = playing;
    }

    public MusicSyncC2SPacket(FriendlyByteBuf buf) {
        this.track = buf.readUtf(128);
        this.positionMs = buf.readVarInt();
        this.volume = buf.readVarInt();
        this.playing = buf.readBoolean();
    }

    public void encode(FriendlyByteBuf buf) {
        buf.writeUtf(this.track, 128);
        buf.writeVarInt(this.positionMs);
        buf.writeVarInt(this.volume);
        buf.writeBoolean(this.playing);
    }

    /** 服务端收到后转发给附近玩家。 */
    public void handle(ServerPlayer sender) {
        if (sender == null || this.track.isEmpty()) {
            return;
        }
        PacketDistributor.TargetPoint point = new PacketDistributor.TargetPoint(
                sender.getX(), sender.getY(), sender.getZ(), ModNetwork.RADIUS, sender.level().dimension());
        MusicSyncS2CPacket out = new MusicSyncS2CPacket(sender.getUUID(), this.track, this.positionMs,
                this.volume, this.playing, sender.getX(), sender.getY(), sender.getZ());
        ModNetwork.CHANNEL.send(PacketDistributor.NEAR.with(() -> point), out);
    }
}
