package com.cubeplayer.client.screen;

import com.cubeplayer.CubePlayer;
import com.cubeplayer.client.LyricsOverlay;
import com.cubeplayer.client.audio.Lyrics;
import com.cubeplayer.client.audio.MusicLibrary;
import com.cubeplayer.client.audio.MusicPlayer;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

/**
 * MP3 播放器界面：仿随身听的像素风布局。
 * 面板尺寸随窗口自适应，四周留白，不会贴到屏幕上下边缘。
 */
public class Mp3Screen extends Screen {

    private static final int ROW_HEIGHT = 13;
    private static final int FIXED_TOP = 30;
    private static final int FIXED_BOTTOM = 96;

    private static final int COLOR_FRAME = 0xFF4A4A4A;
    private static final int COLOR_BG = 0xFF1E1E1E;
    private static final int COLOR_TITLE = 0xFF2B2B2B;
    private static final int COLOR_LIST = 0xFF101010;
    private static final int COLOR_TEXT = 0xFFE0E0E0;
    private static final int COLOR_DIM = 0xFF8A8A8A;
    private static final int COLOR_ACCENT = 0xFF22D07A;
    private static final int COLOR_TRACK = 0xFF3A3A3A;

    private static final int VOL_W = 30;
    private static final int VOL_H = 106;
    private static final int VOL_TRACK_TOP = 26;
    private static final int VOL_TRACK_HEIGHT = 60;

    private enum LoopMode {
        LIST(com.cubeplayer.client.L10n.t("列表", "List")), ONE(com.cubeplayer.client.L10n.t("单曲", "Single")), SHUFFLE(com.cubeplayer.client.L10n.t("随机", "Shuffle"));

        final String label;

        LoopMode(String label) {
            this.label = label;
        }
    }

    private final Random random = new Random();
    private List<MusicLibrary.Track> tracks = new ArrayList<>();
    private int page = 0;
    private int selected = -1;
    private LoopMode loopMode = LoopMode.LIST;

    private boolean volumeOpen = false;
    private boolean draggingVolume = false;
    private boolean draggingProgress = false;
    private int seekPreview = -1;

    private static final long FLASH_MS = 160L;
    private int flashId = -1;
    private long flashUntil = 0L;

    // —— 布局（每次渲染/点击前重算）——
    private int px;
    private int py;
    private int panelW;
    private int panelH;
    private int rows;
    private int contentLeft;
    private int contentRight;
    private int listTop;
    private int infoY;
    private int lyricY;
    private int cy;
    private int barY;
    private int xLoop;
    private int xPrev;
    private int xPlay;
    private int xNext;
    private int xFolder;
    private int xVolume;

    public Mp3Screen() {
        super(Component.translatable("screen.cubeplayer.mp3"));
    }

    @Override
    protected void init() {
        reloadTracks();
        MusicPlayer.setOnFinished(this::onTrackFinished);
    }

    @Override
    public void removed() {
        MusicPlayer.setOnFinished(null);
        super.removed();
    }

    private void layout() {
        int maxW = Math.min(240, this.width - 48);
        int maxH = Math.min(300, this.height - 32);
        int r = Math.max(3, (maxH - FIXED_TOP - FIXED_BOTTOM) / ROW_HEIGHT);
        this.rows = Math.min(8, r);
        this.panelH = Math.min(maxH, FIXED_TOP + this.rows * ROW_HEIGHT + FIXED_BOTTOM);
        this.panelW = Math.max(200, maxW);
        this.px = (this.width - this.panelW) / 2;
        this.py = (this.height - this.panelH) / 2;
        this.contentLeft = this.px + 14;
        this.contentRight = this.px + this.panelW - 14;
        this.listTop = this.py + 28;
        this.infoY = this.listTop + this.rows * ROW_HEIGHT + 6;
        this.lyricY = this.infoY + 16;
        this.cy = this.lyricY + 44;
        this.barY = this.cy + 40;

        int w = this.contentRight - this.contentLeft;
        this.xLoop = this.contentLeft + (int) (w * 0.07);
        this.xPrev = this.contentLeft + (int) (w * 0.30);
        this.xPlay = this.contentLeft + (int) (w * 0.50);
        this.xNext = this.contentLeft + (int) (w * 0.70);
        this.xFolder = this.contentLeft + (int) (w * 0.86);
        this.xVolume = this.contentRight - 10;
    }

