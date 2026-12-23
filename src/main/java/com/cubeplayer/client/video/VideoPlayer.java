package com.cubeplayer.client.video;

import com.cubeplayer.CubePlayer;
import org.jcodec.api.FrameGrab;
import org.jcodec.api.PictureWithMetadata;
import org.jcodec.codecs.aac.AACDecoder;
import org.jcodec.common.AudioCodecMeta;
import org.jcodec.common.DemuxerTrack;
import org.jcodec.common.DemuxerTrackMeta;
import org.jcodec.common.io.NIOUtils;
import org.jcodec.common.io.SeekableByteChannel;
import org.jcodec.common.model.AudioBuffer;
import org.jcodec.common.model.Packet;
import org.jcodec.common.model.Picture;
import org.jcodec.containers.mp4.demuxer.MP4Demuxer;
import org.jcodec.scale.AWTUtil;

import javax.sound.sampled.AudioSystem;
import javax.sound.sampled.SourceDataLine;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.nio.ByteBuffer;
import java.nio.file.Path;
import java.util.List;

/**
 * MP4 播放器：用 jcodec 纯 Java 解码 H.264 画面与 AAC 声音。
 * 画面按帧序号（帧率）计时，保证进度单调；渲染线程从 frame() 取最新一帧。
 */
public final class VideoPlayer {

    /** 解码后画面的最大宽度，超过则等比缩小，降低纹理上传开销。 */
    private static final int MAX_WIDTH = 640;
    /** 解码帧队列：解码线程只解码，颜色转换与缩放由独立线程处理。 */
    private static volatile java.util.concurrent.ArrayBlockingQueue<Picture> frameQueue;

    /** 一帧画面（像素按 ABGR 打包，可直接写入 MC 纹理）。 */
    public record Frame(int[] pixels, int width, int height, long seq) {
    }

    private static volatile Thread videoThread;
    private static volatile Thread audioThread;
    private static volatile Thread convertThread;
    /** 播放代号：每次播放/停止都会自增，旧线程发现代号变化后立即退出。 */
    private static volatile int generation = 0;
    private static volatile boolean paused = false;
    private static volatile boolean active = false;
    private static volatile boolean finished = false;

    private static volatile Frame current;
    private static volatile long seq = 0L;

    private static volatile double position = 0;
    private static volatile double duration = 0;
    private static volatile String error = "";
    private static volatile String name = "";
    private static volatile SourceDataLine line;

    private static volatile Path currentFile;
    private static volatile int volume = 100;

    private VideoPlayer() {
    }

    public static void play(Path file, String displayName) {
        play(file, displayName, 0);
    }

    public static void play(Path file, String displayName, double startSec) {
        stop();
        int gen = ++generation;
        frameQueue = new java.util.concurrent.ArrayBlockingQueue<>(2);
        currentFile = file;
        name = displayName == null ? "" : displayName;
        error = "";
        finished = false;
        paused = false;
        position = startSec;
        duration = 0;
        current = null;
        seq++;
        active = true;

        Thread v = new Thread(() -> runVideo(file, startSec, gen), "CubePlayer-Video");
        v.setDaemon(true);
        videoThread = v;
        v.start();

        Thread c = new Thread(() -> runConvert(gen), "CubePlayer-VideoConvert");
        c.setDaemon(true);
        convertThread = c;
        c.start();

        Thread a = new Thread(() -> runAudio(file, gen), "CubePlayer-VideoAudio");
        a.setDaemon(true);
        audioThread = a;
        a.start();
    }

    /** 重新从指定时间开始播放当前视频。 */
    public static void seek(double sec) {
        Path file = currentFile;
        if (file == null) {
            return;
        }
        play(file, name, Math.max(0, sec));
    }

    public static void stop() {
        generation++;
        paused = false;
        frameQueue = null;
        SourceDataLine l = line;
        line = null;
        if (l != null) {
            try {
                l.stop();
                l.close();
            } catch (Exception ignored) {
                // 忽略关闭异常
            }
        }
        Thread v = videoThread;
        Thread a = audioThread;
        Thread c = convertThread;
        videoThread = null;
        audioThread = null;
        convertThread = null;
        if (v != null) {
            try {
                v.join(600);
            } catch (InterruptedException ignored) {
                Thread.currentThread().interrupt();
            }
        }
        if (c != null) {
            try {
                c.join(300);
            } catch (InterruptedException ignored) {
                Thread.currentThread().interrupt();
            }
        }
        if (a != null) {
            try {
                a.join(300);
            } catch (InterruptedException ignored) {
                Thread.currentThread().interrupt();
            }
        }
        active = false;
        current = null;
        seq++;
    }

    public static void togglePause() {
        paused = !paused;
    }

    public static boolean isPaused() {
        return paused;
    }

