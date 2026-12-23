package com.cubeplayer.client.audio;

import com.cubeplayer.CubePlayer;
import net.minecraftforge.fml.loading.FMLPaths;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.stream.Stream;

/**
 * 负责定位音乐文件夹并读取其中的 mp3 文件。
 * 目录结构：<游戏目录>/cubeplayer/music
 */
public final class MusicLibrary {

    /** 音乐文件所在目录（相对游戏根目录）。 */
    public static Path musicDir() {
        Path dir = FMLPaths.GAMEDIR.get().resolve("cubeplayer").resolve("music");
        try {
            Files.createDirectories(dir);
        } catch (IOException e) {
            CubePlayer.LOGGER.warn("[CubePlayer] 无法创建音乐目录: {}", dir, e);
        }
        return dir;
    }

    /** 扫描目录，返回按文件名排序的歌曲列表。 */
    public static List<Track> load() {
        Path dir = musicDir();
        List<Track> tracks = new ArrayList<>();
        try (Stream<Path> stream = Files.list(dir)) {
            stream.filter(Files::isRegularFile)
                    .filter(p -> p.getFileName().toString().toLowerCase(Locale.ROOT).endsWith(".mp3"))
                    .sorted()
                    .forEach(p -> tracks.add(new Track(p.getFileName().toString(), p)));
        } catch (IOException e) {
            CubePlayer.LOGGER.warn("[CubePlayer] 读取音乐目录失败: {}", dir, e);
        }
        return tracks;
    }

    /** 一首歌：文件名 + 完整路径。 */
    public record Track(String fileName, Path path) {

        /** 去掉 .mp3 后缀的显示名。 */
        public String displayName() {
            int dot = fileName.lastIndexOf('.');
            return dot > 0 ? fileName.substring(0, dot) : fileName;
        }
    }

    private MusicLibrary() {
    }
}
