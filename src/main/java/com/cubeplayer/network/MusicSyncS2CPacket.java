package com.cubeplayer.network;

import net.minecraft.network.FriendlyByteBuf;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.DistExecutor;

import java.util.UUID;

/**
 * 服务端 -> 客户端：附近有人在用 MP3/MP4 放歌。
 */
public class MusicSyncS2CPacket {

    private final UUID owner;
    private final String track;
    private final int positionMs;
    private final int volume;
    private final boolean playing;
    private final double x;
    private final double y;
    private final double z;

    public MusicSyncS2CPacket(UUID owner, String track, int positionMs, int volume, boolean playing,
                              double x, double y, double z) {
        this.owner = owner;
        this.track = track == null ? "" : track;
        this.positionMs = Math.max(0, positionMs);
        this.volume = Math.max(0, Math.min(100, volume));
        this.playing = playing;
        this.x = x;
        this.y = y;
        this.z = z;
    }

    public MusicSyncS2CPacket(FriendlyByteBuf buf) {
        this.owner = buf.readUUID();
        this.track = buf.readUtf(128);
        this.positionMs = buf.readVarInt();
        this.volume = buf.readVarInt();
        this.playing = buf.readBoolean();
        this.x = buf.readDouble();
        this.y = buf.readDouble();
        this.z = buf.readDouble();
    }

    public void encode(FriendlyByteBuf buf) {
        buf.writeUUID(this.owner);
        buf.writeUtf(this.track, 128);
        buf.writeVarInt(this.positionMs);
        buf.writeVarInt(this.volume);
        buf.writeBoolean(this.playing);
        buf.writeDouble(this.x);
        buf.writeDouble(this.y);
        buf.writeDouble(this.z);
    }

    public void handle() {
        DistExecutor.unsafeRunWhenOn(Dist.CLIENT, () -> () -> com.cubeplayer.client.audio.ClientMusicSync.apply(
                this.owner, this.track, this.positionMs, this.volume, this.playing, this.x, this.y, this.z));
    }
}
