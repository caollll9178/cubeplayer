package com.cubeplayer.client.audio;

import com.cubeplayer.CubePlayer;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * 歌词：读取与 mp3 同名的 .lrc 文件，按时间戳给出当前行。
 */
public final class Lyrics {

    private record Line(int ms, String text) {
    }

    private static final Pattern TAG = Pattern.compile("\\[(\\d{1,2}):(\\d{1,2}(?:\\.\\d{1,3})?)\\]");
    private static final List<Line> LINES = new ArrayList<>();

    public static synchronized void load(Path mp3) {
        LINES.clear();
        Path lrc = sibling(mp3, ".lrc");
        if (lrc == null || !Files.isRegularFile(lrc)) {
            return;
        }
        try {
            for (String raw : Files.readAllLines(lrc, StandardCharsets.UTF_8)) {
                parseLine(raw);
            }
            LINES.sort((a, b) -> Integer.compare(a.ms, b.ms));
            CubePlayer.LOGGER.info("[CubePlayer] 已加载歌词 {} 行: {}", LINES.size(), lrc.getFileName());
        } catch (Exception e) {
            CubePlayer.LOGGER.warn("[CubePlayer] 读取歌词失败: {}", lrc, e);
        }
    }

    private static void parseLine(String raw) {
        Matcher m = TAG.matcher(raw);
        List<Integer> times = new ArrayList<>();
        int lastEnd = 0;
        while (m.find()) {
            int min = Integer.parseInt(m.group(1));
            double sec = Double.parseDouble(m.group(2));
            times.add((int) ((min * 60 + sec) * 1000));
            lastEnd = m.end();
        }
        if (times.isEmpty()) {
            return;
        }
        String text = raw.substring(lastEnd).trim();
        for (int t : times) {
            LINES.add(new Line(t, text));
        }
    }

    private static Path sibling(Path mp3, String newExt) {
        String name = mp3.getFileName().toString();
        int dot = name.lastIndexOf('.');
        String base = dot > 0 ? name.substring(0, dot) : name;
        return mp3.resolveSibling(base + newExt);
    }

    public static synchronized void clear() {
        LINES.clear();
    }

    public static synchronized boolean hasLyrics() {
        return !LINES.isEmpty();
    }

    /** 当前时间对应的歌词行，没有则返回空串。 */
    public static synchronized String current(int seconds) {
        int ms = seconds * 1000;
        String result = "";
        for (Line line : LINES) {
            if (line.ms <= ms) {
                result = line.text;
            } else {
                break;
            }
        }
        return result;
    }

    /** 下一句歌词，用于预览。 */
    public static synchronized String next(int seconds) {
        int ms = seconds * 1000;
        for (Line line : LINES) {
            if (line.ms > ms) {
                return line.text;
            }
        }
        return "";
    }

    private Lyrics() {
    }
}
