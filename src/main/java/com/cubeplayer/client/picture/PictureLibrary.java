package com.cubeplayer.client.picture;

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
 * 图片库：扫描 cubeplayer/pictures 下的常见图片文件。
 */
public final class PictureLibrary {

    public record Picture(String name, Path path) {
    }

    public static Path picturesDir() {
        Path dir = FMLPaths.GAMEDIR.get().resolve("cubeplayer").resolve("pictures");
        try {
            Files.createDirectories(dir);
        } catch (IOException e) {
            CubePlayer.LOGGER.warn("[CubePlayer] 无法创建图片目录: {}", dir, e);
        }
        return dir;
    }

    public static List<Picture> list() {
        List<Picture> pictures = new ArrayList<>();
        Path dir = picturesDir();
        try (Stream<Path> stream = Files.list(dir)) {
            stream.filter(Files::isRegularFile)
                    .filter(p -> {
                        String name = p.getFileName().toString().toLowerCase(Locale.ROOT);
                        return name.endsWith(".png") || name.endsWith(".jpg") || name.endsWith(".jpeg")
                                || name.endsWith(".bmp") || name.endsWith(".gif");
                    })
                    .sorted()
                    .forEach(p -> pictures.add(new Picture(p.getFileName().toString(), p)));
        } catch (IOException e) {
            CubePlayer.LOGGER.warn("[CubePlayer] 读取图片目录失败: {}", dir, e);
        }
        return pictures;
    }

    private PictureLibrary() {
    }
}
