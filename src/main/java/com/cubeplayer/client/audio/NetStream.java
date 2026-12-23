package com.cubeplayer.client.audio;

import com.cubeplayer.CubePlayer;
import net.minecraftforge.fml.loading.FMLPaths;

import java.io.IOException;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.nio.ByteBuffer;
import java.nio.channels.FileChannel;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.security.MessageDigest;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 在线音频缓存：下载到本地文件，播放时从正在增长的文件里流式读取。
 * 下载完成后再次播放即等同本地文件（可精确拖动进度）。
 */
public final class NetStream {

    private static final Set<String> RUNNING = ConcurrentHashMap.newKeySet();

    public static Path cacheDir() {
        Path dir = FMLPaths.GAMEDIR.get().resolve("cubeplayer").resolve("cache");
        try {
            Files.createDirectories(dir);
        } catch (IOException e) {
            CubePlayer.LOGGER.warn("[CubePlayer] 无法创建缓存目录: {}", dir, e);
        }
        return dir;
    }

    static String key(String url) {
        try {
            MessageDigest md = MessageDigest.getInstance("MD5");
            byte[] hash = md.digest(url.getBytes(StandardCharsets.UTF_8));
            StringBuilder sb = new StringBuilder();
            for (byte b : hash) {
                sb.append(String.format("%02x", b));
            }
            return sb.toString();
        } catch (Exception e) {
            return Integer.toHexString(url.hashCode());
        }
    }

    public static Path cacheFile(String url) {
        return cacheDir().resolve(key(url) + ".mp3");
    }

    private static Path doneFile(String url) {
        return cacheDir().resolve(key(url) + ".done");
    }

    /** 是否已完整下载（可当本地文件播放）。 */
    public static boolean cached(String url) {
        return Files.isRegularFile(doneFile(url)) && Files.isRegularFile(cacheFile(url));
    }

    /** 启动后台下载；同一地址只下一次。 */
    public static void ensureDownload(String url) {
        if (cached(url) || !RUNNING.add(url)) {
            return;
        }
        Thread t = new Thread(() -> {
            Path target = cacheFile(url);
            try {
                HttpURLConnection conn = NetMusic.open(url);
                int code = conn.getResponseCode();
                if (code != 200) {
                    throw new IOException("HTTP " + code);
                }
                long total = conn.getContentLengthLong();
                long written = 0;
                try (InputStream in = conn.getInputStream();
                     java.io.OutputStream out = Files.newOutputStream(target,
                             StandardOpenOption.CREATE, StandardOpenOption.TRUNCATE_EXISTING,
                             StandardOpenOption.WRITE)) {
                    byte[] buf = new byte[16 * 1024];
                    int n;
                    while ((n = in.read(buf)) > 0) {
                        out.write(buf, 0, n);
                        written += n;
                    }
                } finally {
                    conn.disconnect();
                }
                if (total > 0 && written < total - 1024) {
                    throw new IOException("下载不完整: " + written + "/" + total);
                }
                Files.writeString(doneFile(url), Long.toString(written), StandardCharsets.UTF_8);
                int seconds = Mp3Duration.readSeconds(target);
                MusicPlayer.onCacheReady(url, seconds);
                CubePlayer.LOGGER.info("[CubePlayer] 在线音频缓存完成: {}（{} 秒）", url, seconds);
            } catch (Exception e) {
                CubePlayer.LOGGER.warn("[CubePlayer] 在线音频下载失败: {}", url, e);
                try {
                    Files.deleteIfExists(target);
                } catch (IOException ignored) {
                }
            } finally {
                RUNNING.remove(url);
            }
        }, "CubePlayer-NetDl");
        t.setDaemon(true);
        t.start();
    }

    /**
     * 打开播放流：已缓存则直接读本地文件；否则边下边读（读到尚未下载的位置会短暂阻塞）。
     */
    public static InputStream open(String url) throws IOException {
        if (cached(url)) {
            return Files.newInputStream(cacheFile(url));
        }
        ensureDownload(url);
        return new GrowingInput(cacheFile(url), doneFile(url));
    }

    /** 从正在写入的文件里顺序读取；写入完成且读到末尾时返回 -1。 */
    public static final class GrowingInput extends InputStream {
        private final Path done;
        private final FileChannel channel;
        private long position;
        private volatile boolean closed;

        GrowingInput(Path file, Path done) throws IOException {
            this.done = done;
            this.channel = FileChannel.open(file, StandardOpenOption.READ, StandardOpenOption.CREATE);
        }

        @Override
        public int read() throws IOException {
            byte[] one = new byte[1];
            int n = read(one, 0, 1);
            return n < 0 ? -1 : (one[0] & 0xFF);
        }

        @Override
        public int read(byte[] b, int off, int len) throws IOException {
            if (len == 0) {
                return 0;
            }
            int spins = 0;
            while (!closed) {
                long size;
                try {
                    size = channel.size();
                } catch (IOException e) {
                    return -1;
                }
                if (position < size) {
                    int want = (int) Math.min(len, size - position);
                    ByteBuffer buffer = ByteBuffer.wrap(b, off, want);
                    int n = channel.read(buffer, position);
                    if (n > 0) {
                        position += n;
                        return n;
                    }
                } else if (Files.exists(done) || spins > 3000) {
                    return -1;
                }
                try {
                    Thread.sleep(20L);
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                    return -1;
                }
                spins++;
            }
            return -1;
        }

        @Override
        public void close() throws IOException {
            closed = true;
            channel.close();
        }
    }

    private NetStream() {
    }
}
