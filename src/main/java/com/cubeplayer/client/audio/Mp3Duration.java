package com.cubeplayer.client.audio;

import com.cubeplayer.CubePlayer;

import java.io.BufferedInputStream;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;

/**
 * 粗略读取 mp3 时长：跳过 ID3 标签后按首帧码率估算。
 * 对 CBR 文件基本准确，VBR 文件可能偏差。
 */
public final class Mp3Duration {

    private static final int[] BITRATE_V1_L3 = {0, 32, 40, 48, 56, 64, 80, 96, 112, 128, 160, 192, 224, 256, 320};
    private static final int[] BITRATE_V2_L3 = {0, 8, 16, 24, 32, 40, 48, 56, 64, 80, 96, 112, 128, 144, 160};

    public static int readSeconds(Path file) {
        try {
            long size = Files.size(file);
            try (InputStream raw = Files.newInputStream(file);
                 BufferedInputStream in = new BufferedInputStream(raw)) {

                long id3 = readId3Size(in);
                // 真正跳过 ID3 标签内容，否则会在标签数据里扫到假帧头
                long skip = id3;
                while (skip > 0) {
                    long s = in.skip(skip);
                    if (s <= 0) {
                        skip--;
                    } else {
                        skip -= s;
                    }
                }

                byte[] buf = new byte[8192];
                int n = in.read(buf);
                if (n < 4) {
                    return 0;
                }
                for (int i = 0; i + 3 < n; i++) {
                    if ((buf[i] & 0xFF) != 0xFF || (buf[i + 1] & 0xE0) != 0xE0) {
                        continue;
                    }
                    int b2 = buf[i + 1] & 0xFF;
                    int b3 = buf[i + 2] & 0xFF;
                    int version = (b2 >> 3) & 3;
                    int layer = (b2 >> 1) & 3;
                    int bitrateIndex = (b3 >> 4) & 0xF;
                    int sampleRateIndex = (b3 >> 2) & 3;
                    if (layer != 1 || bitrateIndex == 0 || bitrateIndex == 15 || sampleRateIndex == 3) {
                        continue;
                    }
                    int[] table = version == 3 ? BITRATE_V1_L3 : BITRATE_V2_L3;
                    int kbps = table[bitrateIndex];
                    if (kbps <= 0) {
                        continue;
                    }
                    long dataBytes = size - id3;
                    if (dataBytes <= 0) {
                        return 0;
                    }
                    CubePlayer.LOGGER.info("[CubePlayer] 时长估算: {} kbps, {} 字节", kbps, dataBytes);
                    return (int) (dataBytes * 8L / (kbps * 1000L));
                }
            }
        } catch (Exception e) {
            CubePlayer.LOGGER.warn("[CubePlayer] 读取时长失败: {}", file.getFileName(), e);
        }
        return 0;
    }

    /** 读取 ID3v2 标签总长度（含 10 字节头），没有则返回 0。 */
    private static long readId3Size(BufferedInputStream in) throws Exception {
        byte[] h = new byte[10];
        int read = in.read(h);
        if (read == 10 && h[0] == 'I' && h[1] == 'D' && h[2] == '3') {
            long size = ((long) (h[6] & 0x7F) << 21)
                    | ((long) (h[7] & 0x7F) << 14)
                    | ((long) (h[8] & 0x7F) << 7)
                    | (h[9] & 0x7F);
            return size + 10L;
        }
        return 0L;
    }

    private Mp3Duration() {
    }
}
