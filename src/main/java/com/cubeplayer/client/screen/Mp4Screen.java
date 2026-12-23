package com.cubeplayer.client.screen;

import com.cubeplayer.CubePlayer;
import com.cubeplayer.client.LyricsOverlay;
import com.cubeplayer.client.audio.Lyrics;
import com.cubeplayer.client.audio.MusicLibrary;
import com.cubeplayer.client.audio.MusicPlayer;
import com.cubeplayer.client.book.BookLibrary;
import com.cubeplayer.client.book.Bookmarks;
import com.cubeplayer.client.dict.Dictionary;
import com.cubeplayer.client.picture.PictureLibrary;
import com.cubeplayer.client.video.VideoLibrary;
import com.cubeplayer.client.video.VideoPlayer;
import com.mojang.blaze3d.platform.NativeImage;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;

import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * MP4 电子屏幕：外层是机身，内部屏幕切换各个功能页面。
 * 底部居中 Home 键，两侧为画面翻页箭头。
 */
public class Mp4Screen extends Screen {

    private static final int COLOR_BEZEL = 0xFF23262B;
    private static final int COLOR_BEZEL_HI = 0xFF3A3F46;
    private static final int COLOR_SCREEN = 0xFF0D1318;
    private static final int COLOR_BAR = 0xFF161D24;
    private static final int COLOR_TEXT = 0xFFEDEDED;
    private static final int COLOR_DIM = 0xFF8C97A3;
    private static final int COLOR_ACCENT = 0xFF22D07A;
    private static final int COLOR_HOVER = 0x40FFFFFF;

    private static final int VIEW_HOME = 0;
    private static final int VIEW_MUSIC = 1;
    private static final int VIEW_BOOKS = 2;
    private static final int VIEW_READER = 3;
    private static final int VIEW_MARKS = 4;
    private static final int VIEW_DICT = 5;
    private static final int VIEW_VIDEOS = 6;
    private static final int VIEW_VIDEO_PLAY = 7;
    private static final int VIEW_FOLDERS = 8;
    private static final int VIEW_PICTURES = 9;
    private static final int VIEW_PICTURE = 10;
    private static final int FOLDER_COUNT = 5;
    private static final int CARD_COUNT = 6;

    /** 文件夹名（按当前语言实时取，切语言后立刻生效）。 */
    private static String folderName(int index) {
        return switch (index) {
            case 0 -> com.cubeplayer.client.L10n.t("音乐", "Music");
            case 1 -> com.cubeplayer.client.L10n.t("视频", "Video");
            case 2 -> com.cubeplayer.client.L10n.t("小说", "Books");
            case 3 -> com.cubeplayer.client.L10n.t("词典", "Dictionary");
            default -> com.cubeplayer.client.L10n.t("图片", "Pictures");
        };
    }

    /** 主界面卡片名（按当前语言实时取）。 */
    private static String cardName(int index) {
        return switch (index) {
            case 0 -> com.cubeplayer.client.L10n.t("音乐", "Music");
            case 1 -> com.cubeplayer.client.L10n.t("小说", "Books");
            case 2 -> com.cubeplayer.client.L10n.t("视频", "Video");
            case 3 -> com.cubeplayer.client.L10n.t("词典", "Dictionary");
            case 4 -> com.cubeplayer.client.L10n.t("图片", "Pictures");
            default -> com.cubeplayer.client.L10n.t("文件夹", "Folders");
        };
    }

    private static final int[] CARD_COLORS = {
            0xFFE8C34A, 0xFFD9534F, 0xFF4FA3E3, 0xFF8E7CC3, 0xFFE8913A, 0xFF57B85A
    };
    private static final int CARDS_PER_PAGE = 6;

    private static final DateTimeFormatter TIME = DateTimeFormatter.ofPattern("HH:mm", Locale.ROOT);

    private int view = VIEW_HOME;
    /** 音乐页内：0 = 播放器，1 = 歌单。 */
    private int musicTab = 0;
    private int cardPage = 0;

    private List<MusicLibrary.Track> tracks = new ArrayList<>();
    private int selectedTrack = -1;

    // 网络音乐（musicTab == 2）
    private final List<com.cubeplayer.client.audio.NetMusic.Entry> netSongs = new ArrayList<>();
    private net.minecraft.client.gui.components.EditBox netInput;
    private boolean netBusy;

    // 自建曲库服务器（musicTab == 3）
    private final List<com.cubeplayer.client.audio.SubsonicClient.Node> serverNodes = new ArrayList<>();
    private final java.util.ArrayDeque<String[]> serverStack = new java.util.ArrayDeque<>();
    private String serverDirId = null;
    private String serverDirTitle = com.cubeplayer.client.L10n.t("音乐库", "Music library");
    private boolean serverBusy;
    private boolean serverEditing;
    private net.minecraft.client.gui.components.EditBox svcUrl;
    private net.minecraft.client.gui.components.EditBox svcUser;
    private net.minecraft.client.gui.components.EditBox svcPass;

    // 网页播放（musicTab == 4）
    private net.minecraft.client.gui.components.EditBox webInput;
    private boolean webFullscreen;
    private String webUrl = "";
    private int webAreaX;
    private int webAreaY;
    private int webAreaW;
    private int webAreaH;
    private int webPixelsW = -1;
    private int webPixelsH = -1;
    private boolean webDragging;

    // 小说
    private List<BookLibrary.Book> books = new ArrayList<>();
    private List<String> readerLines = new ArrayList<>();
    private int readerPage = 0;
    private String readerTitle = "";
    private int readerBookIndex = -1;
    private net.minecraft.client.gui.components.EditBox pageInput;
    private final List<Integer> marks = new ArrayList<>();
    private int markSelected = -1;
    private boolean confirmOpen = false;
    private String confirmName = "";
    private int confirmPage = 0;

    // 词典
    private net.minecraft.client.gui.components.EditBox dictInput;
    private String dictQuery = "";
    private final List<String> dictLines = new ArrayList<>();
    private final List<String> dictSuggest = new ArrayList<>();

    // 视频
    private static final ResourceLocation VIDEO_TEX = ResourceLocation.tryBuild("cubeplayer", "video_frame");
    private List<VideoLibrary.Video> videos = new ArrayList<>();
    private int videoIndex = -1;
    private DynamicTexture videoTex;
    private int texW;
    private int texH;
    private long texSeq = -1L;
    // 图片
    private static final ResourceLocation PICTURE_TEX = ResourceLocation.tryBuild("cubeplayer", "picture_view");
    private List<PictureLibrary.Picture> pictures = new ArrayList<>();
    private int pictureIndex = -1;
    private DynamicTexture pictureTex;
    private int picW;
    private int picH;
    private boolean draggingVideoBar;
    private double videoSeekPreview = -1;
    private boolean videoVolumeOpen;
    private boolean draggingVideoVolume;
    private boolean videoFullscreen;
    /** 视频旋转角度（0/90/180/270），只影响显示，不改变解码。 */
    private int videoRotation;
    private static final int VIDEO_VOL_W = 22;
    private static final int VIDEO_VOL_H = 74;
    private static final int VIDEO_VOL_TRACK = 48;

    private int px;
    private int py;
    private int panelW;
    private int panelH;
    private final int bezel = 8;
    private int screenX;
    private int screenY;
    private int screenW;
    private int screenH;
    private int homeX;
    private int homeY;
    private int arrowLeftX;
    private int arrowRightX;
    private final int[] cardX = new int[6];
    private final int[] cardY = new int[6];
    private int cardW;
    private int cardH;

    private String hint = "";
    private long hintUntil = 0L;
    private int flashId = -1;
    private long flashUntil = 0L;
    private static final long FLASH_MS = 140L;

    private boolean draggingProgress = false;
    private int seekPreview = -1;
    private int loopMode = 0;

    public Mp4Screen() {
        super(Component.translatable("screen.cubeplayer.mp4"));
    }

    private void layout() {
        this.panelW = Math.min(250, this.width - 40);
        this.panelH = Math.min(340, this.height - 28);
        this.px = (this.width - this.panelW) / 2;
        this.py = (this.height - this.panelH) / 2;

        this.screenX = this.px + this.bezel;
        this.screenY = this.py + this.bezel;
        this.screenW = this.panelW - this.bezel * 2;
        this.screenH = this.panelH - this.bezel * 2 - 18;
        this.homeX = this.px + this.panelW / 2;
        this.homeY = this.py + this.panelH - 11;
        this.arrowLeftX = this.homeX - 30;
        this.arrowRightX = this.homeX + 30;

        int left = this.screenX + 8;
        int right = this.screenX + this.screenW - 8;
        int top = this.screenY + 22;
        int bottom = this.screenY + this.screenH - 8;
        this.cardW = (right - left - 6) / 2;
        this.cardH = (bottom - top - 12) / 3;
        for (int i = 0; i < 6; i++) {
            this.cardX[i] = left + (i % 2) * (this.cardW + 6);
            this.cardY[i] = top + (i / 2) * (this.cardH + 6);
        }
    }

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        layout();
        if (mcefLoaded()) {
            try {
                com.cubeplayer.client.web.WebSession.tick();
            } catch (Throwable ignored) {
            }
        }
        // 全屏播放：铺满整个窗口，只保留极简控制条
        if (this.view == VIEW_VIDEO_PLAY && this.videoFullscreen) {
            drawVideoFullscreen(g, mouseX, mouseY);
            drawHint(g);
            return;
        }
        // 网页全屏：铺满整个窗口
        if (this.view == VIEW_MUSIC && this.musicTab == 4 && this.webFullscreen) {
            drawWebFullscreen(g, mouseX, mouseY);
            drawHint(g);
            return;
        }
        drawDevice(g);
        drawStatusBar(g);

        if (this.view == VIEW_HOME) {
            drawHome(g, mouseX, mouseY);
        } else if (this.view == VIEW_MUSIC) {
            drawMusic(g, mouseX, mouseY);
        } else if (this.view == VIEW_BOOKS) {
            drawBooks(g, mouseX, mouseY);
        } else if (this.view == VIEW_MARKS) {
            drawMarks(g, mouseX, mouseY);
        } else if (this.view == VIEW_DICT) {
            drawDictView(g, mouseX, mouseY);
        } else if (this.view == VIEW_VIDEOS) {
            drawVideos(g, mouseX, mouseY);
        } else if (this.view == VIEW_VIDEO_PLAY) {
            drawVideoPlay(g, mouseX, mouseY);
        } else if (this.view == VIEW_FOLDERS) {
            drawFolders(g, mouseX, mouseY);
        } else if (this.view == VIEW_PICTURES) {
            drawPictures(g, mouseX, mouseY);
        } else if (this.view == VIEW_PICTURE) {
            drawPictureView(g, mouseX, mouseY);
        } else {
            drawReader(g, mouseX, mouseY);
        }
        if (this.pageInput != null) {
            this.pageInput.setVisible(this.view == VIEW_READER && !this.confirmOpen);
        }
        if (this.dictInput != null) {
            this.dictInput.setVisible(this.view == VIEW_DICT && !this.confirmOpen);
        }
        if (this.netInput != null) {
            this.netInput.setVisible(this.view == VIEW_MUSIC && this.musicTab == 2 && !this.confirmOpen);
        }
        boolean svcVisible = this.view == VIEW_MUSIC && this.musicTab == 3 && this.serverEditing
                && !this.confirmOpen;
        if (this.svcUrl != null) {
            this.svcUrl.setVisible(svcVisible);
        }
        if (this.svcUser != null) {
            this.svcUser.setVisible(svcVisible);
        }
        if (this.svcPass != null) {
            this.svcPass.setVisible(svcVisible);
        }
        if (this.webInput != null) {
            this.webInput.setVisible(this.view == VIEW_MUSIC && this.musicTab == 4
                    && !this.webFullscreen && !this.confirmOpen);
        }
        if (this.confirmOpen) {
            drawConfirm(g, mouseX, mouseY);
        }

