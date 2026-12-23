package com.cubeplayer.client.web;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * 网页播放时（网易云 / QQ 音乐等）的歌词：
 * 网页里的小脚本每半秒把「播放进度 + 歌名 + 歌手 + 页面上的歌词行」发过来，
 * 有页面歌词就用页面的，没有就按歌名去网易云查 LRC 并按进度对齐。
 */
public final class WebLyrics {

    public record Line(double time, String text) {
    }

    private static final Pattern TIME_TAG = Pattern.compile("\\[(\\d{1,3}):(\\d{1,2})(?:[.:](\\d{1,3}))?]");
    private static final ExecutorService EXEC = Executors.newSingleThreadExecutor(runnable -> {
        Thread thread = new Thread(runnable, "CubePlayer-WebLyrics");
        thread.setDaemon(true);
        return thread;
    });
    private static final Map<String, List<Line>> CACHE = new LinkedHashMap<>(8, 0.75F, true) {
        @Override
        protected boolean removeEldestEntry(Map.Entry<String, List<Line>> eldest) {
            return size() > 16;
        }
    };

    private static List<Line> lines = new ArrayList<>();
    private static String loadedName = "";
    private static String requestedName = "";
    private static String loggedName = "";
    private static String loggedLine = "";
    private static volatile String pageLine = "";
    private static volatile double playTime;
    private static volatile long lastReport;
    private static volatile boolean fetching;

    private WebLyrics() {
    }

    /** 处理网页发来的 cp|进度|歌名|歌手|歌词行。 */
    public static void report(String payload) {
        if (payload == null || !payload.startsWith("cp|")) {
            return;
        }
        String[] parts = payload.split("\\|", 5);
        if (parts.length < 5) {
            return;
        }
        double time;
        try {
            time = Double.parseDouble(parts[1]);
        } catch (NumberFormatException e) {
            return;
        }
        String name = cleanTitle(parts[2]);
        String artist = clean(parts[3]);
        String line = clean(parts[4]);
        playTime = time;
        pageLine = line;
        lastReport = System.currentTimeMillis();
        if (!name.equals(loggedName) || !line.equals(loggedLine)) {
            loggedName = name;
            loggedLine = line;
            com.cubeplayer.CubePlayer.LOGGER.info("[CubePlayer] 网页歌词上报 t={} 歌名={} 歌手={} 行={}",
                    String.format("%.1f", time), name, artist, line);
        }
        if (!name.isEmpty() && !name.equals(loadedName) && !name.equals(requestedName)) {
            requestedName = name;
            startFetch(name, artist);
        }
    }

    /** 是否有可显示的网页歌词。 */
    public static boolean active() {
        if (System.currentTimeMillis() - lastReport > 10000L) {
            return false;
        }
        return !pageLine.isEmpty() || !lines.isEmpty();
    }

    /** 当前应显示的歌词行。 */
    public static String current() {
        if (!pageLine.isEmpty()) {
            return pageLine;
        }
        List<Line> snapshot;
        synchronized (WebLyrics.class) {
            snapshot = lines;
        }
        String found = "";
        for (Line line : snapshot) {
            if (line.time() <= playTime + 0.4D) {
                found = line.text();
            } else {
                break;
            }
        }
        return found;
    }

    public static void reset() {
        synchronized (WebLyrics.class) {
            lines = new ArrayList<>();
            loadedName = "";
            requestedName = "";
        }
        pageLine = "";
        lastReport = 0L;
    }

