package com.cubeplayer.client.dict;

import com.cubeplayer.CubePlayer;
import net.minecraftforge.fml.loading.FMLPaths;

import java.io.InputStream;
import java.nio.charset.Charset;
import java.nio.charset.CodingErrorAction;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.TreeMap;

/**
 * 离线双向词典（英↔中）。
 * 词库来源：内置常用词、我的世界物品名（assets/cubeplayer/dict*.txt）+ CC-CEDICT 词条 + 用户词库。
 * 行格式：「左=右」，也兼容用空格/制表符分隔；# 开头为注释。
 * 含中文的一侧自动作为中文键，另一侧的英文按单词建反向索引，因此两个方向都能查。
 */
public final class Dictionary {

    private static final String[] RESOURCES = {
            "/assets/cubeplayer/dict.txt",
            "/assets/cubeplayer/dict_mc.txt",
            "/assets/cubeplayer/dict_cedict.txt"
    };

    private static final Map<String, String> EN = new TreeMap<>();
    private static final Map<String, String> CN = new TreeMap<>();
    private static long userStamp = Long.MIN_VALUE;

    public static Path dictDir() {
        Path dir = FMLPaths.GAMEDIR.get().resolve("cubeplayer").resolve("dict");
        try {
            Files.createDirectories(dir);
        } catch (Exception e) {
            CubePlayer.LOGGER.warn("[CubePlayer] 无法创建词典目录: {}", dir, e);
        }
        return dir;
    }

    public static Path userFile() {
        return dictDir().resolve("dict.txt");
    }

    /** 查询：含中文按中译英，否则英译中；未收录返回 null。 */
    public static String lookup(String query) {
        ensureLoaded();
        if (query == null) {
            return null;
        }
        String q = query.trim();
        if (q.isEmpty()) {
            return null;
        }
        if (hasChinese(q)) {
            return CN.get(q);
        }
        return EN.get(q.toLowerCase(Locale.ROOT));
    }

    /** 按前缀给出相近词（中文按中文前缀，英文按英文前缀）。 */
    public static List<String> suggest(String prefix, int limit) {
        ensureLoaded();
        List<String> result = new ArrayList<>();
        String p = prefix == null ? "" : prefix.trim();
        if (p.isEmpty()) {
            return result;
        }
        if (hasChinese(p)) {
            for (String key : CN.keySet()) {
                if (key.startsWith(p)) {
                    result.add(key);
                    if (result.size() >= limit) {
                        break;
                    }
                }
            }
        } else {
            String lower = p.toLowerCase(Locale.ROOT);
            for (String key : EN.keySet()) {
                if (key.startsWith(lower)) {
                    result.add(key);
                    if (result.size() >= limit) {
                        break;
                    }
                }
            }
        }
        return result;
    }

    public static int size() {
        ensureLoaded();
        return EN.size();
    }

    private static void ensureLoaded() {
        Path user = userFile();
        long stamp;
        try {
            stamp = Files.isRegularFile(user) ? Files.getLastModifiedTime(user).toMillis() : 0L;
        } catch (Exception e) {
            stamp = 0L;
        }
        if (stamp == userStamp && !EN.isEmpty()) {
            return;
        }
        userStamp = stamp;
        EN.clear();
        CN.clear();
        for (String path : RESOURCES) {
            loadResource(path);
        }
        loadFile(user);
        CubePlayer.LOGGER.info("[CubePlayer] 词典已加载：英文 {} 条，中文 {} 条", EN.size(), CN.size());
    }

    private static void loadResource(String path) {
        try (InputStream in = Dictionary.class.getResourceAsStream(path)) {
            if (in == null) {
                CubePlayer.LOGGER.warn("[CubePlayer] 找不到内置词库 {}", path);
                return;
            }
            parse(new String(in.readAllBytes(), StandardCharsets.UTF_8));
        } catch (Exception e) {
            CubePlayer.LOGGER.warn("[CubePlayer] 读取内置词库失败: {}", path, e);
        }
    }

    private static void loadFile(Path file) {
        if (!Files.isRegularFile(file)) {
            return;
        }
        try {
            parse(decode(Files.readAllBytes(file)));
        } catch (Exception e) {
            CubePlayer.LOGGER.warn("[CubePlayer] 读取用户词库失败: {}", file, e);
        }
    }

    private static String decode(byte[] data) {
        try {
            return StandardCharsets.UTF_8.newDecoder()
                    .onMalformedInput(CodingErrorAction.REPORT)
                    .onUnmappableCharacter(CodingErrorAction.REPORT)
                    .decode(java.nio.ByteBuffer.wrap(data))
                    .toString();
        } catch (Exception e) {
            return new String(data, Charset.forName("GB18030"));
        }
    }

    private static void parse(String text) {
        for (String line : text.split("\r\n|\r|\n")) {
            String trimmed = line.trim();
            if (trimmed.isEmpty() || trimmed.startsWith("#")) {
                continue;
            }
            int sep = separator(trimmed);
            if (sep <= 0) {
                continue;
            }
            String left = trimmed.substring(0, sep).trim();
            String right = trimmed.substring(sep + 1).trim();
            if (left.isEmpty() || right.isEmpty()) {
                continue;
            }
            add(left, right);
        }
    }

    private static int separator(String line) {
        int idx = -1;
        for (int i = 0; i < line.length(); i++) {
            char c = line.charAt(i);
            if (c == '=' || c == '\t') {
                return i;
            }
            if (c == ' ' && idx < 0) {
                idx = i;
            }
        }
        return idx;
    }

    private static void add(String left, String right) {
        if (hasChinese(left)) {
            CN.putIfAbsent(left, right);
            indexEnglish(right, left);
        } else {
            String word = left.toLowerCase(Locale.ROOT);
            EN.putIfAbsent(word, right);
            indexChinese(right, word);
        }
    }

    /** 中文释义按标点拆开，反向索引成「中文 -> 英文」。 */
    private static void indexChinese(String meaning, String english) {
        for (String part : meaning.split("[；;，,、/（）()]")) {
            String term = part.trim();
            if (term.isEmpty() || term.length() > 14 || !hasChinese(term)) {
                continue;
            }
            CN.putIfAbsent(term, english);
        }
    }

    /** 英文释义按标点/空格拆开，反向索引成「英文 -> 中文」。 */
    private static void indexEnglish(String meaning, String chinese) {
        // 过长的释义（多是解释性长句）不建反向索引，避免噪音
        if (meaning.length() > 24) {
            return;
        }
        for (String raw : meaning.split("[/；;，,、\\s]+")) {
            String token = raw.trim().toLowerCase(Locale.ROOT);
            if (token.length() < 2 || token.length() > 24) {
                continue;
            }
            if (!token.matches("[a-z][a-z'\\- ]*")) {
                continue;
            }
            EN.putIfAbsent(token, chinese);
        }
    }

    public static boolean hasChinese(String text) {
        for (int i = 0; i < text.length(); i++) {
            if (Character.UnicodeScript.of(text.charAt(i)) == Character.UnicodeScript.HAN) {
                return true;
            }
        }
        return false;
    }

    private Dictionary() {
    }
}
