package com.cubeplayer.client.audio;

import com.cubeplayer.CubePlayer;
import javazoom.jl.decoder.Bitstream;
import javazoom.jl.decoder.Decoder;
import javazoom.jl.decoder.Header;
import javazoom.jl.decoder.SampleBuffer;
import net.minecraft.client.Minecraft;

import javax.sound.sampled.AudioFormat;
import javax.sound.sampled.AudioSystem;
import javax.sound.sampled.SourceDataLine;
import java.io.BufferedInputStream;
import java.nio.file.Files;
import java.nio.file.Path;

/**
 * MP3 播放器：自行解码并写入 SourceDataLine，支持实时音量与进度跳转。
 */
public final class MusicPlayer {

    private static Thread thread;
    private static SourceDataLine line;
    /** 在线播放时的地址；本地文件播放为 null。 */
    private static volatile String streamUrl;
    /** 在线播放时正在读取的增长流，停止时关闭以解除阻塞。 */
    private static volatile NetStream.GrowingInput growingInput;
    private static volatile boolean stopRequested;
    private static volatile boolean playing;
    private static volatile int positionMs;
    private static int seekOffsetMs;
    private static String currentName;
    private static Path lastFile;
    private static String lastName;
    private static int durationSeconds;
    private static int volume = 80;
    private static Runnable onFinished;
    private static boolean manualStop;
    /** 暂停时保留曲目名（界面仍显示正在听的歌）。 */
    private static volatile boolean keepName;

    /** 播放状态变化回调（用于联机同步）。 */
    public interface ActivityListener {
        void onActivity(String name, int positionMs, boolean playing);
    }

    private static volatile ActivityListener activityListener;
    /** 正在应用远程同步时不回调，避免回环。 */
    private static volatile boolean suppressActivity;

    public static void setActivityListener(ActivityListener listener) {
        activityListener = listener;
    }

    public static void setSuppressActivity(boolean suppress) {
        suppressActivity = suppress;
    }

    private static void notifyActivity(String name, int pos, boolean playing) {
        ActivityListener listener = activityListener;
        if (listener != null && !suppressActivity && name != null) {
            listener.onActivity(name, Math.max(0, pos), playing);
        }
    }
    /** 每次播放递增；旧线程结束时若代号不匹配就不再触发“播放结束”，避免跳转后被当成自然播完。 */
    private static volatile int generation;

    public static void play(Path file, String name) {
        play(file, name, 0);
    }

    public static synchronized void play(Path file, String name, int startMs) {
        com.cubeplayer.client.DeviceContext.claim();
        Thread previous = thread;
        requestStop();
        manualStop = false;
        keepName = false;
        // 关键：必须重置，否则新线程一进循环就退出（会导致立刻结束并反复重播）
        stopRequested = false;
        streamUrl = null;
        seekOffsetMs = Math.max(0, startMs);
        positionMs = 0;
        currentName = name;
        lastFile = file;
        lastName = name;
        durationSeconds = Mp3Duration.readSeconds(file);
        Lyrics.load(file);
        CubePlayer.LOGGER.info("[CubePlayer] 开始播放: {}（从 {} 秒）", file.getFileName(), seekOffsetMs / 1000);

        int gen = ++generation;
        Thread t = new Thread(() -> decodeLoop(previous, file, gen), "CubePlayer-MP3");
        t.setDaemon(true);
        thread = t;
        t.start();
        notifyActivity(name, seekOffsetMs, true);
    }

    /** 在线播放：已完整缓存则等同本地文件，否则边下边播。 */
    public static synchronized void playUrl(String name, String url) {
        if (NetStream.cached(url)) {
            play(NetStream.cacheFile(url), name, 0);
            return;
        }
        playStream(name, url, 0);
    }

    private static synchronized void playStream(String name, String url, int startMs) {
        com.cubeplayer.client.DeviceContext.claim();
        Thread previous = thread;
        requestStop();
        manualStop = false;
        keepName = false;
        stopRequested = false;
        seekOffsetMs = Math.max(0, startMs);
        positionMs = 0;
        currentName = name;
        lastFile = null;
        lastName = name;
        streamUrl = url;
        durationSeconds = 0;
        Lyrics.clear();
        CubePlayer.LOGGER.info("[CubePlayer] 在线播放: {}（从 {} 秒）", url, seekOffsetMs / 1000);

        int gen = ++generation;
        Thread t = new Thread(() -> decodeLoopStream(previous, url, gen), "CubePlayer-Stream");
        t.setDaemon(true);
        thread = t;
        t.start();
        notifyActivity(name, seekOffsetMs, true);
    }