    public static boolean isActive() {
        return active;
    }

    public static boolean isFinished() {
        return finished;
    }

    public static Frame frame() {
        return current;
    }

    public static double positionSeconds() {
        return position;
    }

    public static double durationSeconds() {
        return duration;
    }

    public static String errorText() {
        return error;
    }

    public static String currentName() {
        return name;
    }

    public static int volume() {
        return volume;
    }

    public static void setVolume(int value) {
        volume = Math.max(0, Math.min(100, value));
    }

    private static void runVideo(Path file, double startSec, int gen) {
        SeekableByteChannel ch = null;
        try {
            ch = NIOUtils.readableChannel(file.toFile());
            FrameGrab grab = FrameGrab.createFrameGrab(ch);
            double fps = 30;
            if (grab.getVideoTrack() != null && grab.getVideoTrack().getMeta() != null) {
                DemuxerTrackMeta meta = grab.getVideoTrack().getMeta();
                if (gen == generation) {
                    duration = Math.max(duration, meta.getTotalDuration());
                }
                int totalFrames = meta.getTotalFrames();
                if (totalFrames > 0 && meta.getTotalDuration() > 0) {
                    fps = totalFrames / meta.getTotalDuration();
                }
            }
            if (fps < 1 || fps > 240) {
                fps = 30;
            }
            int baseIndex = (int) Math.round(startSec * fps);
            if (startSec > 0.05) {
                grab.seekToSecondPrecise(startSec);
            }

            long base = System.nanoTime();
            long pauseAt = 0;
            int index = 0;
            while (gen == generation) {
                if (paused) {
                    if (pauseAt == 0) {
                        pauseAt = System.nanoTime();
                    }
                    sleep(20);
                    continue;
                }
                if (pauseAt != 0) {
                    base += System.nanoTime() - pauseAt;
                    pauseAt = 0;
                }
                long target = base + (long) (index * 1_000_000_000L / fps);
                long now = System.nanoTime();
                if (now < target) {
                    sleep(Math.min(15L, Math.max(1L, (target - now) / 1_000_000L)));
                    continue;
                }
                PictureWithMetadata pm = grab.getNativeFrameWithMetadata();
                if (pm == null) {
                    break;
                }
                // 解码与颜色转换分开两条线程，解码线程只负责把帧拷贝进队列
                java.util.concurrent.ArrayBlockingQueue<Picture> q = frameQueue;
                if (q != null) {
                    Picture copy = Picture.copyPicture(pm.getPicture());
                    if (!q.offer(copy)) {
                        q.poll();
                        q.offer(copy);
                    }
                }
                index++;
                if (gen == generation) {
                    position = (baseIndex + index) / fps;
                }
            }
            if (gen == generation) {
                finished = true;
            }
        } catch (Throwable t) {
            if (gen == generation) {
                error = t.getMessage() == null ? t.getClass().getSimpleName() : t.getMessage();
                CubePlayer.LOGGER.warn("[CubePlayer] 视频解码失败: {}", file, t);
            }
        } finally {
            if (gen == generation) {
                active = false;
            }
            if (ch != null) {
                try {
                    ch.close();
                } catch (Exception ignored) {
                    // 忽略关闭异常
                }
            }
        }
    }