    private void onTrackFinished() {
        if (this.tracks.isEmpty()) {
            return;
        }
        if (this.loopMode == LoopMode.ONE && this.selected >= 0) {
            playIndex(this.selected);
            return;
        }
        if (this.loopMode == LoopMode.SHUFFLE) {
            playIndex(this.random.nextInt(this.tracks.size()));
            return;
        }
        playIndex(this.selected + 1 >= this.tracks.size() ? 0 : this.selected + 1);
    }

    private void playIndex(int index) {
        if (index < 0 || index >= this.tracks.size()) {
            return;
        }
        this.selected = index;
        this.page = index / this.rows;
        MusicLibrary.Track track = this.tracks.get(index);
        MusicPlayer.play(track.path(), track.displayName());
    }

    private void reloadTracks() {
        this.tracks = MusicLibrary.load();
        if (this.page * Math.max(1, this.rows) >= this.tracks.size()) {
            this.page = 0;
        }
        this.selected = -1;
    }

    private int currentIndex() {
        return this.selected >= 0 ? this.selected : this.page * Math.max(1, this.rows);
    }

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        layout();
        int x = this.px;
        int y = this.py;

        g.fill(x, y, x + this.panelW, y + this.panelH, COLOR_FRAME);
        g.fill(x + 2, y + 2, x + this.panelW - 2, y + this.panelH - 2, COLOR_BG);
        g.fill(x + 2, y + 2, x + this.panelW - 2, y + 18, COLOR_TITLE);
        g.drawString(this.font, this.title, this.contentLeft, y + 6, COLOR_TEXT, false);

        boolean hoverLyric = over(mouseX, mouseY, this.contentRight - 102, y + 3, 18, 14);
        boolean hoverReload = over(mouseX, mouseY, this.contentRight - 80, y + 3, 40, 14);
        boolean hoverClose = over(mouseX, mouseY, this.contentRight - 14, y + 3, 14, 15);
        if (hoverLyric) {
            g.fill(this.contentRight - 102, y + 3, this.contentRight - 84, y + 17, 0x18FFFFFF);
        }
        if (hoverReload) {
            g.fill(this.contentRight - 80, y + 3, this.contentRight - 40, y + 17, 0x18FFFFFF);
        }
        if (hoverClose) {
            g.fill(this.contentRight - 14, y + 3, this.contentRight - 1, y + 17, 0x18FFFFFF);
        }
        g.drawString(this.font, com.cubeplayer.client.L10n.t("词", "Lyr"), this.contentRight - 100, y + 6,
                hoverLyric ? COLOR_ACCENT : (LyricsOverlay.enabled ? COLOR_ACCENT : COLOR_DIM), false);
        g.drawString(this.font, com.cubeplayer.client.L10n.t("刷新", "Reload"), this.contentRight - 78, y + 6, hoverReload ? COLOR_ACCENT : COLOR_DIM, false);
        drawClose(g, this.contentRight - 10, y + 7, 8, hoverClose ? COLOR_ACCENT : COLOR_TEXT);

        g.fill(this.contentLeft, this.listTop - 4, this.contentRight,
                this.listTop + this.rows * ROW_HEIGHT + 2, COLOR_LIST);
        if (this.tracks.isEmpty()) {
            g.drawString(this.font, com.cubeplayer.client.L10n.t("暂无歌曲", "No songs"), this.contentLeft + 8, this.listTop + 4, COLOR_DIM, false);
            g.drawString(this.font, com.cubeplayer.client.L10n.t("放 .mp3 到 cubeplayer/music", "Put .mp3 into cubeplayer/music"), this.contentLeft + 8, this.listTop + 18, COLOR_DIM, false);
        } else {
            int start = this.page * this.rows;
            int end = Math.min(start + this.rows, this.tracks.size());
            for (int i = start; i < end; i++) {
                int rowY = this.listTop + (i - start) * ROW_HEIGHT;
                boolean rowHover = over(mouseX, mouseY, this.contentLeft, rowY - 2,
                        this.contentRight - this.contentLeft, ROW_HEIGHT);
                if (i == this.selected) {
                    g.fill(this.contentLeft, rowY - 2, this.contentRight, rowY + ROW_HEIGHT - 2, 0xFF1F4D38);
                } else if (rowHover) {
                    g.fill(this.contentLeft, rowY - 2, this.contentRight, rowY + ROW_HEIGHT - 2, 0xFF1F3A4A);
                }
                String label = (i + 1) + ". " + this.tracks.get(i).displayName();
                g.drawString(this.font, this.font.plainSubstrByWidth(label, this.contentRight - this.contentLeft - 10),
                        this.contentLeft + 4, rowY, i == this.selected ? COLOR_ACCENT : COLOR_TEXT, false);
            }
        }