    /** 下载完成后更新在线播放的总时长。 */
    static synchronized void onCacheReady(String url, int seconds) {
        if (url != null && url.equals(streamUrl) && seconds > 0) {
            durationSeconds = seconds;
        }
    }

    private static void decodeLoopStream(Thread previous, String url, int gen) {
        if (previous != null) {
            try {
                previous.join(1500L);
            } catch (InterruptedException ignored) {
                Thread.currentThread().interrupt();
            }
        }
        SourceDataLine local = null;
        java.io.InputStream raw = null;
        try {
            raw = NetStream.open(url);
            if (raw instanceof NetStream.GrowingInput g) {
                growingInput = g;
            }
            BufferedInputStream in = new BufferedInputStream(raw);
            Bitstream bitstream = new Bitstream(in);
            Decoder decoder = new Decoder();
            byte[] bytes = null;
            Header header;
            while (!stopRequested && (header = bitstream.readFrame()) != null) {
                SampleBuffer samples = (SampleBuffer) decoder.decodeFrame(header, bitstream);
                int length = samples.getBufferLength();
                short[] buffer = samples.getBuffer();

                if (local == null && positionMs >= seekOffsetMs) {
                    AudioFormat format = new AudioFormat(decoder.getOutputFrequency(), 16,
                            decoder.getOutputChannels(), true, false);
                    local = AudioSystem.getSourceDataLine(format);
                    local.open(format);
                    local.start();
                    synchronized (MusicPlayer.class) {
                        line = local;
                        playing = true;
                    }
                }
                if (local != null) {
                    if (bytes == null || bytes.length < length * 2) {
                        bytes = new byte[length * 2];
                    }
                    float gain = volume / 100.0f;
                    for (int i = 0; i < length; i++) {
                        short s = (short) (buffer[i] * gain);
                        bytes[i * 2] = (byte) s;
                        bytes[i * 2 + 1] = (byte) (s >> 8);
                    }
                    local.write(bytes, 0, length * 2);
                }
                positionMs += (int) header.ms_per_frame();
                bitstream.closeFrame();
            }
            bitstream.close();
        } catch (Exception e) {
            CubePlayer.LOGGER.warn("[CubePlayer] 在线播放失败: {}", url, e);
        } finally {
            playing = false;
            growingInput = null;
            if (raw != null) {
                try {
                    raw.close();
                } catch (Exception ignored) {
                }
            }
            if (local != null) {
                try {
                    local.stop();
                    local.close();
                } catch (Exception ignored) {
                }
            }
            boolean manual;
            boolean stale;
            synchronized (MusicPlayer.class) {
                line = null;
                manual = manualStop;
                stale = gen != generation;
                if (thread == Thread.currentThread() && !keepName) {
                    currentName = null;
                }
            }
            CubePlayer.LOGGER.info("[CubePlayer] 在线播放结束: {}", url);
            if (!manual && !stale) {
                notifyFinished();
            }
        }
    }

