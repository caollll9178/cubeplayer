package com.cubeplayer.client.book;

import com.cubeplayer.CubePlayer;
import net.minecraft.client.gui.Font;
import net.minecraftforge.fml.loading.FMLPaths;

import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.charset.CharacterCodingException;
import java.nio.charset.Charset;
import java.nio.charset.CodingErrorAction;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.stream.Stream;

/**
 * 小说库：扫描 cubeplayer/books 下的 txt，负责编码识别与排版折行。
 */
public final class BookLibrary {

    public record Book(String name, Path path) {
    }

    public static Path booksDir() {
        Path dir = FMLPaths.GAMEDIR.get().resolve("cubeplayer").resolve("books");
        try {
            Files.createDirectories(dir);
        } catch (IOException e) {
            CubePlayer.LOGGER.warn("[CubePlayer] 无法创建小说目录: {}", dir, e);
        }
        return dir;
    }

    /** 随模组分发的说明书（资源名 → 书籍名）。 */
    private static final String[][] BUNDLED_ZH = {
            {"manual_mp4_zh.txt", "MP4 使用说明（0.2 Beta）.txt"},
            {"manual_music_zh.txt", "MP4 音乐功能说明（0.2 Beta）.txt"},
    };
    private static final String[][] BUNDLED_EN = {
            {"manual_mp4_en.txt", "MP4 Manual (0.2 Beta).txt"},
            {"manual_music_en.txt", "MP4 Music Guide (0.2 Beta).txt"},
    };

    /** 把随模组附带的说明书释放到 cubeplayer/books（按当前语言选择中/英文）。 */
    public static void ensureBundled() {
        boolean english = com.cubeplayer.client.L10n.isEnglish();
        Path dir = booksDir();
        String[][] wanted = english ? BUNDLED_EN : BUNDLED_ZH;
        String[][] other = english ? BUNDLED_ZH : BUNDLED_EN;
        for (String[] entry : wanted) {
            copyIfMissing(dir, entry[0], entry[1]);
        }
        for (String[] entry : other) {
            removeIfUnchanged(dir, entry[0], entry[1]);
        }
    }

    private static void copyIfMissing(Path dir, String resource, String fileName) {
        Path target = dir.resolve(fileName);
        if (Files.exists(target)) {
            return;
        }
        try (java.io.InputStream in = BookLibrary.class.getClassLoader()
                .getResourceAsStream("assets/cubeplayer/manuals/" + resource)) {
            if (in == null) {
                return;
            }
            Files.copy(in, target);
            CubePlayer.LOGGER.info("[CubePlayer] 已释放说明书: {}", fileName);
        } catch (Exception e) {
            CubePlayer.LOGGER.warn("[CubePlayer] 释放说明书失败: {}", fileName, e);
        }
    }

    /** 删除另一语言的说明书，但只在内容与模组自带的一致时删除，避免误删玩家文件。 */
    private static void removeIfUnchanged(Path dir, String resource, String fileName) {
        Path target = dir.resolve(fileName);
        if (!Files.exists(target)) {
            return;
        }
        try (java.io.InputStream in = BookLibrary.class.getClassLoader()
                .getResourceAsStream("assets/cubeplayer/manuals/" + resource)) {
            if (in == null) {
                return;
            }
            byte[] packed = in.readAllBytes();
            if (java.util.Arrays.equals(packed, Files.readAllBytes(target))) {
                Files.delete(target);
            }
        } catch (Exception ignored) {
        }
    }

    public static List<Book> list() {
        List<Book> books = new ArrayList<>();
        Path dir = booksDir();
        try (Stream<Path> stream = Files.list(dir)) {
            stream.filter(Files::isRegularFile)
                    .filter(p -> p.getFileName().toString().toLowerCase(Locale.ROOT).endsWith(".txt"))
                    .sorted()
                    .forEach(p -> books.add(new Book(stripExt(p.getFileName().toString()), p)));
        } catch (IOException e) {
            CubePlayer.LOGGER.warn("[CubePlayer] 读取小说目录失败: {}", dir, e);
        }
        return books;
    }

    private static String stripExt(String name) {
        int dot = name.lastIndexOf('.');
        return dot > 0 ? name.substring(0, dot) : name;
    }

    /**
     * 读取文本并自动识别编码：UTF-8（含 BOM）优先，失败回退 GB18030/GBK。
     */
    public static String readText(Path path) {
        try {
            byte[] data = Files.readAllBytes(path);
            if (data.length >= 3 && (data[0] & 0xFF) == 0xEF && (data[1] & 0xFF) == 0xBB
                    && (data[2] & 0xFF) == 0xBF) {
                return new String(data, 3, data.length - 3, StandardCharsets.UTF_8);
            }
            String utf8 = tryDecode(data, StandardCharsets.UTF_8);
            if (utf8 != null) {
                return utf8;
            }
            for (String name : new String[]{"GB18030", "GBK"}) {
                try {
                    String text = tryDecode(data, Charset.forName(name));
                    if (text != null) {
                        CubePlayer.LOGGER.info("[CubePlayer] 小说编码识别为 {}", name);
                        return text;
                    }
                } catch (Exception ignored) {
                    // 该编码不可用时继续尝试下一个
                }
            }
            return new String(data, Charset.forName("GB18030"));
        } catch (Exception e) {
            CubePlayer.LOGGER.warn("[CubePlayer] 读取小说失败: {}", path, e);
            return "";
        }
    }

    private static String tryDecode(byte[] data, Charset charset) {
        try {
            return charset.newDecoder()
                    .onMalformedInput(CodingErrorAction.REPORT)
                    .onUnmappableCharacter(CodingErrorAction.REPORT)
                    .decode(ByteBuffer.wrap(data))
                    .toString();
        } catch (CharacterCodingException e) {
            return null;
        }
    }

    /**
     * 按像素宽度折行，返回可直接逐行绘制的文本行。
     */
    public static List<String> wrap(Font font, String text, int maxWidth) {
        List<String> lines = new ArrayList<>();
        Map<Character, Integer> widthCache = new HashMap<>();
        for (String paragraph : text.split("\r\n|\r|\n")) {
            if (paragraph.isEmpty()) {
                lines.add("");
                continue;
            }
            StringBuilder line = new StringBuilder();
            int width = 0;
            for (int i = 0; i < paragraph.length(); i++) {
                char c = paragraph.charAt(i);
                int cw = widthCache.computeIfAbsent(c, ch -> font.width(String.valueOf(ch)));
                if (width + cw > maxWidth && line.length() > 0) {
                    lines.add(line.toString());
                    line.setLength(0);
                    width = 0;
                }
                line.append(c);
                width += cw;
            }
            if (line.length() > 0) {
                lines.add(line.toString());
            }
        }
        return lines;
    }

    private BookLibrary() {
    }
}