        String info = com.cubeplayer.client.L10n.t("共 ", "Total ") + this.tracks.size()
                + com.cubeplayer.client.L10n.t(" 首  第 ", " songs  page ") + (this.page + 1) + "/"
                + totalPages() + com.cubeplayer.client.L10n.t(" 页", "");
        g.drawString(this.font, info, this.contentLeft, this.infoY, COLOR_DIM, false);
        boolean hoverPagePrev = over(mouseX, mouseY, this.contentRight - 38, this.infoY - 2, 14, 12);
        boolean hoverPageNext = over(mouseX, mouseY, this.contentRight - 16, this.infoY - 2, 14, 12);
        if (hoverPagePrev) {
            g.fill(this.contentRight - 38, this.infoY - 2, this.contentRight - 24, this.infoY + 10, 0x18FFFFFF);
        }
        if (hoverPageNext) {
            g.fill(this.contentRight - 16, this.infoY - 2, this.contentRight - 2, this.infoY + 10, 0x18FFFFFF);
        }
        g.drawString(this.font, "<", this.contentRight - 34, this.infoY,
                hoverPagePrev ? COLOR_ACCENT : COLOR_TEXT, false);
        g.drawString(this.font, ">", this.contentRight - 12, this.infoY,
                hoverPageNext ? COLOR_ACCENT : COLOR_TEXT, false);

        g.fill(this.contentLeft, this.lyricY - 5, this.contentRight, this.lyricY + 28, 0xFF141414);
        if (Lyrics.hasLyrics()) {
            int elapsed = MusicPlayer.elapsedSeconds();
            g.drawString(this.font, this.font.plainSubstrByWidth(Lyrics.current(elapsed),
                    this.contentRight - this.contentLeft - 12), this.contentLeft + 6, this.lyricY, COLOR_ACCENT, false);
            g.drawString(this.font, this.font.plainSubstrByWidth(Lyrics.next(elapsed),
                    this.contentRight - this.contentLeft - 12), this.contentLeft + 6, this.lyricY + 14, COLOR_DIM, false);
        } else {
            g.drawString(this.font, com.cubeplayer.client.L10n.t("无歌词（放同名 .lrc 即可）", "No lyrics (add a same-name .lrc)"), this.contentLeft + 6, this.lyricY + 6, COLOR_DIM, false);
        }

        // 控制区：悬停高亮（参考 MP4 的交互特效）
        boolean hoverLoop = Math.abs(mouseX - this.xLoop) <= 12 && Math.abs(mouseY - this.cy) <= 11;
        boolean hoverPrev = Math.abs(mouseX - this.xPrev) <= 12 && Math.abs(mouseY - this.cy) <= 11;
        boolean hoverPlay = Math.abs(mouseX - this.xPlay) <= 13 && Math.abs(mouseY - this.cy) <= 13;
        boolean hoverNext = Math.abs(mouseX - this.xNext) <= 12 && Math.abs(mouseY - this.cy) <= 11;
        boolean hoverFolder = Math.abs(mouseX - this.xFolder) <= 13 && Math.abs(mouseY - this.cy) <= 12;
        boolean hoverVolume = Math.abs(mouseX - this.xVolume) <= 14 && Math.abs(mouseY - this.cy) <= 12;

        if (hoverLoop) {
            circle(g, this.xLoop, this.cy, 13, 0x22FFFFFF);
        }
        if (hoverPrev) {
            circle(g, this.xPrev, this.cy, 13, 0x22FFFFFF);
        }
        if (hoverNext) {
            circle(g, this.xNext, this.cy, 13, 0x22FFFFFF);
        }
        if (hoverFolder) {
            circle(g, this.xFolder, this.cy, 14, 0x22FFFFFF);
        }
        if (hoverVolume) {
            circle(g, this.xVolume, this.cy, 13, 0x22FFFFFF);
        }

