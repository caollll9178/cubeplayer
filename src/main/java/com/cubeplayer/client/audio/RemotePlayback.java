package com.cubeplayer.client.audio;

import java.nio.file.Path;

/**
 * 附近的共享播放：用本机的音乐文件播放别人放的歌，音量按距离衰减。
 * 不会把这些播放再转发出去（避免回环）。
 */
public final class RemotePlayback {

    private static int savedVolume = -1;
    private static String currentTrack;

    public static void play(String track, int positionMs, int volume) {
        Path file = find(track);
        if (file == null) {
            return;
        }
        if (savedVolume < 0) {
            savedVolume = MusicPlayer.volume();
        }
        MusicPlayer.setSuppressActivity(true);
        try {
            MusicPlayer.setVolume(Math.max(1, Math.min(100, volume)));
            MusicPlayer.play(file, track, Math.max(0, positionMs));
        } finally {
            MusicPlayer.setSuppressActivity(false);
        }
        currentTrack = track;
    }

    public static void stop(String track) {
        if (currentTrack == null || (track != null && !track.equals(currentTrack))) {
            return;
        }
        MusicPlayer.setSuppressActivity(true);
        try {
            MusicPlayer.stop();
        } finally {
            MusicPlayer.setSuppressActivity(false);
        }
        if (savedVolume >= 0) {
            MusicPlayer.setVolume(savedVolume);
            savedVolume = -1;
        }
        currentTrack = null;
    }

    public static boolean isRemotePlaying() {
        return currentTrack != null;
    }

    private static Path find(String name) {
        for (MusicLibrary.Track track : MusicLibrary.load()) {
            if (track.displayName().equals(name)) {
                return track.path();
            }
        }
        return null;
    }

    private RemotePlayback() {
    }
}