    private static void decodeLoop(Thread previous, Path file, int gen) {
        if (previous != null) {
            try {
                previous.join(1500L);
            } catch (InterruptedException ignored) {
                Thread.currentThread().interrupt();
            }
        }
        SourceDataLine local = null;
        try (BufferedInputStream in = new BufferedInputStream(Files.newInputStream(file))) {
            Bitstream bitstream = new Bitstream(in);
            Decoder decoder = new Decoder();
            byte[] bytes = null;
            Header header;
            while (!stopRequested && (header = bitstream.readFrame()) != null) {
                SampleBuffer samples = (SampleBuffer) decoder.decodeFrame(header, bitstream);
                int length = samples.getBufferLength();
                short[] buffer = samples.getBuffer();

                if (local == null && positionMs >= seekOffsetMs) {
                    AudioFormat format = new AudioFormat(decoder.getOutputFrequency(), 16,
                            decoder.getOutputChannels(), true, false);
                    local = AudioSystem.getSourceDataLine(format);
                    local.open(format);
                    local.start();
                    synchronized (MusicPlayer.class) {
                        line = local;
                        playing = true;
                    }
                }
                if (local != null) {
                    if (bytes == null || bytes.length < length * 2) {
                        bytes = new byte[length * 2];
                    }
                    float gain = volume / 100.0f;
                    for (int i = 0; i < length; i++) {
                        short s = (short) (buffer[i] * gain);
                        bytes[i * 2] = (byte) s;
                        bytes[i * 2 + 1] = (byte) (s >> 8);
                    }
                    local.write(bytes, 0, length * 2);
                }
                positionMs += (int) header.ms_per_frame();
                bitstream.closeFrame();
            }
            bitstream.close();
        } catch (Exception e) {
            CubePlayer.LOGGER.warn("[CubePlayer] 播放失败: {}", file.getFileName(), e);
        } finally {
            playing = false;
            if (local != null) {
                try {
                    local.stop();
                    local.close();
                } catch (Exception ignored) {
                }
            }
            boolean manual;
            boolean stale;
            synchronized (MusicPlayer.class) {
                line = null;
                manual = manualStop;
                stale = gen != generation;
                if (thread == Thread.currentThread() && !keepName) {
                    currentName = null;
                }
            }
            CubePlayer.LOGGER.info("[CubePlayer] 播放结束: {}", file.getFileName());
            if (!manual && !stale) {
                notifyFinished();
            }
        }
    }

    private static void notifyFinished() {
        Runnable cb = onFinished;
        if (cb != null) {
            Minecraft.getInstance().execute(cb);
        }
    }

    private static void requestStop() {
        stopRequested = true;
        NetStream.GrowingInput g = growingInput;
        growingInput = null;
        if (g != null) {
            try {
                g.close();
            } catch (Exception ignored) {
            }
        }
        SourceDataLine l = line;
        line = null;
        playing = false;
        if (l != null) {
            try {
                l.stop();
                l.flush();
                l.close();
            } catch (Exception ignored) {
            }
        }
    }

    public static synchronized void stop() {
        manualStop = true;
        keepName = false;
        generation++;
        requestStop();
        currentName = null;
        String stoppedName = lastName;
        int stoppedPos = positionMs;
        lastFile = null;
        lastName = null;
        streamUrl = null;
        positionMs = 0;
        durationSeconds = 0;
        Lyrics.clear();
        notifyActivity(stoppedName, stoppedPos, false);
    }

    /** 暂停：保留当前曲目与进度，之后可继续播放。 */
    public static synchronized void pause() {
        manualStop = true;
        keepName = true;
        generation++;
        requestStop();
        notifyActivity(lastName, positionMs, false);
        // 保留 lastFile / lastName / positionMs，供 resume 使用
    }

    /** 从上次暂停的位置继续播放；没有可继续的曲目时返回 false。 */
    public static synchronized boolean resume() {
        if (lastFile == null) {
            if (streamUrl == null) {
                return false;
            }
            resumeStream(Math.max(0, positionMs - 200));
            return true;
        }
        int start = Math.max(0, positionMs - 200);
        play(lastFile, lastName, start);
        return true;
    }

    /** 跳到指定秒数并继续播放。 */
    public static synchronized void seek(int seconds) {
        if (lastFile != null) {
            play(lastFile, lastName, Math.max(0, seconds) * 1000);
            return;
        }
        if (streamUrl != null) {
            resumeStream(Math.max(0, seconds) * 1000);
        }
    }

    /** 在线歌曲：已缓存就用本地文件（可精确跳转），否则重新拉流并快速跳过前面的帧。 */
    private static void resumeStream(int startMs) {
        if (NetStream.cached(streamUrl)) {
            Path file = NetStream.cacheFile(streamUrl);
            play(file, lastName, startMs);
        } else {
            playStream(lastName, streamUrl, startMs);
        }
    }

    /** 当前播放位置（秒）。 */
    public static int elapsedSeconds() {
        return Math.max(0, positionMs / 1000);
    }

    public static boolean isPlaying() {
        return playing;
    }

    public static synchronized String currentName() {
        return currentName;
    }

    public static synchronized int durationSeconds() {
        return durationSeconds;
    }

    public static synchronized int volume() {
        return volume;
    }

    public static synchronized void setVolume(int value) {
        volume = Math.max(0, Math.min(100, value));
    }

    public static synchronized void setOnFinished(Runnable callback) {
        onFinished = callback;
    }

    private MusicPlayer() {
    }
}