        int loopColor = hoverLoop ? COLOR_ACCENT : (this.loopMode == LoopMode.LIST ? COLOR_ACCENT : COLOR_TEXT);
        drawLoopIcon(g, this.xLoop, this.cy, loopColor);
        g.drawString(this.font, this.loopMode.label, this.xLoop - 8, this.cy + 12,
                hoverLoop ? COLOR_ACCENT : COLOR_DIM, false);

        int prevColor = hoverPrev ? COLOR_ACCENT : COLOR_TEXT;
        g.fill(this.xPrev - 8, this.cy - 5, this.xPrev - 6, this.cy + 5, prevColor);
        triLeft(g, this.xPrev - 6, this.cy - 5, 6, 10, prevColor);

        drawPlayButton(g, this.xPlay, this.cy, hoverPlay);

        int nextColor = hoverNext ? COLOR_ACCENT : COLOR_TEXT;
        triRight(g, this.xNext - 2, this.cy - 5, 6, 10, nextColor);
        g.fill(this.xNext + 5, this.cy - 5, this.xNext + 7, this.cy + 5, nextColor);

        drawFolder(g, this.xFolder, this.cy, hoverFolder ? COLOR_ACCENT : COLOR_TEXT);
        g.drawString(this.font, com.cubeplayer.client.L10n.t("文件夹", "Folders"), this.xFolder - 12, this.cy + 12,
                hoverFolder ? COLOR_ACCENT : COLOR_DIM, false);
        drawVolumeIcon(g, this.xVolume, this.cy, hoverVolume || this.volumeOpen);

        int elapsed = MusicPlayer.elapsedSeconds();
        int shown = this.draggingProgress && this.seekPreview >= 0 ? this.seekPreview : elapsed;
        int total = MusicPlayer.durationSeconds();
        g.drawString(this.font, format(shown), this.contentLeft, this.barY - 3,
                this.draggingProgress ? COLOR_ACCENT : COLOR_DIM, false);
        int barLeft = this.contentLeft + 32;
        int barRight = this.contentRight - 34;
        boolean hoverBar = over(mouseX, mouseY, barLeft, this.barY - 6, barRight - barLeft, 16);
        g.fill(barLeft, this.barY, barRight, this.barY + 5, hoverBar ? 0xFF4A4A4A : COLOR_TRACK);
        if (total > 0) {
            int width = barRight - barLeft;
            int filled = (int) ((long) width * Math.min(shown, total) / total);
            int color = this.draggingProgress ? 0xFFFFC048 : COLOR_ACCENT;
            g.fill(barLeft, this.barY, barLeft + filled, this.barY + 5, color);
            if (this.draggingProgress || hoverBar) {
                g.fill(barLeft + filled - 1, this.barY - 2, barLeft + filled + 2, this.barY + 7,
                        this.draggingProgress ? color : 0xFFFFFFFF);
            }
        }
        g.drawString(this.font, total > 0 ? format(total) : "--:--", this.contentRight - 30, this.barY - 3,
                COLOR_DIM, false);

        drawFlash(g);
        if (this.volumeOpen) {
            drawVolumePopup(g);
        }

