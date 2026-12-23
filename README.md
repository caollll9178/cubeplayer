# CubePlayer

An in-game MP3 / MP4 device for **Minecraft 1.20.1 (Forge 47.x)**.

CubePlayer adds craftable MP3 and MP4 items. Right-click to open a device screen and
use it as a music player, e-book reader, video player, dictionary, picture viewer and
folder shortcut — and the MP4 can even open music platform web pages (NetEase Cloud
Music, QQ Music, ...) so you can listen to your own playlists without downloading files.

[中文说明](README.zh-CN.md)

## Features

- **Music**: local mp3 files, online mp3/M3U links, self-hosted Subsonic libraries
  (Navidrome / Airsonic), and a built-in web player.
- **Web player (MP4)**: open NetEase / QQ Music inside the device, scan the QR code to
  log in and play your playlists, with lyrics shown at the top of the game screen.
- **Books**: read .txt novels with page jump and per-book bookmarks, plus bundled
  manuals (Chinese / English).
- **Video**: H.264 MP4 playback with seek, volume, rotation and fullscreen.
- **Dictionary**: offline English <-> Chinese lookup.
- **Pictures**: view png/jpg files inside the device.
- **Multiplayer**: nearby players hear the music you play (server-synced).

## Requirements

- Minecraft 1.20.1, Forge 47.4.32 (or compatible 47.x)
- Java 17
- Optional: [MCEF 2.1.6 (1.20.1 Forge)](https://modrinth.com/mod/mcef) — required only
  for the **Web** tab. Its first launch downloads about 124MB of Chromium runtime.

## Installation

1. Install Forge 1.20.1.
2. Put `cubeplayer-0.2 Beta 1.20.1 forge.jar` into `.minecraft/mods`.
3. (Optional) Put `mcef-forge-2.1.6-1.20.1.jar` into `.minecraft/mods` to enable the
   web music player.
4. Launch the game. Craft the MP3 / MP4 and right-click it.

## Where files go

```
.minecraft/cubeplayer/music      .mp3 (+ same-name .lrc lyrics)
.minecraft/cubeplayer/videos     .mp4 (H.264)
.minecraft/cubeplayer/books      .txt
.minecraft/cubeplayer/pictures   .png / .jpg
.minecraft/cubeplayer/dict       dict.txt (english<TAB>chinese)
```

The MP4 "Folders" card opens these folders directly.

## Version

0.2 Beta

## Author

Caollll (LYC)