        drawBottomControls(g, mouseX, mouseY);
        drawHint(g);
        drawFlash(g);
        super.render(g, mouseX, mouseY, partialTick);
    }

    private void drawDevice(GuiGraphics g) {
        g.fill(this.px, this.py, this.px + this.panelW, this.py + this.panelH, COLOR_BEZEL);
        g.fill(this.px, this.py, this.px + this.panelW, this.py + 2, COLOR_BEZEL_HI);
        g.fill(this.px, this.py + this.panelH - 2, this.px + this.panelW, this.py + this.panelH, 0xFF15181C);
        g.fill(this.screenX, this.screenY, this.screenX + this.screenW, this.screenY + this.screenH, COLOR_SCREEN);
    }

    private void drawStatusBar(GuiGraphics g) {
        g.fill(this.screenX, this.screenY, this.screenX + this.screenW, this.screenY + 16, COLOR_BAR);
        g.drawString(this.font, LocalTime.now().format(TIME), this.screenX + 6, this.screenY + 4, COLOR_TEXT, false);
        g.drawString(this.font, "MP4", this.screenX + 40, this.screenY + 4, COLOR_DIM, false);
        drawBattery(g, this.screenX + this.screenW - 20, this.screenY + 5);
    }

    /** 底部：翻页箭头 + 居中 Home 键。 */
    private void drawBottomControls(GuiGraphics g, int mouseX, int mouseY) {
        int pages = totalPages();
        boolean canLeft = this.view == VIEW_HOME && pages > 1 && this.cardPage > 0;
        boolean canRight = this.view == VIEW_HOME && pages > 1 && this.cardPage < pages - 1;
        int base = canLeft ? COLOR_DIM : 0xFF3A3F46;
        triLeft(g, this.arrowLeftX - 3, this.homeY - 4, 5, 8, base);
        triRight(g, this.arrowRightX - 2, this.homeY - 4, 5, 8, canRight ? COLOR_DIM : 0xFF3A3F46);
        if (hovered(mouseX, mouseY, this.arrowLeftX - 6, this.homeY - 8, 12, 16) && canLeft) {
            g.fill(this.arrowLeftX - 6, this.homeY - 8, this.arrowLeftX + 6, this.homeY + 8, COLOR_HOVER);
        }
        if (hovered(mouseX, mouseY, this.arrowRightX - 6, this.homeY - 8, 12, 16) && canRight) {
            g.fill(this.arrowRightX - 6, this.homeY - 8, this.arrowRightX + 6, this.homeY + 8, COLOR_HOVER);
        }

        boolean hoverHome = hovered(mouseX, mouseY, this.homeX - 9, this.homeY - 9, 18, 18);
        circle(g, this.homeX, this.homeY, 7, hoverHome ? 0xFF5A6068 : COLOR_BEZEL_HI);
        circle(g, this.homeX, this.homeY, 5, COLOR_BEZEL);
        if (hoverHome) {
            circle(g, this.homeX, this.homeY, 8, 0x30FFFFFF);
        }
    }

    private void drawHome(GuiGraphics g, int mouseX, int mouseY) {
        int start = this.cardPage * CARDS_PER_PAGE;
        for (int i = 0; i < CARD_COUNT - start && i < CARDS_PER_PAGE; i++) {
            int index = start + i;
            int slot = i;
            int x = this.cardX[slot];
            int y = this.cardY[slot];
            g.fill(x, y, x + this.cardW, y + this.cardH, CARD_COLORS[index % CARD_COLORS.length]);
            g.fill(x, y, x + this.cardW, y + 1, 0x40FFFFFF);
            g.fill(x, y + this.cardH - 1, x + this.cardW, y + this.cardH, 0x40000000);

            int iconX = x + 6;
            int iconY = y + 6;
            switch (index) {
                case 0 -> drawRecord(g, iconX + 8, iconY + 8);
                case 1 -> drawBook(g, iconX, iconY);
                case 2 -> drawVideo(g, iconX, iconY);
                case 3 -> drawDict(g, iconX, iconY);
                case 4 -> drawPictureIcon(g, iconX, iconY);
                default -> drawFolder(g, iconX + 8, iconY + 8);
            }
            g.drawString(this.font, this.font.plainSubstrByWidth(cardName(index), this.cardW - 8),
                    x + 5, y + this.cardH - 14, 0xFF1B1B1B, false);

            if (hovered(mouseX, mouseY, x, y, this.cardW, this.cardH)) {
                g.fill(x, y, x + this.cardW, y + this.cardH, COLOR_HOVER);
            }
        }
    }

    private void drawMusic(GuiGraphics g, int mouseX, int mouseY) {
        int left = this.screenX + 8;
        int right = this.screenX + this.screenW - 8;
        int width = right - left;

        // 顶部栏
        boolean backHover = hovered(mouseX, mouseY, left - 3, this.screenY + 16, 12, 14);
        g.drawString(this.font, "<", left, this.screenY + 20, backHover ? COLOR_ACCENT : COLOR_TEXT, false);
        String title = MusicPlayer.currentName() == null ? com.cubeplayer.client.L10n.t("未在播放", "Not playing") : MusicPlayer.currentName();
        g.drawString(this.font, this.font.plainSubstrByWidth(title, width - 58), left + 10, this.screenY + 20,
                COLOR_TEXT, false);

        // 歌词开关（仅播放器页显示）
        if (this.musicTab == 0) {
            boolean lyricHover = hovered(mouseX, mouseY, right - 22, this.screenY + 16, 12, 14);
            g.drawString(this.font, com.cubeplayer.client.L10n.t("词", "Lyr"), right - 22, this.screenY + 20,
                    LyricsOverlay.enabled ? COLOR_ACCENT : (lyricHover ? COLOR_TEXT : COLOR_DIM), false);
        }
        // 歌单开关（图标：三条横线 / 播放三角）
        boolean listHover = hovered(mouseX, mouseY, right - 12, this.screenY + 16, 12, 14);
        int listColor = listHover ? COLOR_ACCENT : COLOR_DIM;
        if (this.musicTab == 0) {
            for (int i = 0; i < 3; i++) {
                g.fill(right - 10, this.screenY + 19 + i * 3, right - 1, this.screenY + 20 + i * 3, listColor);
            }
        } else {
            triRight(g, right - 8, this.screenY + 18, 5, 9, listColor);
        }

        if (this.musicTab == 1) {
            drawPlaylist(g, mouseX, mouseY, left, right);
            return;
        }
        if (this.musicTab == 2) {
            drawNetMusic(g, mouseX, mouseY, left, right);
            return;
        }
        if (this.musicTab == 3) {
            drawServerMusic(g, mouseX, mouseY, left, right);
            return;
        }
        if (this.musicTab == 4) {
            drawWebPage(g, mouseX, mouseY, left, right);
            return;
        }

        // 歌词
        int lyricTop = this.screenY + 46;
        if (Lyrics.hasLyrics()) {
            int elapsed = MusicPlayer.elapsedSeconds();
            g.drawCenteredString(this.font, this.font.plainSubstrByWidth(Lyrics.current(elapsed), width),
                    (left + right) / 2, lyricTop, COLOR_ACCENT);
            g.drawCenteredString(this.font, this.font.plainSubstrByWidth(Lyrics.next(elapsed), width),
                    (left + right) / 2, lyricTop + 14, COLOR_DIM);
        } else {
            g.drawCenteredString(this.font, com.cubeplayer.client.L10n.t("无歌词", "No lyrics"), (left + right) / 2, lyricTop + 4, COLOR_DIM);
        }
        g.drawCenteredString(this.font, MusicPlayer.isPlaying() ? com.cubeplayer.client.L10n.t("正在播放", "Playing") : com.cubeplayer.client.L10n.t("未播放", "Stopped"),
                (left + right) / 2, lyricTop + 38, COLOR_DIM);

        // 进度
        int barY = this.screenY + this.screenH - 64;
        int total = MusicPlayer.durationSeconds();
        int elapsed = MusicPlayer.elapsedSeconds();
        int preview = this.draggingProgress && this.seekPreview >= 0 ? this.seekPreview : elapsed;
        g.drawString(this.font, format(preview), left, barY - 10, COLOR_DIM, false);
        g.fill(left, barY, right, barY + 4, 0xFF2C3A46);
        if (total > 0) {
            int filled = (int) ((long) width * Math.min(preview, total) / total);
            g.fill(left, barY, left + filled, barY + 4, this.draggingProgress ? 0xFFFFC048 : COLOR_ACCENT);
        }
        String totalText = total > 0 ? format(total) : "--:--";
        g.drawString(this.font, totalText, right - this.font.width(totalText), barY - 10, COLOR_DIM, false);

        // 控制条
        int cy = this.screenY + this.screenH - 32;
        int cx = (left + right) / 2;
        int hoverPrev = Math.abs(mouseX - (cx - 40)) <= 12 && Math.abs(mouseY - cy) <= 12 ? 1 : 0;
        int hoverPlay = Math.abs(mouseX - cx) <= 12 && Math.abs(mouseY - cy) <= 12 ? 1 : 0;
        int hoverNext = Math.abs(mouseX - (cx + 40)) <= 12 && Math.abs(mouseY - cy) <= 12 ? 1 : 0;

        triLeft(g, cx - 44, cy - 5, 6, 11, hoverPrev == 1 ? COLOR_ACCENT : COLOR_TEXT);
        g.fill(cx - 37, cy - 6, cx - 35, cy + 6, hoverPrev == 1 ? COLOR_ACCENT : COLOR_TEXT);

        int playColor = MusicPlayer.isPlaying() ? 0xFF1A8A55 : COLOR_ACCENT;
        circle(g, cx, cy, hoverPlay == 1 ? 11 : 10, playColor);
        if (MusicPlayer.isPlaying()) {
            g.fill(cx - 3, cy - 4, cx - 1, cy + 4, 0xFF10261A);
            g.fill(cx + 2, cy - 4, cx + 4, cy + 4, 0xFF10261A);
        } else {
            triRight(g, cx - 3, cy - 5, 6, 11, 0xFF10261A);
        }

        triRight(g, cx + 35, cy - 5, 6, 11, hoverNext == 1 ? COLOR_ACCENT : COLOR_TEXT);
        g.fill(cx + 42, cy - 6, cx + 44, cy + 6, hoverNext == 1 ? COLOR_ACCENT : COLOR_TEXT);

        boolean loopHover = hovered(mouseX, mouseY, right - 24, cy - 8, 16, 16);
        g.drawString(this.font, loopLabel(), right - 20, cy - 4, loopHover ? COLOR_ACCENT : COLOR_DIM, false);
    }

    /** 歌单页：本地 / 网络两个来源。 */
    private void drawPlaylist(GuiGraphics g, int mouseX, int mouseY, int left, int right) {
        drawMusicTabs(g, mouseX, mouseY, left, right);
        if (this.tracks.isEmpty()) {
            g.drawCenteredString(this.font, com.cubeplayer.client.L10n.t("没有找到歌曲", "No songs found"), (left + right) / 2, this.screenY + 66, COLOR_DIM);
            g.drawCenteredString(this.font, com.cubeplayer.client.L10n.t("把 .mp3 放进 cubeplayer/music", "Put .mp3 files in cubeplayer/music"), (left + right) / 2, this.screenY + 82,
                    COLOR_DIM);
            return;
        }
        int top = this.screenY + 50;
        int rowH = 12;
        int maxRows = Math.max(1, (this.screenY + this.screenH - 40 - top) / rowH);
        for (int i = 0; i < Math.min(maxRows, this.tracks.size()); i++) {
            int rowY = top + i * rowH;
            boolean hover = hovered(mouseX, mouseY, left, rowY - 2, right - left, rowH);
            boolean isCurrent = this.selectedTrack == i;
            if (hover) {
                g.fill(left, rowY - 2, right, rowY + rowH - 2, 0xFF1F3A4A);
            } else if (isCurrent) {
                g.fill(left, rowY - 2, right, rowY + rowH - 2, 0xFF1F4D38);
            }
            String label = (i + 1) + ". " + this.tracks.get(i).displayName();
            g.drawString(this.font, this.font.plainSubstrByWidth(label, right - left - 4), left + 2, rowY,
                    isCurrent ? COLOR_ACCENT : COLOR_TEXT, false);
        }
    }

    /** 歌单页顶部的「本地 / 网络 / 服务 / 平台」切换。 */
    private void drawMusicTabs(GuiGraphics g, int mouseX, int mouseY, int left, int right) {
        int y = this.screenY + 34;
        boolean localHover = hovered(mouseX, mouseY, left, y - 2, 26, 12);
        boolean netHover = hovered(mouseX, mouseY, left + 30, y - 2, 26, 12);
        boolean svcHover = hovered(mouseX, mouseY, left + 60, y - 2, 26, 12);
        boolean webHover = hovered(mouseX, mouseY, left + 90, y - 2, 26, 12);
        boolean local = this.musicTab == 1;
        boolean net = this.musicTab == 2;
        g.drawString(this.font, com.cubeplayer.client.L10n.t("本地", "Local"), left, y, local ? COLOR_ACCENT : (localHover ? COLOR_TEXT : COLOR_DIM), false);
        g.drawString(this.font, com.cubeplayer.client.L10n.t("网络", "Online"), left + 30, y, net ? COLOR_ACCENT : (netHover ? COLOR_TEXT : COLOR_DIM), false);
        g.drawString(this.font, com.cubeplayer.client.L10n.t("服务", "Server"), left + 60, y, this.musicTab == 3 ? COLOR_ACCENT
                : (svcHover ? COLOR_TEXT : COLOR_DIM), false);
        g.drawString(this.font, com.cubeplayer.client.L10n.t("平台", "Web"), left + 90, y, this.musicTab == 4 ? COLOR_ACCENT
                : (webHover ? COLOR_TEXT : COLOR_DIM), false);
        int ux = local ? left : (net ? left + 30 : (this.musicTab == 4 ? left + 90 : left + 60));
        g.fill(ux, y + 10, ux + 22, y + 11, COLOR_ACCENT);
    }

    /** 网络音乐页：粘贴直链 / M3U 地址，或点击已保存的条目播放。 */
    private void drawNetMusic(GuiGraphics g, int mouseX, int mouseY, int left, int right) {
        drawMusicTabs(g, mouseX, mouseY, left, right);

        int inputY = this.screenY + 48;
        if (this.netInput != null) {
            this.netInput.setX(left);
            this.netInput.setY(inputY);
            this.netInput.setWidth(Math.max(40, right - left - 22));
        }
        boolean addHover = hovered(mouseX, mouseY, right - 20, inputY - 2, 20, 16);
        g.drawString(this.font, com.cubeplayer.client.L10n.t("加", "Add"), right - 12, inputY + 2, addHover ? COLOR_ACCENT : COLOR_TEXT, false);

        int listTop = inputY + 20;
        if (this.netBusy) {
            g.drawCenteredString(this.font, com.cubeplayer.client.L10n.t("正在解析地址…", "Resolving…"), (left + right) / 2, listTop + 6, COLOR_DIM);
            return;
        }
        if (this.netSongs.isEmpty()) {
            g.drawCenteredString(this.font, com.cubeplayer.client.L10n.t("还没有网络音乐", "No online music yet"), (left + right) / 2, listTop + 6, COLOR_DIM);
            g.drawCenteredString(this.font, com.cubeplayer.client.L10n.t("粘贴 mp3 直链或 M3U 地址后点「加」", "Paste an mp3 URL or M3U, then click Add"), (left + right) / 2,
                    listTop + 22, COLOR_DIM);
            return;
        }
        int rowH = 12;
        int maxRows = Math.max(1, (this.screenY + this.screenH - 26 - listTop) / rowH);
        for (int i = 0; i < Math.min(maxRows, this.netSongs.size()); i++) {
            int rowY = listTop + i * rowH;
            boolean hover = hovered(mouseX, mouseY, left, rowY - 2, right - left - 14, rowH);
            if (hover) {
                g.fill(left, rowY - 2, right - 14, rowY + rowH - 2, 0xFF1F3A4A);
            }
            String label = (i + 1) + ". " + this.netSongs.get(i).name();
            g.drawString(this.font, this.font.plainSubstrByWidth(label, right - left - 18), left + 2, rowY,
                    COLOR_TEXT, false);
            boolean trashHover = hovered(mouseX, mouseY, right - 14, rowY - 2, 14, rowH);
            drawTrash(g, right - 7, rowY, trashHover ? 0xFFE06C6C : COLOR_DIM);
        }
    }

    /** 自建曲库（Subsonic / Navidrome）：配置表单或目录浏览。 */
    private void drawServerMusic(GuiGraphics g, int mouseX, int mouseY, int left, int right) {
        drawMusicTabs(g, mouseX, mouseY, left, right);
        com.cubeplayer.client.audio.SubsonicClient.load();
        if (!com.cubeplayer.client.audio.SubsonicClient.configured()) {
            this.serverEditing = true;
        }
        if (this.serverEditing) {
            int y = this.screenY + 46;
            int width = Math.max(40, right - left - 4);
            if (this.svcUrl != null) {
                this.svcUrl.setX(left);
                this.svcUrl.setY(y + 10);
                this.svcUrl.setWidth(width);
            }
            if (this.svcUser != null) {
                this.svcUser.setX(left);
                this.svcUser.setY(y + 36);
                this.svcUser.setWidth(width);
            }
            if (this.svcPass != null) {
                this.svcPass.setX(left);
                this.svcPass.setY(y + 62);
                this.svcPass.setWidth(width);
            }
            g.drawString(this.font, com.cubeplayer.client.L10n.t("地址（如 http://192.168.1.10:4533）", "Address (e.g. http://192.168.1.10:4533)"), left, y, COLOR_DIM, false);
            g.drawString(this.font, com.cubeplayer.client.L10n.t("用户", "User"), left, y + 26, COLOR_DIM, false);
            g.drawString(this.font, com.cubeplayer.client.L10n.t("密码", "Password"), left, y + 52, COLOR_DIM, false);

            boolean btnHover = hovered(mouseX, mouseY, right - 44, y + 80, 44, 13);
            g.fill(right - 44, y + 80, right, y + 93, btnHover ? 0xFF2E7D57 : 0xFF22333D);
            g.drawCenteredString(this.font, com.cubeplayer.client.L10n.t("连接", "Connect"), right - 22, y + 83, btnHover ? 0xFFFFFFFF : COLOR_TEXT);
            g.drawCenteredString(this.font, this.serverBusy ? com.cubeplayer.client.L10n.t("正在连接…", "Connecting…") : com.cubeplayer.client.L10n.t("需 Navidrome / Airsonic 等服务器", "Needs a Navidrome / Airsonic server"),
                    (left + right) / 2, y + 100, COLOR_DIM);
            return;
        }

        int top = this.screenY + 48;
        boolean upHover = hovered(mouseX, mouseY, left, top - 2, 30, 12);
        g.drawString(this.font, com.cubeplayer.client.L10n.t("<上级", "< Up"), left, top, upHover ? COLOR_ACCENT : COLOR_DIM, false);
        String title = this.font.plainSubstrByWidth(this.serverDirTitle, Math.max(20, right - left - 62));
        g.drawString(this.font, title, left + 34, top, COLOR_TEXT, false);
        boolean cfgHover = hovered(mouseX, mouseY, right - 22, top - 2, 22, 12);
        g.drawString(this.font, com.cubeplayer.client.L10n.t("配置", "Config"), right - 22, top, cfgHover ? COLOR_ACCENT : COLOR_DIM, false);

        int listTop = top + 16;
        if (this.serverBusy) {
            g.drawCenteredString(this.font, com.cubeplayer.client.L10n.t("正在加载…", "Loading…"), (left + right) / 2, listTop + 6, COLOR_DIM);
            return;
        }
        if (this.serverNodes.isEmpty()) {
            g.drawCenteredString(this.font, com.cubeplayer.client.L10n.t("这里没有内容", "Nothing here"), (left + right) / 2, listTop + 6, COLOR_DIM);
            g.drawCenteredString(this.font, com.cubeplayer.client.L10n.t("只显示文件夹与 mp3 文件", "Only folders and mp3 files"), (left + right) / 2, listTop + 22, COLOR_DIM);
            return;
        }
        int rowH = 12;
        int maxRows = Math.max(1, (this.screenY + this.screenH - 26 - listTop) / rowH);
        for (int i = 0; i < Math.min(maxRows, this.serverNodes.size()); i++) {
            int rowY = listTop + i * rowH;
            boolean hover = hovered(mouseX, mouseY, left, rowY - 2, right - left, rowH);
            if (hover) {
                g.fill(left, rowY - 2, right, rowY + rowH - 2, 0xFF1F3A4A);
            }
            com.cubeplayer.client.audio.SubsonicClient.Node node = this.serverNodes.get(i);
            String label = (node.dir() ? "▸ " : "  ") + node.title();
            g.drawString(this.font, this.font.plainSubstrByWidth(label, right - left - 4), left + 2, rowY,
                    node.dir() ? COLOR_TEXT : 0xFFBFD3DF, false);
        }
    }

    /** 小说列表页。 */
    private void drawBooks(GuiGraphics g, int mouseX, int mouseY) {
        int left = this.screenX + 8;
        int right = this.screenX + this.screenW - 8;
        boolean backHover = hovered(mouseX, mouseY, left - 3, this.screenY + 16, 12, 14);
        g.drawString(this.font, "<", left, this.screenY + 20, backHover ? COLOR_ACCENT : COLOR_TEXT, false);
        g.drawString(this.font, com.cubeplayer.client.L10n.t("小说", "Books"), left + 10, this.screenY + 20, COLOR_TEXT, false);

        if (this.books.isEmpty()) {
            g.drawCenteredString(this.font, com.cubeplayer.client.L10n.t("书架是空的", "Bookshelf is empty"), (left + right) / 2, this.screenY + 60, COLOR_DIM);
            g.drawCenteredString(this.font, com.cubeplayer.client.L10n.t("把 .txt 放进 cubeplayer/books", "Put .txt files in cubeplayer/books"), (left + right) / 2, this.screenY + 76,
                    COLOR_DIM);
            return;
        }
        int top = this.screenY + 40;
        int rowH = 13;
        int maxRows = Math.max(1, (this.screenY + this.screenH - 30 - top) / rowH);
        for (int i = 0; i < Math.min(maxRows, this.books.size()); i++) {
            int rowY = top + i * rowH;
            boolean hover = hovered(mouseX, mouseY, left, rowY - 2, right - left, rowH);
            if (hover) {
                g.fill(left, rowY - 2, right, rowY + rowH - 2, 0xFF1F3A4A);
            }
            String label = (i + 1) + ". " + this.books.get(i).name();
            g.drawString(this.font, this.font.plainSubstrByWidth(label, right - left - 4), left + 2, rowY,
                    COLOR_TEXT, false);
        }
    }

    private int readerRows() {
        int textTop = this.screenY + 54;
        int bottom = this.screenY + this.screenH - 30;
        return Math.max(1, (bottom - textTop) / 10);
    }

    @Override
    protected void init() {
        this.pageInput = new net.minecraft.client.gui.components.EditBox(this.font, 0, 0, 34, 12,
                Component.literal(com.cubeplayer.client.L10n.t("页码", "Page")));
        this.pageInput.setMaxLength(5);
        this.pageInput.setFilter(text -> text.isEmpty() || text.matches("\\d{1,5}"));
        this.addRenderableWidget(this.pageInput);
        this.pageInput.setVisible(false);

        this.dictInput = new net.minecraft.client.gui.components.EditBox(this.font, 0, 0, 90, 12,
                Component.literal(com.cubeplayer.client.L10n.t("英文/中文", "English/Chinese")));
        this.dictInput.setMaxLength(24);
        this.dictInput.setFilter(text -> text.matches("[\\u4e00-\\u9fa5A-Za-z'\\- ]{0,24}"));
        this.addRenderableWidget(this.dictInput);
        this.dictInput.setVisible(false);

        this.netInput = new net.minecraft.client.gui.components.EditBox(this.font, 0, 0, 80, 12,
                Component.literal(com.cubeplayer.client.L10n.t("mp3 直链或 m3u", "mp3 URL or m3u")));
        this.netInput.setMaxLength(200);
        this.netInput.setFilter(text -> text.length() <= 200);
        this.addRenderableWidget(this.netInput);
        this.netInput.setVisible(false);

        this.svcUrl = new net.minecraft.client.gui.components.EditBox(this.font, 0, 0, 100, 12,
                Component.literal(com.cubeplayer.client.L10n.t("http://服务器:4533", "http://server:4533")));
        this.svcUrl.setMaxLength(120);
        this.svcUrl.setFilter(text -> text.length() <= 120);
        this.addRenderableWidget(this.svcUrl);
        this.svcUrl.setVisible(false);

        this.svcUser = new net.minecraft.client.gui.components.EditBox(this.font, 0, 0, 100, 12,
                Component.literal(com.cubeplayer.client.L10n.t("用户名", "Username")));
        this.svcUser.setMaxLength(40);
        this.svcUser.setFilter(text -> text.length() <= 40);
        this.addRenderableWidget(this.svcUser);
        this.svcUser.setVisible(false);

        this.svcPass = new net.minecraft.client.gui.components.EditBox(this.font, 0, 0, 100, 12,
                Component.literal(com.cubeplayer.client.L10n.t("密码", "Password")));
        this.svcPass.setMaxLength(60);
        this.svcPass.setFilter(text -> text.length() <= 60);
        this.addRenderableWidget(this.svcPass);
        this.svcPass.setVisible(false);

        this.webInput = new net.minecraft.client.gui.components.EditBox(this.font, 0, 0, 80, 12,
                Component.literal(com.cubeplayer.client.L10n.t("网页地址", "Web address")));
        this.webInput.setMaxLength(300);
        this.webInput.setFilter(text -> text.length() <= 300);
        this.addRenderableWidget(this.webInput);
        this.webInput.setVisible(false);
    }

    /** 视频列表页。 */
    private void drawVideos(GuiGraphics g, int mouseX, int mouseY) {
        int left = this.screenX + 8;
        int right = this.screenX + this.screenW - 8;
        boolean backHover = hovered(mouseX, mouseY, left - 3, this.screenY + 16, 12, 14);
        g.drawString(this.font, "<", left, this.screenY + 20, backHover ? COLOR_ACCENT : COLOR_TEXT, false);
        g.drawString(this.font, com.cubeplayer.client.L10n.t("视频", "Video"), left + 10, this.screenY + 20, COLOR_TEXT, false);
        String count = this.videos.size() + com.cubeplayer.client.L10n.t(" 个", " items");
        g.drawString(this.font, count, right - this.font.width(count), this.screenY + 20, COLOR_DIM, false);

        if (this.videos.isEmpty()) {
            g.drawCenteredString(this.font, com.cubeplayer.client.L10n.t("还没有视频", "No videos yet"), (left + right) / 2, this.screenY + 62, COLOR_DIM);
            g.drawCenteredString(this.font, com.cubeplayer.client.L10n.t("把 .mp4 放进 cubeplayer/videos", "Put .mp4 files in cubeplayer/videos"), (left + right) / 2,
                    this.screenY + 78, COLOR_DIM);
            g.drawCenteredString(this.font, com.cubeplayer.client.L10n.t("仅支持 H.264 编码", "H.264 only"), (left + right) / 2, this.screenY + 94, COLOR_DIM);
            return;
        }
        int top = this.screenY + 40;
        int rowH = 13;
        int maxRows = Math.max(1, (this.screenY + this.screenH - 34 - top) / rowH);
        for (int i = 0; i < Math.min(maxRows, this.videos.size()); i++) {
            int rowY = top + i * rowH;
            boolean hover = hovered(mouseX, mouseY, left, rowY - 2, right - left, rowH);
            if (hover) {
                g.fill(left, rowY - 2, right, rowY + rowH - 2, 0xFF1F3A4A);
            }
            String label = (i + 1) + ". " + this.videos.get(i).name();
            g.drawString(this.font, this.font.plainSubstrByWidth(label, right - left - 4), left + 2, rowY,
                    hover ? COLOR_ACCENT : COLOR_TEXT, false);
        }
        g.drawString(this.font, com.cubeplayer.client.L10n.t("点一下播放", "Click to play"), left, this.screenY + this.screenH - 14, COLOR_DIM, false);
    }

    /** 视频播放页：画面 + 控制条。 */
    private void drawVideoPlay(GuiGraphics g, int mouseX, int mouseY) {
        int left = this.screenX + 8;
        int right = this.screenX + this.screenW - 8;
        boolean backHover = hovered(mouseX, mouseY, left - 3, this.screenY + 16, 12, 14);
        g.drawString(this.font, "<", left, this.screenY + 20, backHover ? COLOR_ACCENT : COLOR_TEXT, false);
        String title = VideoPlayer.currentName().isEmpty() ? com.cubeplayer.client.L10n.t("视频", "Video") : VideoPlayer.currentName();
        g.drawString(this.font, this.font.plainSubstrByWidth(title, right - left - 74), left + 10,
                this.screenY + 20, COLOR_TEXT, false);
        boolean rotHover = hovered(mouseX, mouseY, right - 54, this.screenY + 16, 24, 14);
        g.drawString(this.font, com.cubeplayer.client.L10n.t("转", "Rot"), right - 52, this.screenY + 20, rotHover ? COLOR_ACCENT : COLOR_DIM, false);
        boolean fsHover = hovered(mouseX, mouseY, right - 28, this.screenY + 16, 28, 14);
        g.drawString(this.font, com.cubeplayer.client.L10n.t("全屏", "Full"), right - 28, this.screenY + 20, fsHover ? COLOR_ACCENT : COLOR_DIM, false);

        int areaTop = this.screenY + 34;
        int areaBottom = this.screenY + this.screenH - 26;
        int areaW = right - left;
        int areaH = areaBottom - areaTop;
        g.fill(left, areaTop, right, areaBottom, 0xFF000000);

        updateVideoTexture();
        if (this.videoTex != null && this.texW > 0 && this.texH > 0) {
            drawVideoFrame(g, left, areaTop, areaW, areaH);
        } else if (!VideoPlayer.errorText().isEmpty()) {
            String err = this.font.plainSubstrByWidth(com.cubeplayer.client.L10n.t("播放失败：", "Playback failed: ") + VideoPlayer.errorText(), areaW - 10);
            g.drawString(this.font, err, left + 4, areaTop + 8, 0xFFFF8080, false);
            g.drawString(this.font, com.cubeplayer.client.L10n.t("需要 H.264 编码的 MP4", "Requires an H.264 MP4"), left + 4, areaTop + 22, COLOR_DIM, false);
        } else {
            g.drawCenteredString(this.font, com.cubeplayer.client.L10n.t("正在解码…", "Decoding…"), (left + right) / 2, areaTop + areaH / 2 - 4, COLOR_DIM);
        }

        // 控制条
        int cy = this.screenY + this.screenH - 16;
        int playX = left + 8;
        boolean playHover = Math.abs(mouseX - playX) <= 9 && Math.abs(mouseY - cy) <= 8;
        int ctrlColor = playHover ? COLOR_ACCENT : COLOR_TEXT;
        if (VideoPlayer.isPaused() || !VideoPlayer.isActive()) {
            triRight(g, playX - 3, cy - 5, 6, 9, ctrlColor);
        } else {
            g.fill(playX - 4, cy - 5, playX - 1, cy + 5, ctrlColor);
            g.fill(playX + 1, cy - 5, playX + 4, cy + 5, ctrlColor);
        }

        // 音量
        int volX = left + 26;
        boolean volHover = Math.abs(mouseX - volX) <= 8 && Math.abs(mouseY - cy) <= 8;
        drawVideoVolumeIcon(g, volX, cy, volHover || this.videoVolumeOpen);

        double total = VideoPlayer.durationSeconds();
        double pos = this.draggingVideoBar && this.videoSeekPreview >= 0
                ? this.videoSeekPreview : VideoPlayer.positionSeconds();
        String time = format((int) Math.round(pos)) + "/" + format((int) Math.round(total));
        int timeW = this.font.width(time);
        int barLeft = videoBarLeft();
        int barRight = videoBarRight();
        g.fill(barLeft, cy - 1, barRight, cy + 2, this.draggingVideoBar ? 0xFF4A5A66 : 0xFF2C3A46);
        if (total > 0) {
            int filled = (int) ((barRight - barLeft) * Math.min(1.0, pos / total));
            g.fill(barLeft, cy - 1, barLeft + filled, cy + 2, this.draggingVideoBar ? 0xFFFFC048 : COLOR_ACCENT);
            if (this.draggingVideoBar) {
                g.fill(barLeft + filled - 1, cy - 3, barLeft + filled + 2, cy + 4, 0xFFEDEDED);
            }
        }
        g.drawString(this.font, time, right - timeW, cy - 4, COLOR_DIM, false);

        if (this.videoVolumeOpen) {
            drawVideoVolumePopup(g);
        }
    }

    private int videoBarLeft() {
        return this.screenX + 8 + 42;
    }

    private int videoBarRight() {
        return this.screenX + this.screenW - 8 - 60;
    }

    private void drawVideoVolumeIcon(GuiGraphics g, int cx, int cy, boolean hot) {
        int color = hot ? COLOR_ACCENT : COLOR_TEXT;
        g.fill(cx - 5, cy - 2, cx - 2, cy + 2, color);
        triRight(g, cx - 2, cy - 4, 4, 8, color);
        if (VideoPlayer.volume() > 0) {
            g.fill(cx + 3, cy - 4, cx + 4, cy - 2, color);
            g.fill(cx + 3, cy + 2, cx + 4, cy + 4, color);
            g.fill(cx + 4, cy - 2, cx + 5, cy + 2, color);
        } else {
            g.fill(cx + 3, cy - 2, cx + 6, cy - 1, 0xFFCC4444);
            g.fill(cx + 3, cy + 1, cx + 6, cy + 2, 0xFFCC4444);
        }
    }

    private int videoVolLeft() {
        return this.screenX + 8 + 26 - VIDEO_VOL_W / 2;
    }

    private int videoVolTop() {
        return this.screenY + this.screenH - 16 - 10 - VIDEO_VOL_H;
    }

    private void drawVideoVolumePopup(GuiGraphics g) {
        int left = videoVolLeft();
        int top = videoVolTop();
        g.fill(left, top, left + VIDEO_VOL_W, top + VIDEO_VOL_H, 0xFF1A2129);
        g.fill(left, top, left + VIDEO_VOL_W, top + 1, COLOR_BEZEL_HI);
        g.fill(left, top + VIDEO_VOL_H - 1, left + VIDEO_VOL_W, top + VIDEO_VOL_H, COLOR_BEZEL_HI);
        String pct = VideoPlayer.volume() + "%";
        g.drawString(this.font, pct, left + (VIDEO_VOL_W - this.font.width(pct)) / 2, top + 4, COLOR_TEXT, false);
        int trackX = left + VIDEO_VOL_W / 2;
        int trackTop = top + 16;
        int trackBottom = trackTop + VIDEO_VOL_TRACK;
        g.fill(trackX - 1, trackTop, trackX + 1, trackBottom, 0xFF2C3A46);
        int thumbY = trackBottom - VIDEO_VOL_TRACK * VideoPlayer.volume() / 100;
        g.fill(trackX - 1, thumbY, trackX + 1, trackBottom, COLOR_ACCENT);
        circle(g, trackX, thumbY, 2, COLOR_ACCENT);
    }

    private void applyVideoVolume(int my) {
        int top = videoVolTop() + 16;
        int bottom = top + VIDEO_VOL_TRACK;
        int clamped = Math.max(top, Math.min(bottom, my));
        VideoPlayer.setVolume((bottom - clamped) * 100 / VIDEO_VOL_TRACK);
    }

    private void updateVideoSeekPreview(int mx) {
        updateVideoSeekPreview(mx, videoBarLeft(), videoBarRight());
    }

    private void updateVideoSeekPreview(int mx, int barLeft, int barRight) {
        double total = VideoPlayer.durationSeconds();
        if (total <= 0) {
            this.videoSeekPreview = -1;
            return;
        }
        int clamped = Math.max(barLeft, Math.min(barRight, mx));
        this.videoSeekPreview = total * (clamped - barLeft) / Math.max(1, barRight - barLeft);
    }

    /** 按当前旋转角度把视频画面等比绘制到指定区域。 */
    private void drawVideoFrame(GuiGraphics g, int areaX, int areaY, int areaW, int areaH) {
        int rot = ((this.videoRotation % 360) + 360) % 360;
        boolean swap = rot == 90 || rot == 270;
        // 旋转后画面在外接矩形里占据的宽高
        int visW = swap ? this.texH : this.texW;
        int visH = swap ? this.texW : this.texH;
        float scale = Math.min((float) areaW / visW, (float) areaH / visH);
        // 绘制时（旋转前）的尺寸：横竖与视觉尺寸相反
        int drawW = Math.max(1, (int) ((swap ? visH : visW) * scale));
        int drawH = Math.max(1, (int) ((swap ? visW : visH) * scale));
        int cx = areaX + areaW / 2;
        int cy = areaY + areaH / 2;
        var pose = g.pose();
        pose.pushPose();
        pose.translate(cx, cy, 0);
        if (rot != 0) {
            pose.mulPose(com.mojang.math.Axis.ZP.rotationDegrees(rot));
        }
        g.blit(VIDEO_TEX, -drawW / 2, -drawH / 2, drawW, drawH, 0.0F, 0.0F, this.texW, this.texH, this.texW, this.texH);
        pose.popPose();
    }

    /** 全屏播放：铺满整个游戏窗口。 */
    private void drawVideoFullscreen(GuiGraphics g, int mouseX, int mouseY) {
        g.fill(0, 0, this.width, this.height, 0xFF000000);
        updateVideoTexture();
        int barH = 36;
        int areaH = this.height - barH;
        if (this.videoTex != null && this.texW > 0 && this.texH > 0) {
            drawVideoFrame(g, 0, 0, this.width, areaH);
        } else if (!VideoPlayer.errorText().isEmpty()) {
            g.drawCenteredString(this.font, com.cubeplayer.client.L10n.t("无法播放：", "Cannot play: ") + VideoPlayer.errorText(), this.width / 2,
                    areaH / 2, 0xFFFF8080);
        } else {
            g.drawCenteredString(this.font, com.cubeplayer.client.L10n.t("正在解码…", "Decoding…"), this.width / 2, areaH / 2, COLOR_DIM);
        }

        int cy = this.height - 16;
        int playX = 18;
        boolean playHover = Math.abs(mouseX - playX) <= 10 && Math.abs(mouseY - cy) <= 9;
        int ctrl = playHover ? COLOR_ACCENT : COLOR_TEXT;
        if (VideoPlayer.isPaused() || !VideoPlayer.isActive()) {
            triRight(g, playX - 3, cy - 5, 6, 9, ctrl);
        } else {
            g.fill(playX - 4, cy - 5, playX - 1, cy + 5, ctrl);
            g.fill(playX + 1, cy - 5, playX + 4, cy + 5, ctrl);
        }

        double total = VideoPlayer.durationSeconds();
        double pos = this.draggingVideoBar && this.videoSeekPreview >= 0
                ? this.videoSeekPreview : VideoPlayer.positionSeconds();
        String time = format((int) Math.round(pos)) + "/" + format((int) Math.round(total));
        int timeW = this.font.width("00:00/" + format((int) Math.round(total)));
        int barLeft = 42;
        int barRight = this.width - timeW - 20;
        g.fill(barLeft, cy - 1, barRight, cy + 2, this.draggingVideoBar ? 0xFF4A5A66 : 0xFF2C3A46);
        if (total > 0) {
            int filled = (int) ((barRight - barLeft) * Math.min(1.0, pos / total));
            g.fill(barLeft, cy - 1, barLeft + filled, cy + 2, this.draggingVideoBar ? 0xFFFFC048 : COLOR_ACCENT);
        }
        g.drawString(this.font, time, barRight + 8, cy - 4, COLOR_DIM, false);

        boolean rotHover = hovered(mouseX, mouseY, this.width - 150, 8, 52, 14);
        g.drawString(this.font, com.cubeplayer.client.L10n.t("旋转", "Rotate"), this.width - 146, 10, rotHover ? COLOR_ACCENT : COLOR_DIM, false);
        boolean exitHover = hovered(mouseX, mouseY, this.width - 92, 8, 84, 14);
        g.drawString(this.font, com.cubeplayer.client.L10n.t("退出全屏 Esc", "Exit fullscreen Esc"), this.width - 88, 10, exitHover ? COLOR_ACCENT : COLOR_DIM, false);
    }

    private boolean handleFullscreenClick(double mouseX, double mouseY) {
        if (hovered(mouseX, mouseY, this.width - 92, 8, 84, 14)) {
            this.videoFullscreen = false;
            return true;
        }
        if (hovered(mouseX, mouseY, this.width - 150, 8, 52, 14)) {
            this.videoRotation = (this.videoRotation + 90) % 360;
            return true;
        }
        int cy = this.height - 16;
        int playX = 18;
        if (Math.abs(mouseX - playX) <= 12 && Math.abs(mouseY - cy) <= 10) {
            if (!VideoPlayer.isActive() && VideoPlayer.isFinished()) {
                VideoPlayer.seek(0);
            } else {
                VideoPlayer.togglePause();
            }
            return true;
        }
        double total = VideoPlayer.durationSeconds();
        int timeW = this.font.width("00:00/" + format((int) Math.round(total)));
        int barLeft = 42;
        int barRight = this.width - timeW - 20;
        if (Math.abs(mouseY - cy) <= 7 && mouseX >= barLeft - 2 && mouseX <= barRight + 2) {
            this.draggingVideoBar = true;
            updateVideoSeekPreview((int) mouseX, barLeft, barRight);
            return true;
        }
        return true;
    }

    private boolean handleVideoClick(double mouseX, double mouseY, int left, int right) {
        if (hovered(mouseX, mouseY, left - 3, this.screenY + 16, 12, 14)) {
            if (this.view == VIEW_VIDEO_PLAY) {
                closeVideo();
                this.view = VIEW_VIDEOS;
                loadVideos();
            } else {
                this.view = VIEW_HOME;
            }
            return true;
        }
        if (this.view == VIEW_VIDEOS) {
            int top = this.screenY + 40;
            int rowH = 13;
            int maxRows = Math.max(1, (this.screenY + this.screenH - 34 - top) / rowH);
            for (int i = 0; i < Math.min(maxRows, this.videos.size()); i++) {
                int rowY = top + i * rowH;
                if (hovered(mouseX, mouseY, left, rowY - 2, right - left, rowH)) {
                    openVideo(i);
                    return true;
                }
            }
            return true;
        }

        int cy = this.screenY + this.screenH - 16;
        int playX = left + 8;
        int volX = left + 26;
        // 音量弹窗优先
        if (this.videoVolumeOpen) {
            if (hovered(mouseX, mouseY, videoVolLeft(), videoVolTop(), VIDEO_VOL_W, VIDEO_VOL_H)) {
                applyVideoVolume((int) mouseY);
                this.draggingVideoVolume = true;
                return true;
            }
            this.videoVolumeOpen = false;
        }
        if (Math.abs(mouseX - volX) <= 9 && Math.abs(mouseY - cy) <= 9) {
            this.videoVolumeOpen = true;
            return true;
        }
        if (hovered(mouseX, mouseY, right - 28, this.screenY + 16, 28, 14)) {
            this.videoFullscreen = true;
            return true;
        }
        if (hovered(mouseX, mouseY, right - 54, this.screenY + 16, 24, 14)) {
            this.videoRotation = (this.videoRotation + 90) % 360;
            showHint(com.cubeplayer.client.L10n.t("画面旋转 ", "Rotation ") + this.videoRotation + "°");
            return true;
        }
        if (Math.abs(mouseX - playX) <= 10 && Math.abs(mouseY - cy) <= 9) {
            if (!VideoPlayer.isActive() && VideoPlayer.isFinished()) {
                // 播完后点一下重新播放
                VideoPlayer.seek(0);
            } else {
                VideoPlayer.togglePause();
            }
            return true;
        }
        int barLeft = videoBarLeft();
        int barRight = videoBarRight();
        if (Math.abs(mouseY - cy) <= 7 && mouseX >= barLeft - 2 && mouseX <= barRight + 2) {
            this.draggingVideoBar = true;
            updateVideoSeekPreview((int) mouseX);
            return true;
        }
        return true;
    }

    /** 文件夹页：列出各类资源目录，点击直接在系统里打开。 */
    private void drawFolders(GuiGraphics g, int mouseX, int mouseY) {
        int left = this.screenX + 8;
        int right = this.screenX + this.screenW - 8;
        boolean backHover = hovered(mouseX, mouseY, left - 3, this.screenY + 16, 12, 14);
        g.drawString(this.font, "<", left, this.screenY + 20, backHover ? COLOR_ACCENT : COLOR_TEXT, false);
        g.drawString(this.font, com.cubeplayer.client.L10n.t("文件夹", "Folders"), left + 10, this.screenY + 20, COLOR_TEXT, false);
        String hint = com.cubeplayer.client.L10n.t("点击打开", "Click to open");
        g.drawString(this.font, hint, right - this.font.width(hint), this.screenY + 20, COLOR_DIM, false);

        int top = this.screenY + 40;
        int rowH = 24;
        java.nio.file.Path[] dirs = folderPaths();
        for (int i = 0; i < FOLDER_COUNT; i++) {
            int rowY = top + i * rowH;
            boolean hover = hovered(mouseX, mouseY, left, rowY, right - left, rowH - 2);
            if (hover) {
                g.fill(left, rowY, right, rowY + rowH - 2, 0xFF1F3A4A);
            }
            drawFolder(g, left + 10, rowY + 9);
            g.drawString(this.font, folderName(i), left + 24, rowY + 3,
                    hover ? COLOR_ACCENT : COLOR_TEXT, false);
            String path = dirs[i].toAbsolutePath().toString();
            g.drawString(this.font, this.font.plainSubstrByWidth(path, right - left - 32),
                    left + 24, rowY + 13, COLOR_DIM, false);
        }
    }

    private boolean handleFolderClick(double mouseX, double mouseY, int left, int right) {
        if (hovered(mouseX, mouseY, left - 3, this.screenY + 16, 12, 14)) {
            this.view = VIEW_HOME;
            return true;
        }
        int top = this.screenY + 40;
        int rowH = 24;
        for (int i = 0; i < FOLDER_COUNT; i++) {
            int rowY = top + i * rowH;
            if (hovered(mouseX, mouseY, left, rowY, right - left, rowH - 2)) {
                openFolder(folderPaths()[i]);
                showHint(com.cubeplayer.client.L10n.t("已打开：", "Opened: ") + folderName(i)
                        + com.cubeplayer.client.L10n.t(" 文件夹", " folder"));
                return true;
            }
        }
        return true;
    }

    private java.nio.file.Path[] folderPaths() {
        return new java.nio.file.Path[]{
                MusicLibrary.musicDir(),
                VideoLibrary.videosDir(),
                BookLibrary.booksDir(),
                Dictionary.dictDir(),
                PictureLibrary.picturesDir()
        };
    }

    private void openFolder(java.nio.file.Path dir) {
        try {
            String path = dir.toAbsolutePath().toString();
            String os = System.getProperty("os.name", "").toLowerCase(Locale.ROOT);
            ProcessBuilder builder;
            if (os.contains("win")) {
                builder = new ProcessBuilder("explorer.exe", path);
            } else if (os.contains("mac")) {
                builder = new ProcessBuilder("open", path);
            } else {
                builder = new ProcessBuilder("xdg-open", path);
            }
            builder.start();
            CubePlayer.LOGGER.info("[CubePlayer] 打开文件夹: {}", path);
        } catch (Exception e) {
            CubePlayer.LOGGER.warn("[CubePlayer] 打开文件夹失败: {}", dir, e);
            showHint(com.cubeplayer.client.L10n.t("打开文件夹失败", "Cannot open folder"));
        }
    }

    /** 图片列表页。 */
    private void drawPictures(GuiGraphics g, int mouseX, int mouseY) {
        int left = this.screenX + 8;
        int right = this.screenX + this.screenW - 8;
        boolean backHover = hovered(mouseX, mouseY, left - 3, this.screenY + 16, 12, 14);
        g.drawString(this.font, "<", left, this.screenY + 20, backHover ? COLOR_ACCENT : COLOR_TEXT, false);
        g.drawString(this.font, com.cubeplayer.client.L10n.t("图片", "Picture"), left + 10, this.screenY + 20, COLOR_TEXT, false);
        String count = this.pictures.size() + com.cubeplayer.client.L10n.t(" 张", " pics");
        g.drawString(this.font, count, right - this.font.width(count), this.screenY + 20, COLOR_DIM, false);

        if (this.pictures.isEmpty()) {
            g.drawCenteredString(this.font, com.cubeplayer.client.L10n.t("还没有图片", "No pictures yet"), (left + right) / 2, this.screenY + 62, COLOR_DIM);
            g.drawCenteredString(this.font, com.cubeplayer.client.L10n.t("把 .png / .jpg 放进 cubeplayer/pictures", "Put .png/.jpg files in cubeplayer/pictures"), (left + right) / 2,
                    this.screenY + 78, COLOR_DIM);
            return;
        }
        int top = this.screenY + 40;
        int rowH = 13;
        int maxRows = Math.max(1, (this.screenY + this.screenH - 34 - top) / rowH);
        for (int i = 0; i < Math.min(maxRows, this.pictures.size()); i++) {
            int rowY = top + i * rowH;
            boolean hover = hovered(mouseX, mouseY, left, rowY - 2, right - left, rowH);
            if (hover) {
                g.fill(left, rowY - 2, right, rowY + rowH - 2, 0xFF1F3A4A);
            }
            String label = (i + 1) + ". " + this.pictures.get(i).name();
            g.drawString(this.font, this.font.plainSubstrByWidth(label, right - left - 4), left + 2, rowY,
                    hover ? COLOR_ACCENT : COLOR_TEXT, false);
        }
        g.drawString(this.font, com.cubeplayer.client.L10n.t("点一下查看", "Click to view"), left, this.screenY + this.screenH - 14, COLOR_DIM, false);
    }

    /** 图片查看页：等比铺满显示区，底部可翻页。 */
    private void drawPictureView(GuiGraphics g, int mouseX, int mouseY) {
        int left = this.screenX + 8;
        int right = this.screenX + this.screenW - 8;
        boolean backHover = hovered(mouseX, mouseY, left - 3, this.screenY + 16, 12, 14);
        g.drawString(this.font, "<", left, this.screenY + 20, backHover ? COLOR_ACCENT : COLOR_TEXT, false);
        String name = this.pictureIndex >= 0 && this.pictureIndex < this.pictures.size()
                ? this.pictures.get(this.pictureIndex).name() : com.cubeplayer.client.L10n.t("图片", "Picture");
        g.drawString(this.font, this.font.plainSubstrByWidth(name, right - left - 46), left + 10,
                this.screenY + 20, COLOR_TEXT, false);
        String idx = (this.pictureIndex + 1) + "/" + this.pictures.size();
        g.drawString(this.font, idx, right - this.font.width(idx), this.screenY + 20, COLOR_DIM, false);

        int areaTop = this.screenY + 34;
        int areaBottom = this.screenY + this.screenH - 22;
        int areaW = right - left;
        int areaH = areaBottom - areaTop;
        g.fill(left, areaTop, right, areaBottom, 0xFF000000);

        if (this.pictureTex != null && this.picW > 0 && this.picH > 0) {
            float scale = Math.min((float) areaW / this.picW, (float) areaH / this.picH);
            int dw = Math.max(1, (int) (this.picW * scale));
            int dh = Math.max(1, (int) (this.picH * scale));
            int dx = left + (areaW - dw) / 2;
            int dy = areaTop + (areaH - dh) / 2;
            g.blit(PICTURE_TEX, dx, dy, dw, dh, 0.0F, 0.0F, this.picW, this.picH, this.picW, this.picH);
        } else {
            g.drawCenteredString(this.font, com.cubeplayer.client.L10n.t("无法显示该图片", "Cannot display picture"), (left + right) / 2, areaTop + areaH / 2 - 4, COLOR_DIM);
        }

        int cy = this.screenY + this.screenH - 14;
        boolean prevHover = hovered(mouseX, mouseY, left, cy - 6, 20, 14);
        boolean nextHover = hovered(mouseX, mouseY, right - 20, cy - 6, 20, 14);
        triLeft(g, left, cy - 4, 5, 8, prevHover ? COLOR_ACCENT : COLOR_TEXT);
        triRight(g, right - 5, cy - 4, 5, 8, nextHover ? COLOR_ACCENT : COLOR_TEXT);
        g.drawCenteredString(this.font, com.cubeplayer.client.L10n.t("◀ 上一张    下一张 ▶", "◀ Prev    Next ▶"), (left + right) / 2, cy - 4, COLOR_DIM);
    }

    private boolean handlePictureClick(double mouseX, double mouseY, int left, int right) {
        if (hovered(mouseX, mouseY, left - 3, this.screenY + 16, 12, 14)) {
            if (this.view == VIEW_PICTURE) {
                releasePictureTexture();
                this.view = VIEW_PICTURES;
            } else {
                this.view = VIEW_HOME;
            }
            return true;
        }
        if (this.view == VIEW_PICTURES) {
            int top = this.screenY + 40;
            int rowH = 13;
            int maxRows = Math.max(1, (this.screenY + this.screenH - 34 - top) / rowH);
            for (int i = 0; i < Math.min(maxRows, this.pictures.size()); i++) {
                int rowY = top + i * rowH;
                if (hovered(mouseX, mouseY, left, rowY - 2, right - left, rowH)) {
                    openPicture(i);
                    return true;
                }
            }
            return true;
        }
        int cy = this.screenY + this.screenH - 14;
        if (hovered(mouseX, mouseY, left, cy - 6, 20, 14)) {
            openPicture(this.pictureIndex - 1);
            return true;
        }
        if (hovered(mouseX, mouseY, right - 20, cy - 6, 20, 14)) {
            openPicture(this.pictureIndex + 1);
            return true;
        }
        return true;
    }

    private void loadPictures() {
        this.pictures = PictureLibrary.list();
    }

    /** 读取图片（等比缩到 720 以内）并上传为纹理。 */
    private void openPicture(int index) {
        int size = this.pictures.size();
        if (size == 0) {
            return;
        }
        int i = index;
        if (i < 0) {
            i = size - 1;
        }
        if (i >= size) {
            i = 0;
        }
        this.pictureIndex = i;
        releasePictureTexture();
        try {
            java.awt.image.BufferedImage src = javax.imageio.ImageIO.read(this.pictures.get(i).path().toFile());
            if (src == null) {
                showHint(com.cubeplayer.client.L10n.t("无法读取图片", "Cannot read picture"));
                return;
            }
            int sw = src.getWidth();
            int sh = src.getHeight();
            int max = 720;
            int tw = sw;
            int th = sh;
            if (sw > max || sh > max) {
                float scale = Math.min((float) max / sw, (float) max / sh);
                tw = Math.max(1, (int) (sw * scale));
                th = Math.max(1, (int) (sh * scale));
            }
            java.awt.image.BufferedImage scaled = new java.awt.image.BufferedImage(tw, th,
                    java.awt.image.BufferedImage.TYPE_INT_RGB);
            java.awt.Graphics2D g2 = scaled.createGraphics();
            g2.setRenderingHint(java.awt.RenderingHints.KEY_INTERPOLATION,
                    java.awt.RenderingHints.VALUE_INTERPOLATION_BILINEAR);
            g2.drawImage(src, 0, 0, tw, th, null);
            g2.dispose();
            int[] rgb = scaled.getRGB(0, 0, tw, th, null, 0, tw);

            NativeImage image = new NativeImage(NativeImage.Format.RGBA, tw, th, false);
            for (int y = 0; y < th; y++) {
                int row = y * tw;
                for (int x = 0; x < tw; x++) {
                    int c = rgb[row + x];
                    image.setPixelRGBA(x, y,
                            (0xFF << 24) | ((c & 0xFF) << 16) | (((c >> 8) & 0xFF) << 8) | ((c >> 16) & 0xFF));
                }
            }
            this.pictureTex = new DynamicTexture(image);
            this.pictureTex.setFilter(false, false);
            Minecraft.getInstance().getTextureManager().register(PICTURE_TEX, this.pictureTex);
            this.picW = tw;
            this.picH = th;
            this.view = VIEW_PICTURE;
        } catch (Exception e) {
            showHint(com.cubeplayer.client.L10n.t("图片读取失败", "Cannot read picture"));
        }
    }

    private void releasePictureTexture() {
        if (this.pictureTex != null) {
            Minecraft.getInstance().getTextureManager().release(PICTURE_TEX);
        }
        this.pictureTex = null;
        this.picW = 0;
        this.picH = 0;
    }

    private void loadVideos() {
        this.videos = VideoLibrary.list();
    }

    private void openVideo(int index) {
        if (index < 0 || index >= this.videos.size()) {
            return;
        }
        this.videoIndex = index;
        this.videoRotation = 0;
        releaseVideoTexture();
        VideoLibrary.Video video = this.videos.get(index);
        VideoPlayer.play(video.path(), video.name());
        this.view = VIEW_VIDEO_PLAY;
    }

    private void closeVideo() {
        VideoPlayer.stop();
        releaseVideoTexture();
        this.videoIndex = -1;
        this.videoFullscreen = false;
        this.draggingVideoBar = false;
        this.videoSeekPreview = -1;
        this.videoVolumeOpen = false;
        this.draggingVideoVolume = false;
    }

    /** 把解码出的最新画面写进动态纹理。 */
    private void updateVideoTexture() {
        VideoPlayer.Frame f = VideoPlayer.frame();
        if (f == null) {
            return;
        }
        int w = f.width();
        int h = f.height();
        if (w <= 0 || h <= 0) {
            return;
        }
        if (this.videoTex == null || this.texW != w || this.texH != h) {
            releaseVideoTexture();
            NativeImage image = new NativeImage(NativeImage.Format.RGBA, w, h, false);
            this.videoTex = new DynamicTexture(image);
            this.videoTex.setFilter(false, false);
            Minecraft.getInstance().getTextureManager().register(VIDEO_TEX, this.videoTex);
            this.texW = w;
            this.texH = h;
            this.texSeq = -1L;
        }
        if (f.seq() != this.texSeq) {
            int[] px = f.pixels();
            NativeImage image = this.videoTex.getPixels();
            for (int y = 0; y < h; y++) {
                int row = y * w;
                for (int x = 0; x < w; x++) {
                    image.setPixelRGBA(x, y, px[row + x]);
                }
            }
            this.videoTex.upload();
            this.texSeq = f.seq();
        }
    }

    private void releaseVideoTexture() {
        if (this.videoTex != null) {
            Minecraft.getInstance().getTextureManager().release(VIDEO_TEX);
        }
        this.videoTex = null;
        this.texW = 0;
        this.texH = 0;
        this.texSeq = -1L;
    }

    /** 阅读页：分页显示正文。 */
    private void drawReader(GuiGraphics g, int mouseX, int mouseY) {
        int left = this.screenX + 8;
        int right = this.screenX + this.screenW - 8;
        int jumpY = this.screenY + 32;

        boolean backHover = hovered(mouseX, mouseY, left - 3, this.screenY + 16, 12, 14);
        g.drawString(this.font, "<", left, this.screenY + 20, backHover ? COLOR_ACCENT : COLOR_TEXT, false);
        g.drawString(this.font, this.font.plainSubstrByWidth(this.readerTitle, right - left - 44),
                left + 10, this.screenY + 20, COLOR_TEXT, false);

        // 书签列表入口
        boolean listHover = hovered(mouseX, mouseY, right - 34, this.screenY + 16, 14, 14);
        g.drawString(this.font, com.cubeplayer.client.L10n.t("签", "Mark"), right - 32, this.screenY + 20, listHover ? COLOR_ACCENT : COLOR_DIM, false);
        // 保存书签
        boolean markHover = hovered(mouseX, mouseY, right - 12, this.screenY + 16, 12, 14);
        int markColor = markHover ? COLOR_ACCENT : COLOR_DIM;
        g.fill(right - 8, this.screenY + 17, right - 2, this.screenY + 28, markColor);
        g.fill(right - 7, this.screenY + 24, right - 3, this.screenY + 28, COLOR_SCREEN);

        // 页码跳转栏
        g.drawString(this.font, com.cubeplayer.client.L10n.t("跳到", "Go to"), left, jumpY + 2, COLOR_DIM, false);
        g.fill(left + 22, jumpY, left + 58, jumpY + 12, 0xFF1B242C);
        g.drawString(this.font, com.cubeplayer.client.L10n.t("页", ""), left + 62, jumpY + 2, COLOR_DIM, false);
        int okX = left + 74;
        boolean okHover = hovered(mouseX, mouseY, okX, jumpY - 1, 22, 14);
        g.fill(okX, jumpY - 1, okX + 22, jumpY + 13, okHover ? COLOR_ACCENT : 0xFF2C3A46);
        g.drawCenteredString(this.font, com.cubeplayer.client.L10n.t("跳", "Go"), okX + 11, jumpY + 2, okHover ? 0xFF10261A : COLOR_TEXT);

        this.pageInput.setVisible(true);
        this.pageInput.setX(left + 23);
        this.pageInput.setY(jumpY + 1);
        this.pageInput.setWidth(34);

        int textTop = this.screenY + 54;
        int rows = readerRows();
        int lineH = 10;
        int start = this.readerPage * rows;
        for (int i = 0; i < rows; i++) {
            int index = start + i;
            if (index >= this.readerLines.size()) {
                break;
            }
            g.drawString(this.font, this.readerLines.get(index), left, textTop + i * lineH, COLOR_TEXT, false);
        }

        int cy = this.screenY + this.screenH - 22;
        triLeft(g, left, cy - 4, 5, 8, this.readerPage > 0 ? COLOR_TEXT : 0xFF3A3F46);
        String pageText = (this.readerPage + 1) + "/" + totalReaderPages();
        g.drawCenteredString(this.font, pageText, (left + right) / 2, cy - 4, COLOR_DIM);
        boolean canNext = this.readerPage < totalReaderPages() - 1;
        triRight(g, right - 5, cy - 4, 5, 8, canNext ? COLOR_TEXT : 0xFF3A3F46);
    }

    private int totalReaderPages() {
        int rows = readerRows();
        return Math.max(1, (this.readerLines.size() + rows - 1) / rows);
    }

    private void loadBooks() {
        this.books = BookLibrary.list();
    }

    private void openBook(int index) {
        if (index < 0 || index >= this.books.size()) {
            return;
        }
        this.readerBookIndex = index;
        BookLibrary.Book book = this.books.get(index);
        this.readerTitle = book.name();
        String text = BookLibrary.readText(book.path());
        int width = this.screenW - 16;
        this.readerLines = BookLibrary.wrap(this.font, text, width);
        this.readerPage = Math.min(Bookmarks.get(bookKey(book)), Math.max(0, totalReaderPages() - 1));
        this.view = VIEW_READER;
    }

    private String bookKey(BookLibrary.Book book) {
        return book.path().getFileName().toString();
    }

    private boolean handleBookClick(double mouseX, double mouseY, int left, int right) {
        if (this.confirmOpen) {
            return handleConfirmClick(mouseX, mouseY);
        }
        // 返回上一级
        if (hovered(mouseX, mouseY, left - 3, this.screenY + 16, 12, 14)) {
            if (this.view == VIEW_MARKS) {
                this.view = VIEW_READER;
            } else if (this.view == VIEW_READER) {
                saveProgress();
                this.view = VIEW_BOOKS;
            } else {
                this.view = VIEW_HOME;
            }
            return true;
        }
        if (this.view == VIEW_BOOKS) {
            int top = this.screenY + 40;
            int rowH = 13;
            int maxRows = Math.max(1, (this.screenY + this.screenH - 30 - top) / rowH);
            for (int i = 0; i < Math.min(maxRows, this.books.size()); i++) {
                int rowY = top + i * rowH;
                if (hovered(mouseX, mouseY, left, rowY - 2, right - left, rowH)) {
                    openBook(i);
                    return true;
                }
            }
            return true;
        }
        if (this.view == VIEW_MARKS) {
            if (hovered(mouseX, mouseY, right - 14, this.screenY + 15, 14, 16)) {
                if (this.markSelected >= 0 && this.markSelected < this.marks.size()) {
                    this.confirmOpen = true;
                    this.confirmName = this.readerTitle;
                    this.confirmPage = this.marks.get(this.markSelected);
                } else {
                    showHint(com.cubeplayer.client.L10n.t("先选中一个书签", "Select a bookmark first"));
                }
                return true;
            }
            int top = this.screenY + 40;
            int rowH = 13;
            int maxRows = Math.max(1, (this.screenY + this.screenH - 44 - top) / rowH);
            for (int i = 0; i < Math.min(maxRows, this.marks.size()); i++) {
                int rowY = top + i * rowH;
                if (hovered(mouseX, mouseY, left, rowY - 2, right - left, rowH)) {
                    if (this.markSelected == i) {
                        // 第二次点击同一书签：跳到保存的那一页
                        this.readerPage = Math.min(this.marks.get(i), Math.max(0, totalReaderPages() - 1));
                        this.view = VIEW_READER;
                        saveProgress();
                    } else {
                        // 第一次点击：选中，供删除使用
                        this.markSelected = i;
                    }
                    return true;
                }
            }
            return true;
        }

        // 阅读页
        if (hovered(mouseX, mouseY, right - 34, this.screenY + 16, 14, 14)) {
            openMarks();
            return true;
        }
        if (hovered(mouseX, mouseY, right - 12, this.screenY + 16, 12, 14)) {
            if (this.readerBookIndex >= 0 && this.readerBookIndex < this.books.size()) {
                Bookmarks.add(currentBookKey(), this.readerPage);
                showHint(com.cubeplayer.client.L10n.t("已添加书签：第 ", "Bookmark added: page ")
                        + (this.readerPage + 1) + com.cubeplayer.client.L10n.t(" 页", ""));
            }
            return true;
        }
        int jumpY = this.screenY + 32;
        if (hovered(mouseX, mouseY, left + 74, jumpY - 1, 22, 14)) {
            jumpToPage();
            return true;
        }
        int cy = this.screenY + this.screenH - 22;
        if (Math.abs(mouseY - cy) <= 10) {
            if (mouseX <= left + 14 && this.readerPage > 0) {
                this.readerPage--;
                return true;
            }
            if (mouseX >= right - 14 && this.readerPage < totalReaderPages() - 1) {
                this.readerPage++;
                return true;
            }
        }
        // 正文区：左半边上一页，右半边下一页
        if (mouseY > this.screenY + 50 && mouseY < cy - 12) {
            if (mouseX >= (left + right) / 2 && this.readerPage < totalReaderPages() - 1) {
                this.readerPage++;
            } else if (mouseX < (left + right) / 2 && this.readerPage > 0) {
                this.readerPage--;
            }
            return true;
        }
        return true;
    }

    private boolean handleConfirmClick(double mouseX, double mouseY) {
        int w = 158;
        int h = 62;
        int dx = this.screenX + (this.screenW - w) / 2;
        int dy = this.screenY + (this.screenH - h) / 2;
        int by = dy + h - 22;
        if (hovered(mouseX, mouseY, dx + 20, by, 40, 16)) {
            Bookmarks.remove(currentBookKey(), this.confirmPage);
            this.confirmOpen = false;
            this.markSelected = -1;
            showHint(com.cubeplayer.client.L10n.t("已删除书签：第 ", "Bookmark removed: page ")
                    + (this.confirmPage + 1) + com.cubeplayer.client.L10n.t(" 页", ""));
            openMarks();
            return true;
        }
        if (hovered(mouseX, mouseY, dx + w - 60, by, 40, 16)) {
            this.confirmOpen = false;
            return true;
        }
        return true;
    }

    private void jumpToPage() {
        String text = this.pageInput == null ? "" : this.pageInput.getValue().trim();
        if (text.isEmpty()) {
            showHint(com.cubeplayer.client.L10n.t("请输入页码", "Enter a page number"));
            return;
        }
        try {
            int page = Integer.parseInt(text);
            int max = totalReaderPages();
            this.readerPage = Math.max(0, Math.min(page - 1, max - 1));
            saveProgress();
            showHint(com.cubeplayer.client.L10n.t("已跳到第 ", "Jumped to page ")
                + (this.readerPage + 1) + com.cubeplayer.client.L10n.t(" 页", ""));
            this.pageInput.setValue("");
        } catch (NumberFormatException e) {
            showHint(com.cubeplayer.client.L10n.t("页码格式不对", "Invalid page number"));
        }
    }

    private void openMarks() {
        this.marks.clear();
        if (this.readerBookIndex >= 0) {
            this.marks.addAll(Bookmarks.pages(currentBookKey()));
        }
        this.markSelected = -1;
        this.view = VIEW_MARKS;
    }

    /** 当前正在阅读的书（文件名键）。 */
    private String currentBookKey() {
        if (this.readerBookIndex >= 0 && this.readerBookIndex < this.books.size()) {
            return bookKey(this.books.get(this.readerBookIndex));
        }
        return "";
    }

    /** 记录当前阅读进度。 */
    private void saveProgress() {
        if (this.readerBookIndex >= 0 && this.readerBookIndex < this.books.size()) {
            Bookmarks.set(currentBookKey(), this.readerPage);
        }
    }

    /** 当前这本书的书签列表页。 */
    private void drawMarks(GuiGraphics g, int mouseX, int mouseY) {
        int left = this.screenX + 8;
        int right = this.screenX + this.screenW - 8;
        boolean backHover = hovered(mouseX, mouseY, left - 3, this.screenY + 16, 12, 14);
        g.drawString(this.font, "<", left, this.screenY + 20, backHover ? COLOR_ACCENT : COLOR_TEXT, false);
        g.drawString(this.font, com.cubeplayer.client.L10n.t("书签", "Marks"), left + 10, this.screenY + 20, COLOR_TEXT, false);
        g.drawString(this.font, this.font.plainSubstrByWidth(this.readerTitle, right - left - 50),
                left + 32, this.screenY + 20, COLOR_DIM, false);

        boolean trashHover = hovered(mouseX, mouseY, right - 14, this.screenY + 15, 14, 16);
        drawTrash(g, right - 10, this.screenY + 18, trashHover ? COLOR_ACCENT : COLOR_DIM);

        if (this.marks.isEmpty()) {
            g.drawCenteredString(this.font, com.cubeplayer.client.L10n.t("这本书还没有书签", "No bookmarks in this book"), (left + right) / 2, this.screenY + 66, COLOR_DIM);
            return;
        }
        int top = this.screenY + 40;
        int rowH = 13;
        int maxRows = Math.max(1, (this.screenY + this.screenH - 44 - top) / rowH);
        for (int i = 0; i < Math.min(maxRows, this.marks.size()); i++) {
            int rowY = top + i * rowH;
            boolean hover = hovered(mouseX, mouseY, left, rowY - 2, right - left, rowH);
            boolean selected = i == this.markSelected;
            if (hover || selected) {
                g.fill(left, rowY - 2, right, rowY + rowH - 2, selected ? 0xFF1F4D38 : 0xFF1F3A4A);
            }
            String page = com.cubeplayer.client.L10n.t("第 ", "Page ") + (this.marks.get(i) + 1)
                    + com.cubeplayer.client.L10n.t(" 页", "");
            g.drawString(this.font, page, left + 3, rowY, selected ? COLOR_ACCENT : COLOR_TEXT, false);
            if (selected) {
                String tip = com.cubeplayer.client.L10n.t("再点一次跳转", "Click again to jump");
                g.drawString(this.font, tip, right - this.font.width(tip) - 2, rowY, COLOR_DIM, false);
            }
        }
        g.drawString(this.font, com.cubeplayer.client.L10n.t("点一次选中，再点一次跳转", "Click to select, click again to jump"), left, this.screenY + this.screenH - 14, COLOR_DIM, false);
    }

    /** 词典页：输入英文单词查询释义。 */
    private void drawDictView(GuiGraphics g, int mouseX, int mouseY) {
        int left = this.screenX + 8;
        int right = this.screenX + this.screenW - 8;
        boolean backHover = hovered(mouseX, mouseY, left - 3, this.screenY + 16, 12, 14);
        g.drawString(this.font, "<", left, this.screenY + 20, backHover ? COLOR_ACCENT : COLOR_TEXT, false);
        g.drawString(this.font, com.cubeplayer.client.L10n.t("词典", "Dictionary"), left + 10, this.screenY + 20, COLOR_TEXT, false);
        String mode = com.cubeplayer.client.L10n.t("英↔中", "EN↔ZH");
        g.drawString(this.font, mode, right - this.font.width(mode), this.screenY + 20, COLOR_DIM, false);

        // 输入栏
        int inputY = this.screenY + 34;
        int btnX = right - 24;
        g.fill(left, inputY - 1, btnX - 2, inputY + 13, 0xFF1B242C);
        boolean okHover = hovered(mouseX, mouseY, btnX, inputY - 1, 24, 14);
        g.fill(btnX, inputY - 1, btnX + 24, inputY + 13, okHover ? COLOR_ACCENT : 0xFF2C3A46);
        g.drawCenteredString(this.font, com.cubeplayer.client.L10n.t("查", "Go"), btnX + 12, inputY + 2, okHover ? 0xFF10261A : COLOR_TEXT);
        if (this.dictInput != null) {
            this.dictInput.setX(left + 1);
            this.dictInput.setY(inputY);
            this.dictInput.setWidth(Math.max(40, btnX - left - 4));
        }

        int textTop = this.screenY + 56;
        if (this.dictQuery.isEmpty()) {
            g.drawCenteredString(this.font, com.cubeplayer.client.L10n.t("输入英文或中文后回车", "Type English or Chinese, then Enter"), (left + right) / 2, textTop + 12, COLOR_DIM);
            g.drawCenteredString(this.font, com.cubeplayer.client.L10n.t("词库 ", "Words: ") + Dictionary.size()
                        + com.cubeplayer.client.L10n.t(" 条", ""), (left + right) / 2,
                    textTop + 28, COLOR_DIM);
            return;
        }

        g.drawString(this.font, this.font.plainSubstrByWidth(this.dictQuery, right - left),
                left, textTop, COLOR_ACCENT, false);
        int y = textTop + 14;
        int rowH = 10;
        int bottom = this.screenY + this.screenH - 12;
        if (!this.dictLines.isEmpty()) {
            for (int i = 0; i < this.dictLines.size(); i++) {
                int rowY = y + i * rowH;
                if (rowY + rowH > bottom) {
                    break;
                }
                g.drawString(this.font, this.dictLines.get(i), left, rowY, COLOR_TEXT, false);
            }
            return;
        }

        g.drawString(this.font, com.cubeplayer.client.L10n.t("未收录该词", "Word not found"), left, y, COLOR_DIM, false);
        y += 12;
        if (this.dictSuggest.isEmpty()) {
            g.drawString(this.font, com.cubeplayer.client.L10n.t("可在 cubeplayer/dict/dict.txt 里补充", "Add entries in cubeplayer/dict/dict.txt"), left, y, COLOR_DIM, false);
            return;
        }
        g.drawString(this.font, com.cubeplayer.client.L10n.t("相近词（点击查询）：", "Similar words (click to search):"), left, y, COLOR_DIM, false);
        y += 11;
        for (int i = 0; i < this.dictSuggest.size(); i++) {
            int rowY = y + i * 12;
            if (rowY + 12 > bottom) {
                break;
            }
            boolean hover = hovered(mouseX, mouseY, left, rowY - 1, right - left, 11);
            if (hover) {
                g.fill(left, rowY - 1, right, rowY + 10, 0xFF1F3A4A);
            }
            g.drawString(this.font, this.dictSuggest.get(i), left + 3, rowY,
                    hover ? COLOR_ACCENT : COLOR_TEXT, false);
        }
    }

    private boolean handleDictClick(double mouseX, double mouseY, int left, int right) {
        if (hovered(mouseX, mouseY, left - 3, this.screenY + 16, 12, 14)) {
            this.view = VIEW_HOME;
            return true;
        }
        int inputY = this.screenY + 34;
        int btnX = right - 24;
        if (hovered(mouseX, mouseY, btnX, inputY - 1, 24, 14)) {
            dictSearch();
            return true;
        }
        int y = this.screenY + 56 + 14 + 12 + 11;
        for (int i = 0; i < this.dictSuggest.size(); i++) {
            int rowY = y + i * 12;
            if (hovered(mouseX, mouseY, left, rowY - 1, right - left, 11)) {
                if (this.dictInput != null) {
                    this.dictInput.setValue(this.dictSuggest.get(i));
                }
                dictSearch();
                return true;
            }
        }
        return true;
    }

    private void dictSearch() {
        String word = this.dictInput == null ? "" : this.dictInput.getValue().trim();
        if (word.isEmpty()) {
            showHint(com.cubeplayer.client.L10n.t("请输入单词", "Enter a word"));
            return;
        }
        this.dictQuery = word.toLowerCase(Locale.ROOT);
        this.dictLines.clear();
        this.dictSuggest.clear();
        String meaning = Dictionary.lookup(word);
        if (meaning != null) {
            this.dictLines.addAll(BookLibrary.wrap(this.font, meaning, this.screenW - 20));
        } else {
            this.dictSuggest.addAll(Dictionary.suggest(word, 6));
            showHint(this.dictSuggest.isEmpty() ? com.cubeplayer.client.L10n.t("未收录该词", "Word not found") : com.cubeplayer.client.L10n.t("未收录，可点相近词", "Not found, try a similar word"));
        }
    }

    private void drawTrash(GuiGraphics g, int cx, int y, int color) {
        g.fill(cx - 6, y, cx + 6, y + 1, color);
        g.fill(cx - 4, y - 2, cx + 4, y - 1, color);
        g.fill(cx - 5, y + 2, cx + 5, y + 10, color);
        g.fill(cx - 3, y + 4, cx - 2, y + 8, COLOR_SCREEN);
        g.fill(cx, y + 4, cx + 1, y + 8, COLOR_SCREEN);
        g.fill(cx + 2, y + 4, cx + 3, y + 8, COLOR_SCREEN);
    }

    /** 删除确认弹窗。 */
    private void drawConfirm(GuiGraphics g, int mouseX, int mouseY) {
        int w = 158;
        int h = 62;
        int dx = this.screenX + (this.screenW - w) / 2;
        int dy = this.screenY + (this.screenH - h) / 2;
        g.fill(dx - 1, dy - 1, dx + w + 1, dy + h + 1, COLOR_BEZEL_HI);
        g.fill(dx, dy, dx + w, dy + h, 0xFF1A2129);
        g.drawCenteredString(this.font, com.cubeplayer.client.L10n.t("删除该书签？", "Delete this bookmark?"), dx + w / 2, dy + 10, COLOR_TEXT);
        String detail = this.confirmName + com.cubeplayer.client.L10n.t(" 第 ", " page ")
                + (this.confirmPage + 1) + com.cubeplayer.client.L10n.t(" 页", "");
        g.drawCenteredString(this.font, this.font.plainSubstrByWidth(detail, w - 16), dx + w / 2, dy + 24, COLOR_DIM);

        int by = dy + h - 22;
        boolean yesHover = hovered(mouseX, mouseY, dx + 20, by, 40, 16);
        boolean noHover = hovered(mouseX, mouseY, dx + w - 60, by, 40, 16);
        g.fill(dx + 20, by, dx + 60, by + 16, yesHover ? COLOR_ACCENT : 0xFF2C3A46);
        g.drawCenteredString(this.font, com.cubeplayer.client.L10n.t("是", "Yes"), dx + 40, by + 4, yesHover ? 0xFF10261A : COLOR_TEXT);
        g.fill(dx + w - 60, by, dx + w - 20, by + 16, noHover ? 0xFF4A5A66 : 0xFF2C3A46);
        g.drawCenteredString(this.font, com.cubeplayer.client.L10n.t("否", "No"), dx + w - 40, by + 4, COLOR_TEXT);
    }

    private String loopLabel() {
        return switch (this.loopMode) {
            case 0 -> com.cubeplayer.client.L10n.t("列", "List");
            case 1 -> com.cubeplayer.client.L10n.t("单", "One");
            default -> com.cubeplayer.client.L10n.t("随", "Shuf");
        };
    }

    private void drawBattery(GuiGraphics g, int x, int y) {
        g.fill(x, y, x + 12, y + 7, COLOR_DIM);
        g.fill(x + 1, y + 1, x + 11, y + 6, COLOR_BAR);
        g.fill(x + 2, y + 2, x + 9, y + 5, COLOR_ACCENT);
        g.fill(x + 12, y + 2, x + 14, y + 5, COLOR_DIM);
    }

    private void drawRecord(GuiGraphics g, int cx, int cy) {
        circle(g, cx, cy, 8, 0xFF2B2B2B);
        circle(g, cx, cy, 3, 0xFFE8C34A);
        g.fill(cx + 5, cy - 12, cx + 7, cy - 5, 0xFF8A8A8A);
    }

    private void drawBook(GuiGraphics g, int x, int y) {
        g.fill(x, y, x + 15, y + 13, 0xFFF3EDE0);
        g.fill(x, y, x + 3, y + 13, 0xFF7A5A3A);
        g.fill(x + 5, y + 3, x + 12, y + 4, 0x80503020);
        g.fill(x + 5, y + 7, x + 12, y + 8, 0x80503020);
    }

    private void drawVideo(GuiGraphics g, int x, int y) {
        g.fill(x, y, x + 15, y + 12, 0xFFF3EDE0);
        triRight(g, x + 6, y + 4, 4, 5, 0xFF3A5A80);
    }

    private void drawDict(GuiGraphics g, int x, int y) {
        g.fill(x, y, x + 15, y + 13, 0xFFF3EDE0);
        g.fill(x + 3, y + 3, x + 12, y + 4, 0xFF4A3A7A);
        g.drawString(this.font, "A", x + 5, y + 5, 0xFF4A3A7A, false);
    }

    private void drawPictureIcon(GuiGraphics g, int x, int y) {
        g.fill(x, y, x + 15, y + 12, 0xFFF3EDE0);
        g.fill(x + 1, y + 8, x + 6, y + 11, 0xFF4A8A5A);
        triRight(g, x + 6, y + 4, 5, 7, 0xFFE8913A);
        circle(g, x + 11, y + 3, 1, 0xFFE8C34A);
    }

    private void drawFolder(GuiGraphics g, int cx, int cy) {
        g.fill(cx - 7, cy - 4, cx + 7, cy + 3, 0xFFF3EDE0);
        g.fill(cx - 7, cy - 7, cx - 1, cy - 4, 0xFFF3EDE0);
        g.fill(cx - 6, cy - 3, cx + 6, cy + 2, 0xFF7A5A3A);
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

    private boolean hovered(double mouseX, double mouseY, int x, int y, int w, int h) {
        return mouseX >= x && mouseX <= x + w && mouseY >= y && mouseY <= y + h;
    }

    private void drawHint(GuiGraphics g) {
        if (this.hint.isEmpty() || System.currentTimeMillis() >= this.hintUntil) {
            return;
        }
        int w = this.font.width(this.hint);
        int hx = this.screenX + (this.screenW - w) / 2;
        int hy = this.screenY + this.screenH - 18;
        g.fill(hx - 4, hy - 3, hx + w + 4, hy + 10, 0xCC000000);
        g.drawString(this.font, this.hint, hx, hy, COLOR_TEXT, false);
    }

    private void showHint(String text) {
        this.hint = text;
        this.hintUntil = System.currentTimeMillis() + 2000L;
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
        int alpha = (int) (60L * left / FLASH_MS);
        int color = (alpha << 24) | 0xFFFFFF;
        if (this.flashId == 21) {
            circle(g, this.homeX, this.homeY, 9, color);
        } else if (this.flashId < 20) {
            int i = this.flashId;
            g.fill(this.cardX[i], this.cardY[i], this.cardX[i] + this.cardW, this.cardY[i] + this.cardH, color);
        }
    }

    @Override
    public void onClose() {
        saveProgress();
        closeVideo();
        releasePictureTexture();
        super.onClose();
    }

    @Override
    public boolean keyPressed(int keyCode, int scanCode, int modifiers) {
        // 全屏播放时 Esc 只退出全屏，不关闭界面
        if (this.videoFullscreen && keyCode == 256) {
            this.videoFullscreen = false;
            return true;
        }
        // 网页全屏时 Esc 只退出全屏
        if (this.view == VIEW_MUSIC && this.musicTab == 4 && this.webFullscreen && keyCode == 256) {
            this.webFullscreen = false;
            return true;
        }
        // 页码输入框获得焦点时：回车跳转，Esc 取消焦点（不关闭界面）
        if (this.pageInput != null && this.pageInput.isFocused()) {
            if (keyCode == 257 || keyCode == 335) {
                jumpToPage();
                return true;
            }
            if (keyCode == 256) {
                this.pageInput.setFocused(false);
                return true;
            }
            return this.pageInput.keyPressed(keyCode, scanCode, modifiers);
        }
        // 词典输入框：回车查询，Esc 取消焦点
        if (this.dictInput != null && this.dictInput.isFocused()) {
            if (keyCode == 257 || keyCode == 335) {
                dictSearch();
                return true;
            }
            if (keyCode == 256) {
                this.dictInput.setFocused(false);
                return true;
            }
            return this.dictInput.keyPressed(keyCode, scanCode, modifiers);
        }
        // 网络音乐地址框：回车添加，Esc 取消焦点
        if (this.netInput != null && this.netInput.isFocused()) {
            if (keyCode == 257 || keyCode == 335) {
                importNet();
                return true;
            }
            if (keyCode == 256) {
                this.netInput.setFocused(false);
                return true;
            }
            return this.netInput.keyPressed(keyCode, scanCode, modifiers);
        }
        // 网页地址框：回车打开，Esc 取消焦点
        if (this.webInput != null && this.musicTab == 4 && this.webInput.isFocused()) {
            if (keyCode == 257 || keyCode == 335) {
                webNavigate();
                return true;
            }
            if (keyCode == 256) {
                this.webInput.setFocused(false);
                return true;
            }
            return this.webInput.keyPressed(keyCode, scanCode, modifiers);
        }
        // 曲库服务器配置框：回车连接，Esc 取消焦点
        for (net.minecraft.client.gui.components.EditBox box : new net.minecraft.client.gui.components.EditBox[]{
                this.svcUrl, this.svcUser, this.svcPass}) {
            if (box != null && box.isFocused()) {
                if (keyCode == 257 || keyCode == 335) {
                    serverConnect();
                    return true;
                }
                if (keyCode == 256) {
                    box.setFocused(false);
                    return true;
                }
                return box.keyPressed(keyCode, scanCode, modifiers);
            }
        }
        // 平台页：把按键转给网页（Esc 除外，交给界面返回）
        if (this.view == VIEW_MUSIC && this.musicTab == 4 && keyCode != 256 && webReady()) {
            com.cubeplayer.client.web.WebSession.pressKey(keyCode, scanCode, modifiers);
            return true;
        }
        return super.keyPressed(keyCode, scanCode, modifiers);
    }

    @Override
    public boolean keyReleased(int keyCode, int scanCode, int modifiers) {
        if (this.view == VIEW_MUSIC && this.musicTab == 4 && webReady()
                && (this.webInput == null || !this.webInput.isFocused())) {
            com.cubeplayer.client.web.WebSession.releaseKey(keyCode, scanCode, modifiers);
            return true;
        }
        return super.keyReleased(keyCode, scanCode, modifiers);
    }

    @Override
    public boolean charTyped(char codePoint, int modifiers) {
        if (this.view == VIEW_MUSIC && this.musicTab == 4 && webReady()
                && (this.webInput == null || !this.webInput.isFocused()) && codePoint != 0) {
            com.cubeplayer.client.web.WebSession.typeChar(codePoint, modifiers);
            return true;
        }
        return super.charTyped(codePoint, modifiers);
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double delta) {
        if (this.view == VIEW_MUSIC && this.musicTab == 4 && webReady()
                && hovered(mouseX, mouseY, this.webAreaX, this.webAreaY, this.webAreaW, this.webAreaH)) {
            com.cubeplayer.client.web.WebSession.scroll(webPixelX(mouseX), webPixelY(mouseY), delta);
            return true;
        }
        return super.mouseScrolled(mouseX, mouseY, delta);
    }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        layout();
        if (this.view == VIEW_VIDEO_PLAY && this.videoFullscreen) {
            return handleFullscreenClick(mouseX, mouseY);
        }
        if (this.view == VIEW_MUSIC && this.musicTab == 4 && this.webFullscreen) {
            return handleWebFullscreenClick(mouseX, mouseY, button);
        }
        int mx = (int) mouseX;
        int my = (int) mouseY;

        // 翻页箭头
        if (this.view == VIEW_HOME && totalPages() > 1) {
            if (hovered(mouseX, mouseY, this.arrowLeftX - 6, this.homeY - 8, 12, 16) && this.cardPage > 0) {
                this.cardPage--;
                return true;
            }
            if (hovered(mouseX, mouseY, this.arrowRightX - 6, this.homeY - 8, 12, 16)
                    && this.cardPage < totalPages() - 1) {
                this.cardPage++;
                return true;
            }
        }

        // Home
        if (hovered(mouseX, mouseY, this.homeX - 9, this.homeY - 9, 18, 18)) {
            flash(21);
            if (this.view == VIEW_HOME) {
                this.onClose();
            } else {
                if (this.view == VIEW_READER || this.view == VIEW_MARKS) {
                    saveProgress();
                }
                if (this.view == VIEW_VIDEO_PLAY) {
                    closeVideo();
                }
                if (this.view == VIEW_PICTURE) {
                    releasePictureTexture();
                }
                this.view = VIEW_HOME;
                this.musicTab = 0;
            }
            return true;
        }

        if (this.view == VIEW_HOME) {
            int start = this.cardPage * CARDS_PER_PAGE;
            for (int i = 0; i < CARD_COUNT - start && i < CARDS_PER_PAGE; i++) {
                if (hovered(mouseX, mouseY, this.cardX[i], this.cardY[i], this.cardW, this.cardH)) {
                    flash(i);
                    onCard(start + i);
                    return true;
                }
            }
            return super.mouseClicked(mouseX, mouseY, button);
        }

        // 音乐 / 小说页
        int left = this.screenX + 8;
        int right = this.screenX + this.screenW - 8;
        // 阅读页：点击页码输入框时交给 EditBox 处理（获取焦点）
        if (this.view == VIEW_READER && this.pageInput != null) {
            if (hovered(mouseX, mouseY, this.pageInput.getX() - 1, this.pageInput.getY() - 1,
                    this.pageInput.getWidth() + 2, 14)) {
                this.pageInput.setFocused(true);
                return super.mouseClicked(mouseX, mouseY, button);
            }
            this.pageInput.setFocused(false);
        }
        if (this.view == VIEW_DICT) {
            if (this.dictInput != null) {
                if (hovered(mouseX, mouseY, this.dictInput.getX() - 1, this.dictInput.getY() - 1,
                        this.dictInput.getWidth() + 2, 14)) {
                    this.dictInput.setFocused(true);
                    return super.mouseClicked(mouseX, mouseY, button);
                }
                this.dictInput.setFocused(false);
            }
            return handleDictClick(mouseX, mouseY, left, right);
        }
        if (this.view == VIEW_VIDEOS || this.view == VIEW_VIDEO_PLAY) {
            return handleVideoClick(mouseX, mouseY, left, right);
        }
        if (this.view == VIEW_FOLDERS) {
            return handleFolderClick(mouseX, mouseY, left, right);
        }
        if (this.view == VIEW_PICTURES || this.view == VIEW_PICTURE) {
            return handlePictureClick(mouseX, mouseY, left, right);
        }
        if (this.view == VIEW_BOOKS || this.view == VIEW_READER || this.view == VIEW_MARKS) {
            return handleBookClick(mouseX, mouseY, left, right);
        }
        if (hovered(mouseX, mouseY, left - 3, this.screenY + 16, 12, 14)) {
            // 从哪来回哪去：服务 → 网络 → 本地歌单 → 主界面；播放器返回歌单
            if (this.musicTab == 3) {
                this.musicTab = 2;
                loadNetSongs();
            } else if (this.musicTab == 2) {
                this.musicTab = 1;
                loadTracks();
            } else if (this.musicTab == 1) {
                this.view = VIEW_HOME;
            } else {
                this.musicTab = 1;
                loadTracks();
            }
            return true;
        }        if (this.musicTab == 0 && hovered(mouseX, mouseY, right - 24, this.screenY + 16, 14, 14)) {
            LyricsOverlay.enabled = !LyricsOverlay.enabled;
            return true;
        }
        if (hovered(mouseX, mouseY, right - 12, this.screenY + 16, 12, 14)) {
            this.musicTab = this.musicTab == 0 ? 1 : 0;
            if (this.musicTab == 1) {
                loadTracks();
            }
            return true;
        }

        if (handleMusicTabs(mouseX, mouseY, left)) {
            return true;
        }
        if (this.musicTab == 4) {
            return handleWebClick(mouseX, mouseY, button, left, right);
        }
        if (this.musicTab == 2) {
            return handleNetClick(mouseX, mouseY, left, right);
        }
        if (this.musicTab == 3) {
            return handleServerClick(mouseX, mouseY, left, right);
        }

        if (this.musicTab == 1) {
            int top = this.screenY + 50;
            int rowH = 12;
            int maxRows = Math.max(1, (this.screenY + this.screenH - 40 - top) / rowH);
            for (int i = 0; i < Math.min(maxRows, this.tracks.size()); i++) {
                int rowY = top + i * rowH;
                if (hovered(mouseX, mouseY, left, rowY - 2, right - left, rowH)) {
                    this.selectedTrack = i;
                    String name = this.tracks.get(i).displayName();
                    // 点正在播放的那首歌只是回到播放器，不重新从头播放
                    if (!(MusicPlayer.isPlaying() && name.equals(MusicPlayer.currentName()))) {
                        MusicPlayer.play(this.tracks.get(i).path(), name);
                    }
                    this.musicTab = 0;
                    return true;
                }
            }
            return super.mouseClicked(mouseX, mouseY, button);
        }

        int barY = this.screenY + this.screenH - 64;
        if (my >= barY - 8 && my <= barY + 8 && mx >= left && mx <= right) {
            this.draggingProgress = true;
            updateSeek(mx, left, right);
            return true;
        }
        int cy = this.screenY + this.screenH - 32;
        int cx = (left + right) / 2;
        if (Math.abs(mx - cx) <= 12 && Math.abs(my - cy) <= 12) {
            if (MusicPlayer.isPlaying()) {
                MusicPlayer.pause();
            } else if (!MusicPlayer.resume()) {
                playCurrent();
            }
            return true;
        }
        if (Math.abs(mx - (cx - 40)) <= 12 && Math.abs(my - cy) <= 12) {
            step(-1);
            return true;
        }
        if (Math.abs(mx - (cx + 40)) <= 12 && Math.abs(my - cy) <= 12) {
            step(1);
            return true;
        }
        if (hovered(mouseX, mouseY, right - 24, cy - 8, 16, 16)) {
            this.loopMode = (this.loopMode + 1) % 3;
            return true;
        }
        return super.mouseClicked(mouseX, mouseY, button);
    }

    private void onCard(int index) {
        switch (index) {
            case 0 -> {
                // 音乐先进入歌单（选歌），点歌后再进播放器
                this.view = VIEW_MUSIC;
                this.musicTab = 1;
                loadTracks();
            }
            case 1 -> {
                loadBooks();
                this.view = VIEW_BOOKS;
            }
            case 2 -> {
                loadVideos();
                this.view = VIEW_VIDEOS;
            }
            case 3 -> {
                this.view = VIEW_DICT;
                this.dictQuery = "";
                this.dictLines.clear();
                this.dictSuggest.clear();
                if (this.dictInput != null) {
                    this.dictInput.setValue("");
                    this.dictInput.setFocused(true);
                }
            }
            case 4 -> {
                loadPictures();
                this.view = VIEW_PICTURES;
            }
            case 5 -> {
                this.view = VIEW_FOLDERS;
            }
            default -> {
            }
        }
    }

    /** 本地 / 网络切换标签。 */
    private boolean handleMusicTabs(double mouseX, double mouseY, int left) {
        if (this.musicTab == 0) {
            return false;
        }
        int y = this.screenY + 34;
        if (hovered(mouseX, mouseY, left, y - 2, 26, 12)) {
            if (this.musicTab != 1) {
                this.musicTab = 1;
                loadTracks();
            }
            return true;
        }
        if (hovered(mouseX, mouseY, left + 30, y - 2, 26, 12)) {
            if (this.musicTab != 2) {
                this.musicTab = 2;
                loadNetSongs();
            }
            return true;
        }
        if (hovered(mouseX, mouseY, left + 60, y - 2, 26, 12)) {
            if (this.musicTab != 3) {
                this.musicTab = 3;
                com.cubeplayer.client.audio.SubsonicClient.load();
                this.serverEditing = !com.cubeplayer.client.audio.SubsonicClient.configured();
                if (this.svcUrl != null) {
                    this.svcUrl.setValue(com.cubeplayer.client.audio.SubsonicClient.server());
                    this.svcUser.setValue(com.cubeplayer.client.audio.SubsonicClient.user());
                    this.svcPass.setValue(com.cubeplayer.client.audio.SubsonicClient.password());
                }
                if (!this.serverEditing && this.serverNodes.isEmpty()) {
                    serverLoad(null, com.cubeplayer.client.L10n.t("音乐库", "Music library"));
                }
            }
            return true;
        }
        if (hovered(mouseX, mouseY, left + 90, y - 2, 26, 12)) {
            if (this.musicTab != 4) {
                this.musicTab = 4;
                openWeb();
            }
            return true;
        }
        return false;
    }

    /** 切到「平台」页：按需创建浏览器（已存在则保留，音乐不中断）。 */
    private void openWeb() {
        if (!mcefLoaded()) {
            showHint(com.cubeplayer.client.L10n.t("需要先安装 MCEF 模组才能用网页播放", "Install the MCEF mod to use web playback"));
            return;
        }
        try {
            String url = this.webUrl.isEmpty() ? com.cubeplayer.client.web.WebSession.lastUrl() : this.webUrl;
            if (com.cubeplayer.client.web.WebSession.browser() == null) {
                if (com.cubeplayer.client.web.WebSession.engineReady()) {
                    com.cubeplayer.client.web.WebSession.open(url);
                }
            } else {
                String current = com.cubeplayer.client.web.WebSession.browser().getURL();
                if (current != null && !current.isBlank()) {
                    url = current;
                }
            }
            this.webUrl = url;
            if (this.webInput != null) {
                this.webInput.setValue(url);
            }
        } catch (Throwable t) {
            showHint(com.cubeplayer.client.L10n.t("浏览器启动失败：", "Browser start failed: ") + t.getMessage());
        }
    }

    private static boolean mcefLoaded() {
        return net.minecraftforge.fml.ModList.get().isLoaded("mcef");
    }

    private boolean webReady() {
        return mcefLoaded() && com.cubeplayer.client.web.WebSession.engineReady();
    }

    private double guiScale() {
        return this.minecraft == null ? 1.0D : this.minecraft.getWindow().getGuiScale();
    }

    private int webPixelX(double mouseX) {
        return (int) Math.round((mouseX - this.webAreaX) * guiScale());
    }

    private int webPixelY(double mouseY) {
        return (int) Math.round((mouseY - this.webAreaY) * guiScale());
    }

    /** 内屏里的网页区域：地址栏 + 网页画面。 */
    private void drawWebPage(GuiGraphics g, int mouseX, int mouseY, int left, int right) {
        drawMusicTabs(g, mouseX, mouseY, left, right);

        boolean lyricHover = hovered(mouseX, mouseY, right - 40, this.screenY + 33, 12, 13);
        g.drawString(this.font, com.cubeplayer.client.L10n.t("词", "Lyr"), right - 39, this.screenY + 35,
                LyricsOverlay.enabled ? COLOR_ACCENT : (lyricHover ? COLOR_TEXT : COLOR_DIM), false);
        boolean fullHover = hovered(mouseX, mouseY, right - 26, this.screenY + 33, 26, 13);
        g.drawString(this.font, com.cubeplayer.client.L10n.t("全屏", "Full"), right - 24, this.screenY + 35, fullHover ? COLOR_ACCENT : COLOR_DIM, false);

        int inputY = this.screenY + 48;
        if (this.webInput != null) {
            this.webInput.setX(left);
            this.webInput.setY(inputY);
            this.webInput.setWidth(Math.max(30, right - left - 20));
        }
        boolean goHover = hovered(mouseX, mouseY, right - 18, inputY - 2, 18, 15);
        g.drawString(this.font, com.cubeplayer.client.L10n.t("去", "Go"), right - 10, inputY + 2, goHover ? COLOR_ACCENT : COLOR_TEXT, false);

        this.webAreaX = left;
        this.webAreaY = inputY + 17;
        this.webAreaW = right - left;
        this.webAreaH = this.screenY + this.screenH - 5 - this.webAreaY;
        if (this.webAreaW <= 4 || this.webAreaH <= 4) {
            return;
        }

        if (!mcefLoaded()) {
            drawWebTip(g, com.cubeplayer.client.L10n.t("需要安装 MCEF 模组", "Requires the MCEF mod"), com.cubeplayer.client.L10n.t("装好后重进游戏即可用网页听歌", "Restart the game after installing MCEF"));
            return;
        }
        if (!webReady()) {
            drawWebTip(g, com.cubeplayer.client.L10n.t("内核准备中…", "Preparing engine…"), com.cubeplayer.client.L10n.t("首次使用需下载约 124MB", "First use needs a ~124MB download"));
            return;
        }
        if (com.cubeplayer.client.web.WebSession.browser() == null) {
            com.cubeplayer.client.web.WebSession
                    .open(this.webUrl.isEmpty() ? com.cubeplayer.client.web.WebSession.lastUrl() : this.webUrl);
        }
        syncWebSize(this.webAreaW, this.webAreaH);
        int texture = com.cubeplayer.client.web.WebSession.textureId();
        if (texture <= 0) {
            drawWebTip(g, com.cubeplayer.client.L10n.t("页面加载中…", "Loading page…"), com.cubeplayer.client.L10n.t("首次加载可能需要十几秒", "First load may take a few seconds"));
            return;
        }
        drawBrowserQuad(texture, this.webAreaX, this.webAreaY, this.webAreaW, this.webAreaH);
    }

    /** 全屏网页：铺满整个游戏窗口。 */
    private void drawWebFullscreen(GuiGraphics g, int mouseX, int mouseY) {
        g.fill(0, 0, this.width, this.height, 0xFF000000);
        this.webAreaX = 0;
        this.webAreaY = 0;
        this.webAreaW = this.width;
        this.webAreaH = this.height;
        if (!webReady()) {
            g.drawCenteredString(this.font, mcefLoaded() ? com.cubeplayer.client.L10n.t("内核准备中…", "Preparing engine…") : com.cubeplayer.client.L10n.t("需要安装 MCEF 模组", "Requires the MCEF mod"),
                    this.width / 2, this.height / 2, COLOR_DIM);
            return;
        }
        if (com.cubeplayer.client.web.WebSession.browser() == null) {
            com.cubeplayer.client.web.WebSession
                    .open(this.webUrl.isEmpty() ? com.cubeplayer.client.web.WebSession.lastUrl() : this.webUrl);
        }
        syncWebSize(this.width, this.height);
        int texture = com.cubeplayer.client.web.WebSession.textureId();
        if (texture > 0) {
            drawBrowserQuad(texture, 0, 0, this.width, this.height);
        }
        boolean exitHover = hovered(mouseX, mouseY, this.width - 86, 4, 80, 16);
        g.fill(this.width - 86, 4, this.width - 6, 20, 0xB0000000);
        g.drawString(this.font, com.cubeplayer.client.L10n.t("退出全屏 Esc", "Exit fullscreen Esc"), this.width - 80, 9, exitHover ? COLOR_ACCENT : COLOR_TEXT, false);
    }

    private void drawWebTip(GuiGraphics g, String line1, String line2) {
        int cx = this.webAreaX + this.webAreaW / 2;
        int cy = this.webAreaY + this.webAreaH / 2 - 8;
        g.drawCenteredString(this.font, line1, cx, cy, COLOR_DIM);
        g.drawCenteredString(this.font, line2, cx, cy + 14, COLOR_DIM);
    }

    private void syncWebSize(int areaW, int areaH) {
        int pixelsW = (int) Math.round(areaW * guiScale());
        int pixelsH = (int) Math.round(areaH * guiScale());
        if (pixelsW != this.webPixelsW || pixelsH != this.webPixelsH) {
            this.webPixelsW = pixelsW;
            this.webPixelsH = pixelsH;
            com.cubeplayer.client.web.WebSession.resize(pixelsW, pixelsH);
        }
    }

    /** 直接把浏览器纹理画到界面上。 */
    private void drawBrowserQuad(int texture, int x, int y, int w, int h) {
        com.mojang.blaze3d.systems.RenderSystem.disableDepthTest();
        com.mojang.blaze3d.systems.RenderSystem.setShader(
                net.minecraft.client.renderer.GameRenderer::getPositionTexShader);
        com.mojang.blaze3d.systems.RenderSystem.setShaderTexture(0, texture);
        com.mojang.blaze3d.vertex.Tesselator tessellator = com.mojang.blaze3d.vertex.Tesselator.getInstance();
        com.mojang.blaze3d.vertex.BufferBuilder buffer = tessellator.getBuilder();
        buffer.begin(com.mojang.blaze3d.vertex.VertexFormat.Mode.QUADS,
                com.mojang.blaze3d.vertex.DefaultVertexFormat.POSITION_TEX);
        buffer.vertex(x, y + h, 0.0D).uv(0.0F, 1.0F).color(255, 255, 255, 255).endVertex();
        buffer.vertex(x + w, y + h, 0.0D).uv(1.0F, 1.0F).color(255, 255, 255, 255).endVertex();
        buffer.vertex(x + w, y, 0.0D).uv(1.0F, 0.0F).color(255, 255, 255, 255).endVertex();
        buffer.vertex(x, y, 0.0D).uv(0.0F, 0.0F).color(255, 255, 255, 255).endVertex();
        tessellator.end();
        com.mojang.blaze3d.systems.RenderSystem.setShaderTexture(0, 0);
        com.mojang.blaze3d.systems.RenderSystem.enableDepthTest();
    }

    /** 平台页点击：全屏按钮、地址栏、去、网页区域。 */
    private boolean handleWebClick(double mouseX, double mouseY, int button, int left, int right) {
        int inputY = this.screenY + 48;
        if (this.webInput != null && hovered(mouseX, mouseY, left - 1, inputY - 2,
                this.webInput.getWidth() + 2, 16)) {
            this.webInput.setFocused(true);
            return super.mouseClicked(mouseX, mouseY, button);
        }
        if (this.webInput != null) {
            this.webInput.setFocused(false);
        }
        if (hovered(mouseX, mouseY, right - 40, this.screenY + 33, 12, 13)) {
            LyricsOverlay.enabled = !LyricsOverlay.enabled;
            return true;
        }
        if (hovered(mouseX, mouseY, right - 26, this.screenY + 33, 26, 13)) {
            this.webFullscreen = true;
            return true;
        }
        if (hovered(mouseX, mouseY, right - 18, inputY - 2, 18, 15)) {
            webNavigate();
            return true;
        }
        if (webReady() && hovered(mouseX, mouseY, this.webAreaX, this.webAreaY, this.webAreaW, this.webAreaH)) {
            com.cubeplayer.client.web.WebSession.mousePress(webPixelX(mouseX), webPixelY(mouseY), button);
            com.cubeplayer.client.web.WebSession.focus();
            this.webDragging = true;
            return true;
        }
        return super.mouseClicked(mouseX, mouseY, button);
    }

    private boolean handleWebFullscreenClick(double mouseX, double mouseY, int button) {
        if (hovered(mouseX, mouseY, this.width - 86, 4, 80, 16)) {
            this.webFullscreen = false;
            return true;
        }
        if (webReady()) {
            com.cubeplayer.client.web.WebSession.mousePress(webPixelX(mouseX), webPixelY(mouseY), button);
            com.cubeplayer.client.web.WebSession.focus();
            this.webDragging = true;
        }
        return true;
    }

    private void webNavigate() {
        if (this.webInput == null) {
            return;
        }
        String text = this.webInput.getValue().trim();
        if (text.isEmpty()) {
            return;
        }
        if (!text.startsWith("http://") && !text.startsWith("https://")) {
            text = "https://" + text;
        }
        this.webInput.setValue(text);
        this.webInput.setFocused(false);
        this.webUrl = text;
        if (mcefLoaded()) {
            try {
                com.cubeplayer.client.web.WebSession.open(text);
            } catch (Throwable t) {
                showHint(com.cubeplayer.client.L10n.t("打开失败：", "Open failed: ") + t.getMessage());
            }
        }
    }

    private void loadNetSongs() {
        this.netSongs.clear();
        this.netSongs.addAll(com.cubeplayer.client.audio.NetMusic.list());
    }

    /** 后台解析地址（直链或 M3U），完成后刷新列表。 */
    private void importNet() {
        if (this.netInput == null || this.netBusy) {
            return;
        }
        String text = this.netInput.getValue().trim();
        if (text.isEmpty()) {
            showHint(com.cubeplayer.client.L10n.t("请先粘贴地址", "Paste an address first"));
            return;
        }
        this.netBusy = true;
        Thread t = new Thread(() -> {
            int added = 0;
            String error = null;
            try {
                added = com.cubeplayer.client.audio.NetMusic.importFrom(text);
            } catch (Exception e) {
                error = e.getMessage() == null ? com.cubeplayer.client.L10n.t("解析失败", "Resolve failed") : e.getMessage();
            }
            int result = added;
            String err = error;
            net.minecraft.client.Minecraft.getInstance().execute(() -> {
                this.netBusy = false;
                loadNetSongs();
                if (err != null) {
                    showHint(com.cubeplayer.client.L10n.t("失败：", "Failed: ") + err);
                } else if (result > 0) {
                    if (this.netInput != null) {
                        this.netInput.setValue("");
                    }
                    showHint(com.cubeplayer.client.L10n.t("已添加 ", "Added ") + result
                    + com.cubeplayer.client.L10n.t(" 首", " songs"));
                } else {
                    showHint(com.cubeplayer.client.L10n.t("地址已在列表中", "Address already in list"));
                }
            });
        }, "CubePlayer-NetImport");
        t.setDaemon(true);
        t.start();
    }

    private boolean handleNetClick(double mouseX, double mouseY, int left, int right) {
        int inputY = this.screenY + 48;
        if (this.netInput != null) {
            if (hovered(mouseX, mouseY, left - 1, inputY - 2, this.netInput.getWidth() + 2, 16)) {
                this.netInput.setFocused(true);
                return super.mouseClicked(mouseX, mouseY, 0);
            }
            this.netInput.setFocused(false);
        }
        if (hovered(mouseX, mouseY, right - 20, inputY - 2, 20, 16)) {
            importNet();
            return true;
        }
        if (this.netBusy) {
            return true;
        }
        int listTop = inputY + 20;
        int rowH = 12;
        int maxRows = Math.max(1, (this.screenY + this.screenH - 26 - listTop) / rowH);
        for (int i = 0; i < Math.min(maxRows, this.netSongs.size()); i++) {
            int rowY = listTop + i * rowH;
            if (hovered(mouseX, mouseY, right - 14, rowY - 2, 14, rowH)) {
                com.cubeplayer.client.audio.NetMusic.remove(i);
                loadNetSongs();
                showHint(com.cubeplayer.client.L10n.t("已删除", "Deleted"));
                return true;
            }
            if (hovered(mouseX, mouseY, left, rowY - 2, right - left - 14, rowH)) {
                com.cubeplayer.client.audio.NetMusic.Entry entry = this.netSongs.get(i);
                MusicPlayer.playUrl(entry.name(), entry.url());
                this.musicTab = 0;
                return true;
            }
        }
        return true;
    }

    /** 曲库服务器页的点击：配置表单 / 目录浏览。 */
    private boolean handleServerClick(double mouseX, double mouseY, int left, int right) {
        if (this.serverEditing) {
            int y = this.screenY + 46;
            if (this.svcUrl != null && this.svcUser != null && this.svcPass != null) {
                boolean hitUrl = hovered(mouseX, mouseY, left - 1, y + 8, this.svcUrl.getWidth() + 2, 16);
                boolean hitUser = hovered(mouseX, mouseY, left - 1, y + 34, this.svcUrl.getWidth() + 2, 16);
                boolean hitPass = hovered(mouseX, mouseY, left - 1, y + 60, this.svcUrl.getWidth() + 2, 16);
                if (hitUrl || hitUser || hitPass) {
                    this.svcUrl.setFocused(hitUrl);
                    this.svcUser.setFocused(hitUser);
                    this.svcPass.setFocused(hitPass);
                    return super.mouseClicked(mouseX, mouseY, 0);
                }
                this.svcUrl.setFocused(false);
                this.svcUser.setFocused(false);
                this.svcPass.setFocused(false);
            }
            if (hovered(mouseX, mouseY, right - 44, y + 80, 44, 13)) {
                serverConnect();
            }
            return true;
        }

        int top = this.screenY + 48;
        if (hovered(mouseX, mouseY, left, top - 2, 30, 12)) {
            serverUp();
            return true;
        }
        if (hovered(mouseX, mouseY, right - 22, top - 2, 22, 12)) {
            this.serverEditing = true;
            if (this.svcUrl != null && this.svcUser != null && this.svcPass != null) {
                this.svcUrl.setValue(com.cubeplayer.client.audio.SubsonicClient.server());
                this.svcUser.setValue(com.cubeplayer.client.audio.SubsonicClient.user());
                this.svcPass.setValue(com.cubeplayer.client.audio.SubsonicClient.password());
            }
            return true;
        }
        if (this.serverBusy) {
            return true;
        }
        int listTop = top + 16;
        int rowH = 12;
        int maxRows = Math.max(1, (this.screenY + this.screenH - 26 - listTop) / rowH);
        for (int i = 0; i < Math.min(maxRows, this.serverNodes.size()); i++) {
            int rowY = listTop + i * rowH;
            if (hovered(mouseX, mouseY, left, rowY - 2, right - left, rowH)) {
                com.cubeplayer.client.audio.SubsonicClient.Node node = this.serverNodes.get(i);
                if (node.dir()) {
                    this.serverStack.push(new String[]{this.serverDirId, this.serverDirTitle});
                    serverLoad(node.id(), node.title());
                } else {
                    MusicPlayer.playUrl(node.title(),
                            com.cubeplayer.client.audio.SubsonicClient.streamUrl(node.id()));
                    this.musicTab = 0;
                }
                return true;
            }
        }
        return true;
    }

    /** 保存配置并测试连接，成功后加载顶层目录。 */
    private void serverConnect() {
        if (this.serverBusy || this.svcUrl == null || this.svcUser == null || this.svcPass == null) {
            return;
        }
        String url = this.svcUrl.getValue().trim();
        String userName = this.svcUser.getValue().trim();
        String pass = this.svcPass.getValue();
        if (url.isEmpty() || userName.isEmpty()) {
            showHint(com.cubeplayer.client.L10n.t("请填写地址和用户名", "Enter address and username"));
            return;
        }
        this.serverBusy = true;
        Thread t = new Thread(() -> {
            String error = null;
            List<com.cubeplayer.client.audio.SubsonicClient.Node> nodes = null;
            try {
                com.cubeplayer.client.audio.SubsonicClient.save(url, userName, pass);
                com.cubeplayer.client.audio.SubsonicClient.ping();
                nodes = com.cubeplayer.client.audio.SubsonicClient.list(null);
            } catch (Exception e) {
                error = e.getMessage() == null ? com.cubeplayer.client.L10n.t("连接失败", "Connection failed") : e.getMessage();
            }
            String err = error;
            List<com.cubeplayer.client.audio.SubsonicClient.Node> result = nodes;
            net.minecraft.client.Minecraft.getInstance().execute(() -> {
                this.serverBusy = false;
                if (err != null) {
                    showHint(com.cubeplayer.client.L10n.t("连接失败：", "Connection failed: ") + err);
                    return;
                }
                this.serverEditing = false;
                this.serverDirId = null;
                this.serverDirTitle = com.cubeplayer.client.L10n.t("音乐库", "Music library");
                this.serverStack.clear();
                this.serverNodes.clear();
                if (result != null) {
                    this.serverNodes.addAll(result);
                }
                showHint(com.cubeplayer.client.L10n.t("已连接", "Connected"));
            });
        }, "CubePlayer-Subsonic");
        t.setDaemon(true);
        t.start();
    }

    private void serverLoad(String id, String title) {
        this.serverBusy = true;
        Thread t = new Thread(() -> {
            String error = null;
            List<com.cubeplayer.client.audio.SubsonicClient.Node> nodes = null;
            try {
                nodes = com.cubeplayer.client.audio.SubsonicClient.list(id);
            } catch (Exception e) {
                error = e.getMessage() == null ? com.cubeplayer.client.L10n.t("加载失败", "Load failed") : e.getMessage();
            }
            String err = error;
            List<com.cubeplayer.client.audio.SubsonicClient.Node> result = nodes;
            net.minecraft.client.Minecraft.getInstance().execute(() -> {
                this.serverBusy = false;
                if (err != null) {
                    showHint(com.cubeplayer.client.L10n.t("失败：", "Failed: ") + err);
                    return;
                }
                this.serverNodes.clear();
                if (result != null) {
                    this.serverNodes.addAll(result);
                }
                this.serverDirId = id;
                this.serverDirTitle = title;
            });
        }, "CubePlayer-Subsonic");
        t.setDaemon(true);
        t.start();
    }

    private void serverUp() {
        if (this.serverStack.isEmpty()) {
            showHint(com.cubeplayer.client.L10n.t("已在顶层", "Already at top level"));
            return;
        }
        String[] previous = this.serverStack.pop();
        serverLoad(previous[0], previous[1]);
    }

    private void loadTracks() {
        this.tracks = MusicLibrary.load();
        this.selectedTrack = -1;
        for (int i = 0; i < this.tracks.size(); i++) {
            if (this.tracks.get(i).displayName().equals(MusicPlayer.currentName())) {
                this.selectedTrack = i;
                break;
            }
        }
    }

    private void playCurrent() {
        if (this.tracks.isEmpty()) {
            loadTracks();
        }
        if (this.tracks.isEmpty()) {
            showHint(com.cubeplayer.client.L10n.t("没有歌曲", "No songs"));
            return;
        }
        int index = Math.max(0, Math.min(this.selectedTrack, this.tracks.size() - 1));
        this.selectedTrack = index;
        MusicPlayer.play(this.tracks.get(index).path(), this.tracks.get(index).displayName());
    }

    private void step(int delta) {
        if (this.tracks.isEmpty()) {
            loadTracks();
        }
        if (this.tracks.isEmpty()) {
            return;
        }
        int current = this.selectedTrack < 0 ? 0 : this.selectedTrack;
        int index = Math.max(0, Math.min(current + delta, this.tracks.size() - 1));
        this.selectedTrack = index;
        MusicPlayer.play(this.tracks.get(index).path(), this.tracks.get(index).displayName());
    }

    private void updateSeek(int mx, int left, int right) {
        int total = MusicPlayer.durationSeconds();
        if (total <= 0) {
            this.seekPreview = -1;
            return;
        }
        int clamped = Math.max(left, Math.min(right, mx));
        this.seekPreview = (int) ((long) total * (clamped - left) / Math.max(1, right - left));
    }

    @Override
    public void mouseMoved(double mouseX, double mouseY) {
        if (this.view == VIEW_MUSIC && this.musicTab == 4 && webReady()
                && hovered(mouseX, mouseY, this.webAreaX, this.webAreaY, this.webAreaW, this.webAreaH)) {
            com.cubeplayer.client.web.WebSession.mouseMove(webPixelX(mouseX), webPixelY(mouseY));
        }
        super.mouseMoved(mouseX, mouseY);
    }

    @Override
    public boolean mouseDragged(double mouseX, double mouseY, int button, double dragX, double dragY) {
        if (this.view == VIEW_MUSIC && this.musicTab == 4 && this.webDragging && webReady()) {
            com.cubeplayer.client.web.WebSession.mouseMove(webPixelX(mouseX), webPixelY(mouseY));
            return true;
        }
        if (this.draggingVideoBar) {
            if (this.videoFullscreen) {
                int timeW = this.font.width("00:00/" + format((int) Math.round(VideoPlayer.durationSeconds())));
                updateVideoSeekPreview((int) mouseX, 42, this.width - timeW - 20);
            } else {
                updateVideoSeekPreview((int) mouseX);
            }
            return true;
        }
        if (this.draggingVideoVolume) {
            applyVideoVolume((int) mouseY);
            return true;
        }
        if (this.draggingProgress) {
            updateSeek((int) mouseX, this.screenX + 8, this.screenX + this.screenW - 8);
            return true;
        }
        return super.mouseDragged(mouseX, mouseY, button, dragX, dragY);
    }

    @Override
    public boolean mouseReleased(double mouseX, double mouseY, int button) {
        if (this.view == VIEW_MUSIC && this.musicTab == 4 && this.webDragging && webReady()) {
            com.cubeplayer.client.web.WebSession.mouseRelease(webPixelX(mouseX), webPixelY(mouseY), button);
            this.webDragging = false;
            return true;
        }
        if (this.draggingVideoBar) {
            this.draggingVideoBar = false;
            double target = this.videoSeekPreview;
            this.videoSeekPreview = -1;
            if (target >= 0) {
                VideoPlayer.seek(target);
            }
            return true;
        }
        if (this.draggingVideoVolume) {
            this.draggingVideoVolume = false;
            return true;
        }
        if (this.draggingProgress) {
            this.draggingProgress = false;
            int target = this.seekPreview;
            this.seekPreview = -1;
            if (target >= 0) {
                MusicPlayer.seek(target);
            }
            return true;
        }
        return super.mouseReleased(mouseX, mouseY, button);
    }

    private static String format(int seconds) {
        return String.format("%02d:%02d", seconds / 60, seconds % 60);
    }

    private int totalPages() {
        return Math.max(1, (CARD_COUNT + CARDS_PER_PAGE - 1) / CARDS_PER_PAGE);
    }

    private void openMusicFolder() {
        openFolder(MusicLibrary.musicDir());
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }
}