        super.render(g, mouseX, mouseY, partialTick);
    }

    private void drawVolumeIcon(GuiGraphics g, int cx, int cy, boolean hot) {
        int color = hot ? COLOR_ACCENT : COLOR_TEXT;
        g.fill(cx - 7, cy - 2, cx - 4, cy + 3, color);
        triRight(g, cx - 4, cy - 5, 5, 10, color);
        if (MusicPlayer.volume() > 0) {
            g.fill(cx + 3, cy - 5, cx + 4, cy - 3, color);
            g.fill(cx + 3, cy + 3, cx + 4, cy + 5, color);
            g.fill(cx + 4, cy - 3, cx + 5, cy + 3, color);
        } else {
            g.fill(cx + 4, cy - 3, cx + 8, cy - 1, 0xFFCC4444);
            g.fill(cx + 4, cy + 1, cx + 8, cy + 3, 0xFFCC4444);
        }
    }

    private void drawVolumePopup(GuiGraphics g) {
        int left = this.xVolume - VOL_W / 2;
        int top = this.cy - 12 - VOL_H;
        g.fill(left, top, left + VOL_W, top + VOL_H, 0xFF1A1A1A);
        g.fill(left, top, left + VOL_W, top + 1, COLOR_FRAME);
        g.fill(left, top + VOL_H - 1, left + VOL_W, top + VOL_H, COLOR_FRAME);

        String percent = MusicPlayer.volume() + "%";
        g.drawString(this.font, percent, left + (VOL_W - this.font.width(percent)) / 2, top + 8, COLOR_TEXT, false);

        int trackX = left + VOL_W / 2;
        int trackBottom = top + VOL_TRACK_TOP + VOL_TRACK_HEIGHT;
        g.fill(trackX - 1, top + VOL_TRACK_TOP, trackX + 1, trackBottom, COLOR_TRACK);
        int thumbY = trackBottom - (VOL_TRACK_HEIGHT * MusicPlayer.volume() / 100);
        g.fill(trackX - 1, thumbY, trackX + 1, trackBottom, COLOR_ACCENT);
        circle(g, trackX, thumbY, 3, COLOR_ACCENT);
        drawVolumeIcon(g, trackX, top + VOL_H - 14, true);
    }

    private void drawClose(GuiGraphics g, int x, int y, int size, int color) {
        for (int i = 0; i < size; i++) {
            g.fill(x + i, y + i, x + i + 1, y + i + 1, color);
            g.fill(x + size - 1 - i, y + i, x + size - i, y + i + 1, color);
        }
    }

    private void drawPlayButton(GuiGraphics g, int cx, int cy, boolean hover) {
        boolean playing = MusicPlayer.isPlaying();
        if (hover) {
            circle(g, cx, cy, 13, 0x22FFFFFF);
        }
        circle(g, cx, cy, hover ? 12 : 11, playing ? 0xFF1A8A55 : COLOR_ACCENT);
        if (playing) {
            g.fill(cx - 4, cy - 4, cx + 4, cy + 4, 0xFF10261A);
        } else {
            triRight(g, cx - 3, cy - 5, 6, 11, 0xFF10261A);
        }
    }

    private void drawLoopIcon(GuiGraphics g, int cx, int cy, int color) {
        g.fill(cx - 6, cy - 5, cx + 6, cy - 3, color);
        g.fill(cx - 6, cy + 3, cx + 6, cy + 5, color);
        g.fill(cx - 6, cy - 3, cx - 4, cy + 3, color);
        g.fill(cx + 4, cy - 3, cx + 6, cy + 3, color);
        triRight(g, cx + 2, cy + 1, 5, 6, color);
    }

    private void drawFolder(GuiGraphics g, int cx, int cy, int color) {
        g.fill(cx - 7, cy - 2, cx + 7, cy + 5, color);
        g.fill(cx - 7, cy - 5, cx - 1, cy - 2, color);
        g.fill(cx - 6, cy - 1, cx + 6, cy + 4, 0xFF1E1E1E);
    }

    /** 鼠标是否落在矩形内。 */
    private boolean over(double mouseX, double mouseY, int x, int y, int w, int h) {
        return mouseX >= x && mouseX <= x + w && mouseY >= y && mouseY <= y + h;
    }

    private void circle(GuiGraphics g, int cx, int cy, int r, int color) {
        for (int dy = -r; dy <= r; dy++) {
            int dx = (int) Math.sqrt(r * r - dy * dy);
            g.fill(cx - dx, cy + dy, cx + dx + 1, cy + dy + 1, color);
        }
    }

    private void triRight(GuiGraphics g, int x, int y, int w, int h, int color) {
        int half = Math.max(1, h / 2);
        for (int i = 0; i < h; i++) {
            int span = w - Math.abs(i - half) * w / half;
            if (span > 0) {
                g.fill(x, y + i, x + span, y + i + 1, color);
            }
        }
    }

    private void triLeft(GuiGraphics g, int x, int y, int w, int h, int color) {
        int half = Math.max(1, h / 2);
        for (int i = 0; i < h; i++) {
            int span = w - Math.abs(i - half) * w / half;
            if (span > 0) {
                g.fill(x + w - span, y + i, x + w, y + i + 1, color);
            }
        }
    }

    private void flash(int id) {
        this.flashId = id;
        this.flashUntil = System.currentTimeMillis() + FLASH_MS;
    }

    private void drawFlash(GuiGraphics g) {
        long left = this.flashUntil - System.currentTimeMillis();
        if (this.flashId < 0 || left <= 0) {
            return;
        }
        int alpha = (int) (70L * left / FLASH_MS);
        int color = (alpha << 24) | 0xFFFFFF;
        switch (this.flashId) {
            case 1 -> circle(g, this.xLoop, this.cy, 12, color);
            case 2 -> circle(g, this.xPrev, this.cy, 12, color);
            case 3 -> circle(g, this.xPlay, this.cy, 14, color);
            case 4 -> circle(g, this.xNext, this.cy, 12, color);
            case 5 -> g.fill(this.xFolder - 10, this.cy - 10, this.xFolder + 10, this.cy + 4, color);
            case 6 -> g.fill(this.contentRight - 80, this.py + 3, this.contentRight - 40, this.py + 17, color);
            case 7 -> g.fill(this.contentRight - 102, this.py + 3, this.contentRight - 86, this.py + 17, color);
            case 8 -> g.fill(this.contentRight - 12, this.py + 4, this.contentRight, this.py + 18, color);
            case 10 -> circle(g, this.xVolume, this.cy, 12, color);
            default -> {
            }
        }
    }

    private static String format(int seconds) {
        return String.format("%02d:%02d", seconds / 60, seconds % 60);
    }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        layout();
        int mx = (int) mouseX;
        int my = (int) mouseY;

        if (this.volumeOpen && insideVolumePopup(mx, my)) {
            applyVolume(my);
            this.draggingVolume = true;
            return true;
        }
        if (Math.abs(mx - this.xVolume) <= 14 && Math.abs(my - this.cy) <= 12) {
            this.volumeOpen = !this.volumeOpen;
            flash(10);
            return true;
        }
        if (this.volumeOpen) {
            this.volumeOpen = false;
        }

        int barLeft = this.contentLeft + 32;
        int barRight = this.contentRight - 34;
        if (!this.tracks.isEmpty() && my >= this.barY - 7 && my <= this.barY + 10
                && mx >= barLeft && mx <= barRight) {
            this.draggingProgress = true;
            updateSeekPreview(mx);
            return true;
        }

        if (mx >= this.contentRight - 12 && mx <= this.contentRight && my >= this.py + 4 && my <= this.py + 18) {
            flash(8);
            this.onClose();
            return true;
        }
        if (mx >= this.contentRight - 80 && mx <= this.contentRight - 40 && my >= this.py + 4 && my <= this.py + 18) {
            flash(6);
            reloadTracks();
            return true;
        }
        if (mx >= this.contentRight - 104 && mx <= this.contentRight - 84 && my >= this.py + 4 && my <= this.py + 18) {
            flash(7);
            LyricsOverlay.enabled = !LyricsOverlay.enabled;
            return true;
        }

        if (my >= this.infoY - 2 && my <= this.infoY + 10) {
            if (mx >= this.contentRight - 36 && mx <= this.contentRight - 24) {
                if (this.page > 0) {
                    this.page--;
                }
                return true;
            }
            if (mx >= this.contentRight - 14 && mx <= this.contentRight - 2) {
                if ((this.page + 1) * this.rows < this.tracks.size()) {
                    this.page++;
                }
                return true;
            }
        }

        if (mx >= this.contentLeft && mx <= this.contentRight && my >= this.listTop
                && my < this.listTop + this.rows * ROW_HEIGHT) {
            int row = (my - this.listTop) / ROW_HEIGHT;
            int index = this.page * this.rows + row;
            if (index >= 0 && index < this.tracks.size()) {
                this.selected = index;
                return true;
            }
        }

        if (Math.abs(mx - this.xPlay) <= 13 && Math.abs(my - this.cy) <= 13) {
            flash(3);
            if (MusicPlayer.isPlaying()) {
                MusicPlayer.pause();
            } else if (!MusicPlayer.resume()) {
                playIndex(currentIndex());
            }
            return true;
        }
        if (Math.abs(mx - this.xPrev) <= 13 && Math.abs(my - this.cy) <= 10) {
            flash(2);
            playIndex(Math.max(0, currentIndex() - 1));
            return true;
        }
        if (Math.abs(mx - this.xNext) <= 13 && Math.abs(my - this.cy) <= 10) {
            flash(4);
            playIndex(Math.min(this.tracks.size() - 1, currentIndex() + 1));
            return true;
        }
        if (Math.abs(mx - this.xLoop) <= 12 && Math.abs(my - this.cy) <= 10) {
            flash(1);
            this.loopMode = LoopMode.values()[(this.loopMode.ordinal() + 1) % LoopMode.values().length];
            return true;
        }
        if (Math.abs(mx - this.xFolder) <= 13 && Math.abs(my - this.cy) <= 12) {
            flash(5);
            openMusicFolder();
            return true;
        }
        return super.mouseClicked(mouseX, mouseY, button);
    }

    private void updateSeekPreview(int mx) {
        int barLeft = this.contentLeft + 32;
        int barRight = this.contentRight - 34;
        int total = MusicPlayer.durationSeconds();
        if (total <= 0 || barRight <= barLeft) {
            this.seekPreview = -1;
            return;
        }
        int clamped = Math.max(barLeft, Math.min(barRight, mx));
        this.seekPreview = (int) ((long) total * (clamped - barLeft) / (barRight - barLeft));
    }

    @Override
    public boolean mouseDragged(double mouseX, double mouseY, int button, double dragX, double dragY) {
        if (this.draggingProgress) {
            updateSeekPreview((int) mouseX);
            return true;
        }
        if (this.draggingVolume) {
            applyVolume((int) mouseY);
            return true;
        }
        return super.mouseDragged(mouseX, mouseY, button, dragX, dragY);
    }

    @Override
    public boolean mouseReleased(double mouseX, double mouseY, int button) {
        if (this.draggingProgress) {
            this.draggingProgress = false;
            int target = this.seekPreview;
            this.seekPreview = -1;
            if (target >= 0) {
                MusicPlayer.seek(target);
            }
            return true;
        }
        this.draggingVolume = false;
        return super.mouseReleased(mouseX, mouseY, button);
    }

    private boolean insideVolumePopup(int mx, int my) {
        int left = this.xVolume - VOL_W / 2;
        int top = this.cy - 12 - VOL_H;
        return mx >= left && mx <= left + VOL_W && my >= top && my <= top + VOL_H;
    }

    private void applyVolume(int my) {
        int top = this.cy - 12 - VOL_H + VOL_TRACK_TOP;
        int bottom = top + VOL_TRACK_HEIGHT;
        int clamped = Math.max(top, Math.min(bottom, my));
        MusicPlayer.setVolume((bottom - clamped) * 100 / VOL_TRACK_HEIGHT);
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double delta) {
        layout();
        if (Math.abs(mouseX - this.xVolume) <= 16 || insideVolumePopup((int) mouseX, (int) mouseY)) {
            MusicPlayer.setVolume(MusicPlayer.volume() + (delta > 0 ? 5 : -5));
            return true;
        }
        return super.mouseScrolled(mouseX, mouseY, delta);
    }

    private void openMusicFolder() {
        try {
            String path = MusicLibrary.musicDir().toAbsolutePath().toString();
            String os = System.getProperty("os.name", "").toLowerCase(java.util.Locale.ROOT);
            ProcessBuilder builder;
            if (os.contains("win")) {
                builder = new ProcessBuilder("explorer.exe", path);
            } else if (os.contains("mac")) {
                builder = new ProcessBuilder("open", path);
            } else {
                builder = new ProcessBuilder("xdg-open", path);
            }
            builder.start();
            CubePlayer.LOGGER.info("[CubePlayer] 打开音乐文件夹: {}", path);
        } catch (Exception e) {
            CubePlayer.LOGGER.warn("[CubePlayer] 打开音乐文件夹失败", e);
        }
    }

    private int totalPages() {
        return Math.max(1, (this.tracks.size() + Math.max(1, this.rows) - 1) / Math.max(1, this.rows));
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }
}
