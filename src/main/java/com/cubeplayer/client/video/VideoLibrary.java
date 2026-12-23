package com.cubeplayer.client.video;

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
 * 视频库：扫描 cubeplayer/videos 下的 mp4 文件。
 */
public final class VideoLibrary {

    public record Video(String name, Path path) {
    }

    public static Path videosDir() {
        Path dir = FMLPaths.GAMEDIR.get().resolve("cubeplayer").resolve("videos");
        try {
            Files.createDirectories(dir);
        } catch (IOException e) {
            CubePlayer.LOGGER.warn("[CubePlayer] 无法创建视频目录: {}", dir, e);
        }
        return dir;
    }

    public static List<Video> list() {
        List<Video> videos = new ArrayList<>();
        Path dir = videosDir();
        try (Stream<Path> stream = Files.list(dir)) {
            stream.filter(Files::isRegularFile)
                    .filter(p -> {
                        String name = p.getFileName().toString().toLowerCase(Locale.ROOT);
                        return name.endsWith(".mp4") || name.endsWith(".m4v") || name.endsWith(".mov");
                    })
                    .sorted()
                    .forEach(p -> videos.add(new Video(stripExt(p.getFileName().toString()), p)));
        } catch (IOException e) {
            CubePlayer.LOGGER.warn("[CubePlayer] 读取视频目录失败: {}", dir, e);
        }
        return videos;
    }

    private static String stripExt(String name) {
        int dot = name.lastIndexOf('.');
        return dot > 0 ? name.substring(0, dot) : name;
    }

    private VideoLibrary() {
    }
}