    private static void startFetch(String name, String artist) {
        if (fetching) {
            return;
        }
        fetching = true;
        EXEC.execute(() -> {
            List<Line> result = new ArrayList<>();
            try {
                List<Line> cached;
                synchronized (WebLyrics.class) {
                    cached = CACHE.get(name);
                }
                if (cached != null) {
                    result = cached;
                } else {
                    String query = artist.isEmpty() ? name : name + " " + artist;
                    String searchUrl = "https://music.163.com/api/search/get/web?s="
                            + URLEncoder.encode(query, StandardCharsets.UTF_8) + "&type=1&limit=3&offset=0";
                    JsonObject root = getJson(searchUrl);
                    if (root.has("result") && root.get("result").isJsonObject()) {
                        JsonObject resultObj = root.getAsJsonObject("result");
                        if (resultObj.has("songs") && resultObj.get("songs").isJsonArray()) {
                            JsonArray songs = resultObj.getAsJsonArray("songs");
                            for (JsonElement element : songs) {
                                long id = element.getAsJsonObject().get("id").getAsLong();
                                JsonObject lyric = getJson("https://music.163.com/api/song/lyric?id=" + id
                                        + "&lv=-1&kv=-1&tv=-1");
                                if (lyric.has("lrc") && lyric.get("lrc").isJsonObject()) {
                                    String text = lyric.getAsJsonObject("lrc").get("lyric").getAsString();
                                    List<Line> parsed = parseLrc(text);
                                    if (!parsed.isEmpty()) {
                                        result = parsed;
                                        break;
                                    }
                                }
                            }
                        }
                    }
                    if (!result.isEmpty()) {
                        synchronized (WebLyrics.class) {
                            CACHE.put(name, result);
                        }
                    }
                }
            } catch (Exception ignored) {
            } finally {
                boolean matched;
                synchronized (WebLyrics.class) {
                    matched = name.equals(requestedName);
                    if (matched) {
                        loadedName = name;
                        lines = result;
                        if (result.isEmpty()) {
                            requestedName = "";
                        }
                    }
                }
                if (!matched) {
                    // 取词期间换歌了：让下一次上报重新触发
                    synchronized (WebLyrics.class) {
                        if (!name.equals(requestedName)) {
                            requestedName = "";
                        }
                    }
                }
                fetching = false;
            }
        });
    }

    private static List<Line> parseLrc(String lrc) {
        List<Line> result = new ArrayList<>();
        if (lrc == null) {
            return result;
        }
        for (String raw : lrc.split("\n")) {
            Matcher matcher = TIME_TAG.matcher(raw);
            List<Double> times = new ArrayList<>();
            int end = 0;
            while (matcher.find()) {
                int minutes = Integer.parseInt(matcher.group(1));
                int seconds = Integer.parseInt(matcher.group(2));
                String fraction = matcher.group(3);
                double millis = 0;
                if (fraction != null) {
                    millis = Integer.parseInt(fraction) / (fraction.length() == 3 ? 1000.0D
                            : fraction.length() == 2 ? 100.0D : 10.0D);
                }
                times.add(minutes * 60.0D + seconds + millis);
                end = matcher.end();
            }
            String text = raw.substring(end).trim();
            if (text.isEmpty() || times.isEmpty()) {
                continue;
            }
            for (double time : times) {
                result.add(new Line(time, text));
            }
        }
        result.sort((a, b) -> Double.compare(a.time(), b.time()));
        return result;
    }

    private static JsonObject getJson(String url) throws Exception {
        HttpURLConnection connection = (HttpURLConnection) new URL(url).openConnection();
        connection.setConnectTimeout(6000);
        connection.setReadTimeout(8000);
        connection.setRequestProperty("User-Agent", "Mozilla/5.0 (Windows NT 10.0; Win64; x64) CubePlayer");
        connection.setRequestProperty("Referer", "https://music.163.com/");
        try (InputStream in = connection.getInputStream()) {
            String text = new String(in.readAllBytes(), StandardCharsets.UTF_8);
            return JsonParser.parseString(text).getAsJsonObject();
        } finally {
            connection.disconnect();
        }
    }

    /** 去掉平台名后缀，避免把站点标题当歌名。 */
    private static String cleanTitle(String raw) {
        String title = clean(raw);
        String[] suffixes = {"- 网易云音乐", "-QQ音乐", "- QQ音乐", "- 酷狗音乐", "- 酷我音乐", "| 网易云音乐"};
        for (String suffix : suffixes) {
            if (title.endsWith(suffix)) {
                title = title.substring(0, title.length() - suffix.length()).trim();
            }
        }
        if (title.equals("网易云音乐") || title.equals("QQ音乐") || title.equals("酷狗音乐")
                || title.equals("酷我音乐")) {
            return "";
        }
        return title;
    }

    private static String clean(String raw) {
        if (raw == null) {
            return "";
        }
        return raw.replace('|', '/').replace("\r", " ").replace("\n", " ").replace("\t", " ").trim();
    }
}
