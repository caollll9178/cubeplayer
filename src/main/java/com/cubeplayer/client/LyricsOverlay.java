package com.cubeplayer.client;

import com.cubeplayer.CubePlayer;
import com.cubeplayer.client.audio.Lyrics;
import com.cubeplayer.client.audio.MusicPlayer;
import com.cubeplayer.client.screen.Mp3Screen;
import com.cubeplayer.client.web.WebLyrics;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RenderGuiEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/**
 * 游戏画面正上方的歌词浮层，可在 MP3 界面里开关。
 */
@Mod.EventBusSubscriber(modid = CubePlayer.MODID, value = Dist.CLIENT, bus = Mod.EventBusSubscriber.Bus.FORGE)
public final class LyricsOverlay {

    public static boolean enabled = true;

    @SubscribeEvent
    public static void onRender(RenderGuiEvent.Post event) {
        if (!enabled) {
            return;
        }
        Minecraft mc = Minecraft.getInstance();
        if (mc.options.hideGui) {
            return;
        }
        GuiGraphics g = event.getGuiGraphics();
        int centerX = event.getWindow().getGuiScaledWidth() / 2;
        // 本地音乐：播放器界面里已经在面板中显示歌词，避免重复
        boolean panel = mc.screen instanceof Mp3Screen || mc.screen instanceof com.cubeplayer.client.screen.Mp4Screen;
        if (MusicPlayer.isPlaying() && Lyrics.hasLyrics() && !panel) {
            String line = Lyrics.current(MusicPlayer.elapsedSeconds());
            if (!line.isEmpty()) {
                g.drawCenteredString(mc.font, line, centerX, 12, 0xFFFF80);
                return;
            }
        }
        // 网页平台（网易云 / QQ 音乐等）的歌词
        if (WebLyrics.active()) {
            String line = WebLyrics.current();
            if (!line.isEmpty()) {
                g.drawCenteredString(mc.font, line, centerX, 12, 0xFFFF80);
            }
        }
    }

    private LyricsOverlay() {
    }
}
