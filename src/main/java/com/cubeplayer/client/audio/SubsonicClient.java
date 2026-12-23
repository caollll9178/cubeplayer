package com.cubeplayer.client.audio;

import com.cubeplayer.CubePlayer;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import net.minecraftforge.fml.loading.FMLPaths;

import java.io.IOException;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Properties;
import java.util.UUID;

/**
 * Subsonic 兼容服务器（Navidrome / Airsonic / Gonic / Subsonic 等）的简易客户端。
 * 用途：浏览自己的音乐库并在线收听，无需把歌下载到本地。
 * 配置保存在 <配置目录>/cubeplayer/subsonic.properties。
 */
public final class SubsonicClient {

    /** 服务器上的一个节点：文件夹或歌曲。 */
    public record Node(String id, String title, boolean dir, String suffix) {
    }

    private static String server = "";
    private static String user = "";
    private static String password = "";
    private static boolean loaded;

    private static Path configFile() {
        Path dir = FMLPaths.CONFIGDIR.get().resolve("cubeplayer");
        try {
            Files.createDirectories(dir);
        } catch (IOException e) {
            CubePlayer.LOGGER.warn("[CubePlayer] 无法创建服务器配置目录", e);
        }
        return dir.resolve("subsonic.properties");
    }

    public static synchronized void load() {
        if (loaded) {
            return;
        }
        loaded = true;
        Path file = configFile();
        if (!Files.isRegularFile(file)) {
            return;
        }
        Properties props = new Properties();
        try (InputStream in = Files.newInputStream(file)) {
            props.load(in);
        } catch (IOException e) {
            CubePlayer.LOGGER.warn("[CubePlayer] 读取服务器配置失败", e);
        }
        server = props.getProperty("server", "").trim();
        user = props.getProperty("user", "").trim();
        password = props.getProperty("password", "");
    }

    public static synchronized void save(String serverUrl, String userName, String pass) {
        server = serverUrl.trim();
        user = userName.trim();
        password = pass;
        Properties props = new Properties();
        props.setProperty("server", server);
        props.setProperty("user", user);
        props.setProperty("password", password);
        try (java.io.OutputStream out = Files.newOutputStream(configFile())) {
            props.store(out, "CubePlayer Subsonic server");
        } catch (IOException e) {
            CubePlayer.LOGGER.warn("[CubePlayer] 保存服务器配置失败", e);
        }
    }

    public static synchronized String server() {
        load();
        return server;
    }

    public static synchronized String user() {
        load();
        return user;
    }

    public static synchronized String password() {
        load();
        return password;
    }

    public static synchronized boolean configured() {
        load();
        return !server.isBlank() && !user.isBlank();
    }

    /** 测试连接。 */
    public static void ping() throws IOException {
        JsonObject resp = request("ping.view", null);
        if (resp == null) {
            throw new IOException(com.cubeplayer.client.L10n.t("服务器无响应", "Server not responding"));
        }
    }

    /** 列出目录内容；dirId 为 null 时列出顶层艺术家/目录。 */
    public static List<Node> list(String dirId) throws IOException {
        List<Node> nodes = new ArrayList<>();
        if (dirId == null) {
            JsonObject resp = request("getIndexes.view", null);
            JsonObject indexes = resp == null ? null : resp.getAsJsonObject("indexes");
            if (indexes == null) {
                return nodes;
            }
            JsonArray list = indexes.getAsJsonArray("index");
            if (list != null) {
                for (JsonElement element : list) {
                    JsonObject index = element.getAsJsonObject();
                    collectArtists(index.get("artist"), nodes);
                }
            }
            collectArtists(indexes.get("artist"), nodes);
            return nodes;
        }
        JsonObject resp = request("getMusicDirectory.view", "&id=" + encode(dirId));
        JsonObject dir = resp == null ? null : resp.getAsJsonObject("directory");
        if (dir == null) {
            return nodes;
        }
        JsonArray children = dir.getAsJsonArray("child");
        if (children == null) {
            return nodes;
        }
        for (JsonElement element : children) {
            JsonObject child = element.getAsJsonObject();
            boolean isDir = child.has("isDir") && child.get("isDir").getAsBoolean();
            String id = text(child, "id");
            String title = text(child, "title");
            if (title.isEmpty()) {
                title = text(child, "name");
            }
            String suffix = text(child, "suffix").toLowerCase(Locale.ROOT);
            if (id.isEmpty()) {
                continue;
            }
            if (isDir || suffix.equals("mp3")) {
                nodes.add(new Node(id, title.isEmpty() ? "未命名" : title, isDir, suffix));
            }
        }
        return nodes;
    }

