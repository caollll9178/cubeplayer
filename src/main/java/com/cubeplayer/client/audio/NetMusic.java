package com.cubeplayer.client.audio;

import com.cubeplayer.CubePlayer;
import net.minecraftforge.fml.loading.FMLPaths;

import java.io.IOException;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * 网络音乐收藏：保存用户添加的 mp3 直链 / M3U 播放列表条目。
 * 存储文件：<配置目录>/cubeplayer/network.txt，每行「显示名<TAB>地址」。
 */
public final class NetMusic {

    /** 一条网络音乐。 */
    public record Entry(String name, String url) {
    }

    public static Path storeFile() {
        Path dir = FMLPaths.CONFIGDIR.get().resolve("cubeplayer");
        try {
            Files.createDirectories(dir);
        } catch (IOException e) {
            CubePlayer.LOGGER.warn("[CubePlayer] 无法创建网络音乐目录: {}", dir, e);
        }
        return dir.resolve("network.txt");
    }

    public static List<Entry> list() {
        List<Entry> entries = new ArrayList<>();
        Path file = storeFile();
        if (!Files.isRegularFile(file)) {
            return entries;
        }
        try {
            for (String line : Files.readAllLines(file, StandardCharsets.UTF_8)) {
                if (line.isBlank()) {
                    continue;
                }
                int tab = line.indexOf('\t');
                if (tab <= 0) {
                    continue;
                }
                entries.add(new Entry(line.substring(0, tab), line.substring(tab + 1).trim()));
            }
        } catch (IOException e) {
            CubePlayer.LOGGER.warn("[CubePlayer] 读取网络音乐失败", e);
        }
        return entries;
    }

    /** 添加一条；地址已存在时不重复添加。 */
    public static boolean add(String name, String url) {
        if (url == null || url.isBlank()) {
            return false;
        }
        for (Entry e : list()) {
            if (e.url().equals(url)) {
                return false;
            }
        }
        StringBuilder sb = new StringBuilder();
        sb.append(safeName(name, url)).append('\t').append(url.trim()).append('\n');
        try {
            Files.writeString(storeFile(), sb.toString(), StandardCharsets.UTF_8,
                    java.nio.file.StandardOpenOption.CREATE, java.nio.file.StandardOpenOption.APPEND);
            return true;
        } catch (IOException e) {
            CubePlayer.LOGGER.warn("[CubePlayer] 保存网络音乐失败", e);
            return false;
        }
    }

    public static void remove(int index) {
        List<Entry> entries = list();
        if (index < 0 || index >= entries.size()) {
            return;
        }
        entries.remove(index);
        StringBuilder sb = new StringBuilder();
        for (Entry e : entries) {
            sb.append(e.name()).append('\t').append(e.url()).append('\n');
        }
        try {
            Files.writeString(storeFile(), sb.toString(), StandardCharsets.UTF_8,
                    java.nio.file.StandardOpenOption.CREATE, java.nio.file.StandardOpenOption.TRUNCATE_EXISTING);
        } catch (IOException e) {
            CubePlayer.LOGGER.warn("[CubePlayer] 删除网络音乐失败", e);
        }
    }

    /**
     * 解析用户输入的地址：M3U/M3U8 播放列表会展开成多条，单个音频直链则存成一条。
     *
     * @return 新增条数
     */
    public static int importFrom(String input) throws IOException {
        String url = input == null ? "" : input.trim();
        if (url.isEmpty()) {
            return 0;
        }
        if (!url.startsWith("http://") && !url.startsWith("https://")) {
            throw new IOException(com.cubeplayer.client.L10n.t("地址需以 http(s):// 开头",
                    "Address must start with http(s)://"));
        }
        String lower = url.toLowerCase(Locale.ROOT);
        boolean playlist = lower.endsWith(".m3u") || lower.endsWith(".m3u8") || lower.contains("m3u8");
        String text = null;
        if (playlist) {
            text = fetchText(url);
        } else {
            // 先按单曲处理；若返回的内容是 M3U 文本则再解析
            String probe = fetchTextIfPlaylist(url);
            if (probe != null) {
                text = probe;
            }
        }
        if (text == null) {
            return add(nameFromUrl(url), url) ? 1 : 0;
        }
        List<Entry> parsed = parseM3u(text, url);
        int added = 0;
        for (Entry e : parsed) {
            if (add(e.name(), e.url())) {
                added++;
            }
        }
        return added;
    }

