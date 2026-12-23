package com.cubeplayer.client.book;

import com.cubeplayer.CubePlayer;
import net.minecraftforge.fml.loading.FMLPaths;

import java.io.InputStream;
import java.io.OutputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Properties;
import java.util.TreeSet;

/**
 * 书签与阅读进度存储，保存在 config/cubeplayer/bookmarks.properties。
 * 书签键格式：<文件名>|页码；阅读进度键格式：@last|<文件名>。
 */
public final class Bookmarks {

    private static final String LAST_PREFIX = "@last|";
    private static final String SEP = "|";

    private static Path file() {
        return FMLPaths.CONFIGDIR.get().resolve("cubeplayer").resolve("bookmarks.properties");
    }

    private static Properties load() {
        Properties props = new Properties();
        Path path = file();
        if (Files.isRegularFile(path)) {
            try (InputStream in = Files.newInputStream(path)) {
                props.load(in);
            } catch (Exception e) {
                CubePlayer.LOGGER.warn("[CubePlayer] 读取书签失败", e);
            }
        }
        return props;
    }

    private static void store(Properties props) {
        Path path = file();
        try {
            Files.createDirectories(path.getParent());
            try (OutputStream out = Files.newOutputStream(path)) {
                props.store(out, "CubePlayer bookmarks");
            }
        } catch (Exception e) {
            CubePlayer.LOGGER.warn("[CubePlayer] 保存书签失败", e);
        }
    }

    /** 上次读到的页码（用于打开书时恢复进度）。 */
    public static int get(String bookKey) {
        Properties props = load();
        String value = props.getProperty(LAST_PREFIX + bookKey, "0");
        try {
            return Integer.parseInt(value);
        } catch (NumberFormatException e) {
            return 0;
        }
    }

    public static void set(String bookKey, int page) {
        Properties props = load();
        props.setProperty(LAST_PREFIX + bookKey, String.valueOf(Math.max(0, page)));
        store(props);
    }

    /** 某本书的全部书签页码（升序、去重）。 */
    public static List<Integer> pages(String bookKey) {
        TreeSet<Integer> pages = new TreeSet<>();
        Properties props = load();
        for (String key : props.stringPropertyNames()) {
            if (key.startsWith(LAST_PREFIX)) {
                continue;
            }
            int sep = key.lastIndexOf(SEP);
            String name = sep >= 0 ? key.substring(0, sep) : key;
            if (!name.equals(bookKey)) {
                continue;
            }
            try {
                pages.add(Integer.parseInt(props.getProperty(key, "0")));
            } catch (NumberFormatException ignored) {
                // 忽略损坏的条目
            }
        }
        return new ArrayList<>(pages);
    }

    /** 给某本书添加一个书签。 */
    public static void add(String bookKey, int page) {
        Properties props = load();
        props.setProperty(bookKey + SEP + Math.max(0, page), String.valueOf(Math.max(0, page)));
        store(props);
    }

    /** 删除某本书指定页码的书签（兼容旧格式的键）。 */
    public static void remove(String bookKey, int page) {
        Properties props = load();
        props.remove(bookKey + SEP + page);
        if (String.valueOf(page).equals(props.getProperty(bookKey))) {
            props.remove(bookKey);
        }
        store(props);
    }

    private Bookmarks() {
    }
}
