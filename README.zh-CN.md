# CubePlayer（方块播放器）

Minecraft **1.20.1（Forge 47.x）** 的**游戏内 MP3 / MP4 播放器**模组。

CubePlayer 添加了可合成的 MP3 与 MP4 物品，手持右键即可打开设备界面，把它当作音乐播放器、
小说阅读器、视频播放器、词典、图片查看器和文件夹快捷入口使用；MP4 还能直接打开网易云音乐、
QQ 音乐等平台的网页版，登录后听自己的歌单，不需要先下载文件。

[English README](README.md)

## 功能

- **音乐**：本地 mp3、在线 mp3/M3U 直链、自建曲库（Navidrome / Airsonic 等 Subsonic 服务）、
  以及内置网页播放（平台页）。
- **网页播放（MP4）**：在设备里打开网易云 / QQ 音乐，扫码登录后播放自己的歌单，
  歌词会以字幕形式显示在游戏画面顶部。
- **小说**：阅读 .txt，支持页码跳转与每本书独立书签；首次进游戏会自动附带中英文说明书。
- **视频**：H.264 MP4，支持进度拖动、音量、顺时针旋转 90°、全屏。
- **词典**：离线英↔中双向查询（内置我的世界物品名 + CC-CEDICT 词库）。
- **图片**：设备内查看 png / jpg 图片。
- **联机**：附近玩家能听到你播放的音乐（由服务端同步）。

## 前置要求

- Minecraft 1.20.1，Forge 47.4.32（兼容 47.x）
- Java 17
- 可选：[MCEF 2.1.6（1.20.1 Forge）](https://modrinth.com/mod/mcef) —— 只有「平台」网页功能需要；
  首次使用会下载约 124MB 的 Chromium 内核。

## 安装

1. 安装 Forge 1.20.1。
2. 把 `cubeplayer-0.2 Beta 1.20.1 forge.jar` 放进 `.minecraft/mods`。
3. （可选）把 `mcef-forge-2.1.6-1.20.1.jar` 一起放进 `mods`，即可使用网页听歌。
4. 启动游戏，合成 MP3 / MP4 后右键使用。

## 文件放哪里

```
.minecraft/cubeplayer/music      .mp3（可放同名 .lrc 歌词）
.minecraft/cubeplayer/videos     .mp4（H.264）
.minecraft/cubeplayer/books      .txt
.minecraft/cubeplayer/pictures   .png / .jpg
.minecraft/cubeplayer/dict       dict.txt（英文<Tab>中文）
```

MP4 主界面的「文件夹」卡片可以直接打开这些目录。

## 播放规则

播放归属于「开始播放的那台设备」：把这台 MP3/MP4 丢出、放进容器或移出原格子，
音乐与网页播放会立即停止；同一时间只播放一首歌。

## 版本

0.2 Beta

## 作者

Caollll (LYC)