    private static List<Entry> parseM3u(String text, String baseUrl) {
        List<Entry> result = new ArrayList<>();
        String pendingName = null;
        String base = baseUrl.substring(0, baseUrl.lastIndexOf('/') + 1);
        for (String raw : text.split("\\r?\\n")) {
            String line = raw.trim();
            if (line.isEmpty()) {
                continue;
            }
            if (line.startsWith("#EXTINF")) {
                int comma = line.lastIndexOf(',');
                pendingName = comma >= 0 && comma + 1 < line.length() ? line.substring(comma + 1).trim() : null;
                continue;
            }
            if (line.startsWith("#")) {
                continue;
            }
            String target = line;
            if (!target.startsWith("http://") && !target.startsWith("https://")) {
                if (target.startsWith("//")) {
                    target = "https:" + target;
                } else {
                    target = base + target;
                }
            }
            result.add(new Entry(safeName(pendingName, target), target));
            pendingName = null;
            if (result.size() >= 200) {
                break;
            }
        }
        return result;
    }

    private static String fetchText(String url) throws IOException {
        return fetchText(url, true);
    }

    private static String fetchTextIfPlaylist(String url) throws IOException {
        try {
            return fetchText(url, false);
        } catch (IOException e) {
            return null;
        }
    }

    private static String fetchText(String url, boolean required) throws IOException {
        HttpURLConnection conn = open(url);
        try {
            int code = conn.getResponseCode();
            if (code != 200) {
                if (required) {
                    throw new IOException("HTTP " + code);
                }
                return null;
            }
            String type = String.valueOf(conn.getContentType());
            boolean maybeText = type.contains("mpegurl") || type.contains("m3u") || type.startsWith("text/");
            if (!required && !maybeText) {
                return null;
            }
            try (InputStream in = conn.getInputStream()) {
                byte[] data = in.readNBytes(2 * 1024 * 1024);
                String text = new String(data, StandardCharsets.UTF_8);
                if (!required && !text.contains("#EXTM3U") && !text.contains("#EXTINF")) {
                    return null;
                }
                return text;
            }
        } finally {
            conn.disconnect();
        }
    }

    static HttpURLConnection open(String url) throws IOException {
        HttpURLConnection conn = (HttpURLConnection) new URL(url).openConnection();
        conn.setConnectTimeout(8000);
        conn.setReadTimeout(15000);
        conn.setInstanceFollowRedirects(true);
        conn.setRequestProperty("User-Agent", "Mozilla/5.0 CubePlayer");
        return conn;
    }

    private static String nameFromUrl(String url) {
        String path = url;
        int q = path.indexOf('?');
        if (q >= 0) {
            path = path.substring(0, q);
        }
        int slash = path.lastIndexOf('/');
        String name = slash >= 0 ? path.substring(slash + 1) : path;
        int dot = name.lastIndexOf('.');
        if (dot > 0) {
            name = name.substring(0, dot);
        }
        return name.isBlank() ? com.cubeplayer.client.L10n.t("网络音乐", "Online music") : name;
    }

    private static String safeName(String name, String url) {
        String value = name == null || name.isBlank() ? nameFromUrl(url) : name.trim();
        value = value.replace('\t', ' ').replace('\n', ' ').replace('\r', ' ');
        return value.length() > 60 ? value.substring(0, 60) : value;
    }

    private NetMusic() {
    }
}