    /** 用 jcodec 自带的转换器得到正确颜色，再等比缩小成 ABGR 像素。 */
    private static void publish(Picture pic, int gen) {
        BufferedImage full = AWTUtil.toBufferedImage(pic);
        int iw = full.getWidth();
        int ih = full.getHeight();
        if (iw <= 0 || ih <= 0 || gen != generation) {
            return;
        }
        int ow = iw;
        int oh = ih;
        if (iw > MAX_WIDTH) {
            ow = MAX_WIDTH;
            oh = Math.max(1, (int) ((long) ih * MAX_WIDTH / iw));
        }
        int[] src;
        if (ow == iw) {
            src = full.getRGB(0, 0, iw, ih, null, 0, iw);
        } else {
            BufferedImage small = new BufferedImage(ow, oh, BufferedImage.TYPE_INT_RGB);
            Graphics2D g2 = small.createGraphics();
            g2.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR);
            g2.drawImage(full, 0, 0, ow, oh, null);
            g2.dispose();
            src = small.getRGB(0, 0, ow, oh, null, 0, ow);
        }
        int[] px = new int[src.length];
        for (int i = 0; i < src.length; i++) {
            int c = src[i];
            px[i] = (0xFF << 24) | ((c & 0xFF) << 16) | (((c >> 8) & 0xFF) << 8) | ((c >> 16) & 0xFF);
        }
        if (gen != generation) {
            return;
        }
        current = new Frame(px, ow, oh, ++seq);
    }

    /** 颜色转换线程：从队列取帧做 YUV->RGB 与缩放，和 H.264 解码并行。 */
    private static void runConvert(int gen) {
        while (gen == generation) {
            java.util.concurrent.ArrayBlockingQueue<Picture> q = frameQueue;
            if (q == null) {
                sleep(10);
                continue;
            }
            Picture pic;
            try {
                pic = q.poll(50, java.util.concurrent.TimeUnit.MILLISECONDS);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                return;
            }
            if (pic == null || gen != generation) {
                continue;
            }
            try {
                publish(pic, gen);
            } catch (Throwable ignored) {
                // 单帧转换失败不影响后续播放
            }
        }
    }

    private static void runAudio(Path file, int gen) {
        SeekableByteChannel ch = null;
        try {
            ch = NIOUtils.readableChannel(file.toFile());
            MP4Demuxer demuxer = MP4Demuxer.createMP4Demuxer(ch);
            List<DemuxerTrack> audios = demuxer.getAudioTracks();
            if (audios.isEmpty()) {
                return;
            }
            DemuxerTrack track = audios.get(0);
            AudioCodecMeta meta = track.getMeta() == null ? null : track.getMeta().getAudioCodecMeta();
            if (meta == null) {
                return;
            }
            ByteBuffer asc = meta.getCodecPrivate();
            if (asc == null) {
                // 没有编解码私有数据时，按采样率/声道拼一个 AAC-LC 的 AudioSpecificConfig
                int[] rates = {96000, 88200, 64000, 48000, 44100, 32000, 24000, 22050, 16000, 12000, 11025, 8000};
                int rate = meta.getSampleRate() <= 0 ? 44100 : meta.getSampleRate();
                int idx = 4;
                for (int i = 0; i < rates.length; i++) {
                    if (rates[i] == rate) {
                        idx = i;
                        break;
                    }
                }
                int value = (2 << 11) | (idx << 7) | (Math.max(1, meta.getChannelCount()) << 3);
                asc = ByteBuffer.allocate(2);
                asc.put((byte) (value >> 8));
                asc.put((byte) value);
                asc.flip();
            }
            AACDecoder decoder = new AACDecoder(asc.duplicate());
            org.jcodec.common.AudioFormat fmt = meta.getFormat();
            int channels = Math.max(1, fmt.getChannels());
            int rate = fmt.getSampleRate() <= 0 ? 44100 : fmt.getSampleRate();
            SourceDataLine audioLine = AudioSystem.getSourceDataLine(
                    new javax.sound.sampled.AudioFormat(rate, 16, channels, true, false));
            audioLine.open();
            audioLine.start();
            if (gen != generation) {
                audioLine.close();
                return;
            }
            line = audioLine;

            ByteBuffer out = ByteBuffer.allocate(512 * 1024);
            while (gen == generation) {
                if (paused) {
                    sleep(25);
                    continue;
                }
                Packet packet = track.nextFrame();
                if (packet == null) {
                    break;
                }
                out.clear();
                AudioBuffer buf;
                try {
                    buf = decoder.decodeFrame(packet.getData().duplicate(), out);
                } catch (Exception e) {
                    continue;
                }
                if (buf == null) {
                    continue;
                }
                ByteBuffer pcm = buf.getData();
                byte[] bytes = new byte[pcm.remaining()];
                pcm.get(bytes);
                if (buf.getFormat() != null && buf.getFormat().isBigEndian()) {
                    swap16(bytes);
                }
                int vol = volume;
                if (vol < 100) {
                    for (int i = 0; i + 1 < bytes.length; i += 2) {
                        int sample = (short) ((bytes[i] & 0xFF) | (bytes[i + 1] << 8));
                        sample = sample * vol / 100;
                        bytes[i] = (byte) sample;
                        bytes[i + 1] = (byte) (sample >> 8);
                    }
                }
                if (gen != generation) {
                    break;
                }
                audioLine.write(bytes, 0, bytes.length);
            }
        } catch (Throwable t) {
            if (gen == generation) {
                CubePlayer.LOGGER.warn("[CubePlayer] 视频音频解码失败（将静音播放）", t);
            }
        } finally {
            SourceDataLine l = line;
            if (l != null && gen == generation) {
                line = null;
                try {
                    l.stop();
                    l.close();
                } catch (Exception ignored) {
                    // 忽略关闭异常
                }
            }
            if (ch != null) {
                try {
                    ch.close();
                } catch (Exception ignored) {
                    // 忽略关闭异常
                }
            }
        }
    }

    private static void swap16(byte[] bytes) {
        for (int i = 0; i + 1 < bytes.length; i += 2) {
            byte t = bytes[i];
            bytes[i] = bytes[i + 1];
            bytes[i + 1] = t;
        }
    }

    private static void sleep(long ms) {
        try {
            Thread.sleep(ms);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }
}