    private static void collectArtists(JsonElement element, List<Node> out) {
        if (element == null || element.isJsonNull()) {
            return;
        }
        if (element.isJsonArray()) {
            for (JsonElement item : element.getAsJsonArray()) {
                collectArtists(item, out);
            }
            return;
        }
        JsonObject artist = element.getAsJsonObject();
        String id = text(artist, "id");
        String name = text(artist, "name");
        if (name.isEmpty()) {
            name = text(artist, "title");
        }
        if (!id.isEmpty()) {
            out.add(new Node(id, name.isEmpty() ? "未命名" : name, true, ""));
        }
    }

    /** 生成带鉴权的播放地址（要求服务器转成 mp3）。 */
    public static String streamUrl(String id) {
        return base() + "/rest/stream.view?format=mp3&id=" + encode(id) + auth();
    }

    private static JsonObject request(String endpoint, String extra) throws IOException {
        String url = base() + "/rest/" + endpoint + "?" + auth().substring(1) + (extra == null ? "" : extra);
        HttpURLConnection conn = (HttpURLConnection) new URL(url).openConnection();
        conn.setConnectTimeout(8000);
        conn.setReadTimeout(15000);
        conn.setRequestProperty("User-Agent", "Mozilla/5.0 CubePlayer");
        try {
            int code = conn.getResponseCode();
            if (code != 200) {
                throw new IOException("HTTP " + code);
            }
            String text;
            try (InputStream in = conn.getInputStream()) {
                text = new String(in.readAllBytes(), StandardCharsets.UTF_8);
            }
            JsonObject root = JsonParser.parseString(text).getAsJsonObject();
            JsonObject resp = root.getAsJsonObject("subsonic-response");
            if (resp == null) {
                throw new IOException(com.cubeplayer.client.L10n.t("不是 Subsonic 兼容服务器",
                    "Not a Subsonic-compatible server"));
            }
            if (!"ok".equalsIgnoreCase(text(resp, "status"))) {
                String message = com.cubeplayer.client.L10n.t("服务器返回失败", "Server returned an error");
                if (resp.has("error") && resp.get("error").isJsonObject()) {
                    message = text(resp.getAsJsonObject("error"), "message");
                }
                throw new IOException(message);
            }
            return resp;
        } finally {
            conn.disconnect();
        }
    }

    /** 鉴权参数：u / t=md5(密码+盐) / s=盐。 */
    private static String auth() {
        String salt = UUID.randomUUID().toString().replace("-", "").substring(0, 8);
        String token = md5(password + salt);
        return "&u=" + encode(user) + "&t=" + token + "&s=" + salt
                + "&v=1.16.1&c=CubePlayer&f=json";
    }

    private static String base() {
        String url = server.trim();
        if (url.endsWith("/")) {
            url = url.substring(0, url.length() - 1);
        }
        return url;
    }

    private static String text(JsonObject object, String key) {
        if (object == null || !object.has(key) || object.get(key).isJsonNull()) {
            return "";
        }
        try {
            return object.get(key).getAsString();
        } catch (Exception e) {
            return "";
        }
    }

    private static String encode(String value) {
        return URLEncoder.encode(value, StandardCharsets.UTF_8);
    }

    private static String md5(String value) {
        try {
            MessageDigest md = MessageDigest.getInstance("MD5");
            byte[] hash = md.digest(value.getBytes(StandardCharsets.UTF_8));
            StringBuilder sb = new StringBuilder();
            for (byte b : hash) {
                sb.append(String.format("%02x", b));
            }
            return sb.toString();
        } catch (Exception e) {
            return "";
        }
    }

    private SubsonicClient() {
    }
}
