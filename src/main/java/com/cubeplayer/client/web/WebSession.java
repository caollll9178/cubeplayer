package com.cubeplayer.client.web;

import com.cinemamod.mcef.MCEF;
import com.cinemamod.mcef.MCEFBrowser;
import net.minecraftforge.fml.loading.FMLPaths;
import org.cef.browser.CefMessageRouter;
import org.cef.browser.CefMessageRouter.CefMessageRouterConfig;
import org.lwjgl.glfw.GLFW;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

/**
 * 网页播放会话：浏览器对象常驻，离开页面后音乐仍在后台播放。
 * 只在安装了 MCEF 且其内核初始化完成后才会真正创建浏览器。
 */
public final class WebSession {

    /** 默认打开网易云音乐网页版。 */
    public static final String DEFAULT_URL = "https://music.163.com";

    /** 在网页里跑的小脚本：每半秒把进度、歌名、歌词行发回 Java（cpQuery + 控制台两条路）。 */
    private static final String SCRIPT = String.join("\n",
            "(function(){",
            "  if (window.__cpStarted) { return; }",
            "  window.__cpStarted = true; window.__cpN = 0;",
            "  var docs = function(){ var list = [document];",
            "    var fs = document.querySelectorAll('iframe');",
            "    for (var i = 0; i < fs.length; i++) { try { var d = fs[i].contentDocument;",
            "      if (d) { list.push(d); } } catch(e){} } return list; };",
            "  var pickAny = function(sels){ var ds = docs();",
            "    for (var d = 0; d < ds.length; d++) { for (var i = 0; i < sels.length; i++) {",
            "      try { var e = ds[d].querySelector(sels[i]);",
            "        if (e) { var v = (e.textContent || '').replace(/[\\r\\n\\t]+/g, ' ').trim();",
            "          if (v) { return v; } } } catch(e){} } } return ''; };",
            "  var visible = function(el){ try { var r = el.getBoundingClientRect();",
            "    return r.height > 8 && r.width > 8; } catch(e) { return false; } };",
            "  var findLine = function(){ var ds = docs();",
            "    for (var d = 0; d < ds.length; d++) { var hit;",
            "      try { hit = ds[d].querySelectorAll('[class*=\"lyric\"][class*=\"cur\"],'",
            "        + '[class*=\"lyric\"][class*=\"active\"],[class*=\"lrc\"][class*=\"cur\"],'",
            "        + '[class*=\"lrc\"][class*=\"active\"]'); } catch(e) { continue; }",
            "      for (var i = 0; i < hit.length; i++) {",
            "        var t1 = (hit[i].textContent || '').replace(/[\\r\\n\\t]+/g, ' ').trim();",
            "        if (t1 && t1.length <= 60 && visible(hit[i])) { return t1; } } }",
            "    for (var d2 = 0; d2 < ds.length; d2++) { var boxes;",
            "      try { boxes = ds[d2].querySelectorAll('[class*=\"lyric\"],[class*=\"lrc\"]'); }",
            "      catch(e) { continue; }",
            "      for (var b = 0; b < boxes.length; b++) { var box = boxes[b];",
            "        if (!visible(box)) { continue; }",
            "        var kids = box.children || [];",
            "        if (kids.length < 3) { continue; }",
            "        var counts = {}, texts = {}, n = 0;",
            "        for (var k = 0; k < kids.length; k++) {",
            "          var txt = (kids[k].textContent || '').replace(/[\\r\\n\\t]+/g, ' ').trim();",
            "          if (!txt || txt.length > 60) { continue; }",
            "          var col = ''; try { col = getComputedStyle(kids[k]).color; } catch(e) {}",
            "          counts[col] = (counts[col] || 0) + 1; texts[col] = txt; n++; }",
            "        if (n < 3) { continue; }",
            "        var bestCol = '', bestCount = 1e9;",
            "        for (var c in counts) { if (counts[c] < bestCount) { bestCount = counts[c];",
            "          bestCol = c; } }",
            "        if (bestCount === 1 && texts[bestCol]) { return texts[bestCol]; }",
            "        var rect = box.getBoundingClientRect(); var center = rect.top + rect.height / 2;",
            "        var middle = '', bestDist = 1e9;",
            "        for (var k2 = 0; k2 < kids.length; k2++) { var r = kids[k2].getBoundingClientRect();",
            "          if (r.height < 4) { continue; }",
            "          var tx = (kids[k2].textContent || '').replace(/[\\r\\n\\t]+/g, ' ').trim();",
            "          if (!tx || tx.length > 60) { continue; }",
            "          var dist = Math.abs((r.top + r.height / 2) - center);",
            "          if (dist < bestDist) { bestDist = dist; middle = tx; } }",
            "        if (middle) { return middle; } } }",
            "    return ''; };",
            "  var timeFromText = function(){ var ds = docs();",
            "    for (var d = 0; d < ds.length; d++) { var els;",
            "      try { els = ds[d].querySelectorAll('[class*=\"progress\"],[class*=\"time\"],[class*=\"player\"]'); }",
            "      catch(e) { continue; }",
            "      for (var i = 0; i < els.length; i++) {",
            "        var t = (els[i].textContent || '').replace(/[\\r\\n\\t]+/g, ' ').trim();",
            "        if (t.length > 40) { continue; }",
            "        var m = t.match(/(\\d{1,2}):(\\d{2})\\s*\\/\\s*(\\d{1,2}):(\\d{2})/);",
            "        if (m) { return parseInt(m[1], 10) * 60 + parseInt(m[2], 10); } } }",
            "    return -1; };",
            "  var audio = function(){ var ds = docs();",
            "    for (var d = 0; d < ds.length; d++) { try { var a = ds[d].querySelector('audio,video');",
            "      if (a) { return a; } } catch(e){} } return null; };",
            "  var clean = function(s){ return (s || '').replace(/\\|/g, '/').replace(/[\\r\\n\\t]+/g, ' ').trim(); };",
            "  var report = function(){",
            "    var a = audio(); var t = a ? a.currentTime : 0;",
            "    if (!a) { var tt = timeFromText(); if (tt >= 0) { t = tt; } }",
            "    var name = pickAny(['.m-playbar .words .name', '.player__song .song_name',",
            "      '.song_name', '.player__songname', '[class*=\"song_name\"]',",
            "      '[class*=\"songname\"]', '[class*=\"songName\"]']);",
            "    if (name.length > 30 || /播放|添加到歌单|分享|下载|收藏/.test(name)) { name = ''; }",
            "    var by = pickAny(['.m-playbar .words .by', '.player__song .singer_name',",
            "      '.singer_name', '[class*=\"singer\"]']);",
            "    if (by.length > 30) { by = ''; }",
            "    var line = findLine();",
            "    if (!name) { name = document.title; }",
            "    var payload = 'cp|' + t.toFixed(1) + '|' + clean(name) + '|' + clean(by) + '|' + clean(line);",
            "    try { var f = window.cpQuery || window.cefQuery;",
            "      if (f) { f({request: payload, onSuccess: function(){}, onFailure: function(){}}); } } catch(e){}",
            "    try { console.log('CPLYRIC|' + payload); } catch(e){}",
            "    if ((++window.__cpN % 10) === 0) {",
            "      try { console.log('CPLYRIC_REPORT t=' + t.toFixed(1) + ' name=' + clean(name)",
            "        + ' by=' + clean(by) + ' line=' + clean(line)); } catch(e){} }",
            "  };",
            "  setInterval(report, 500);",
            "  setTimeout(report, 300);",
            "  setTimeout(function(){ try { var ds = docs(); var out = [];",
            "    for (var d = 0; d < ds.length; d++) {",
            "      var els = ds[d].querySelectorAll('[class*=\"lyric\"],[class*=\"lrc\"]');",
            "      for (var i = 0; i < els.length && out.length < 6; i++) { var el = els[i];",
            "        var kids = el.children || []; if (kids.length < 2) { continue; }",
            "        var sample = [];",
            "        for (var k = 0; k < Math.min(kids.length, 4); k++) {",
            "          var c = kids[k]; var col = '';",
            "          try { col = getComputedStyle(c).color; } catch(e) {}",
            "          sample.push(((c.className || '') + '') + '{' + col + '}'",
            "            + '[' + (c.textContent || '').replace(/\\s+/g, '').slice(0, 8) + ']'); }",
            "        out.push('BOX ' + ((el.className || '') + '') + ' n=' + kids.length",
            "          + ' :: ' + sample.join(' , ')); } }",
            "    console.log('CPLYRIC_DOM2 ' + out.join(' || ')); } catch(e){} }, 4000);",
            "})();");

    private static MCEFBrowser browser;
    private static CefMessageRouter router;
    private static int tickCounter;

    private WebSession() {
    }

    /** MCEF 的 Chromium 内核是否已就绪（首次启动需要下载内核）。 */
    public static boolean engineReady() {
        return MCEF.isInitialized();
    }

    public static MCEFBrowser browser() {
        return browser;
    }

    /** 打开网址：已有浏览器就跳转，没有就创建。 */
    public static MCEFBrowser open(String url) {
        if (url == null || url.isBlank() || !MCEF.isInitialized()) {
            return browser;
        }
        com.cubeplayer.client.DeviceContext.claim();
        if (browser == null) {
            // 必须在创建浏览器之前装好消息通道，否则网页里拿不到 cpQuery
            installBridge();
            browser = MCEF.createBrowser(url, true);
        } else if (!url.equals(browser.getURL())) {
            browser.loadURL(url);
        }
        saveUrl(url);
        return browser;
    }

    /** 安装网页 → Java 的通道（必须在建浏览器之前调用）。 */
    private static void installBridge() {
        if (router != null) {
            return;
        }
        try {
            router = CefMessageRouter.create(new CefMessageRouterConfig("cpQuery", "cpCancel"),
                    new WebLyricsHandler());
            MCEF.getClient().getHandle().addMessageRouter(router);
        } catch (Throwable ignored) {
        }
        try {
            MCEF.getClient().getHandle().addDisplayHandler(new WebConsoleHandler());
        } catch (Throwable ignored) {
        }
    }

    /** 每帧调用：定期往网页里补注入歌词脚本（页面刷新后脚本会丢）。 */
    public static void tick() {
        if (browser == null) {
            return;
        }
        if (++tickCounter % 40 != 0) {
            return;
        }
        try {
            browser.executeJavaScript(SCRIPT, "", 0);
        } catch (Throwable ignored) {
        }
    }

    /** 浏览器纹理 id，0 表示还没画出第一帧。 */
    public static int textureId() {
        if (browser == null || browser.getRenderer() == null) {
            return 0;
        }
        return browser.getRenderer().getTextureID();
    }

    public static void resize(int width, int height) {
        if (browser != null && width > 0 && height > 0) {
            browser.resize(width, height);
        }
    }

    public static void close() {
        if (browser != null) {
            try {
                browser.close();
            } catch (Throwable ignored) {
            }
            browser = null;
        }
        WebLyrics.reset();
    }

    public static void focus() {
        if (browser != null) {
            browser.setFocus(true);
        }
    }

    public static void mouseMove(int x, int y) {
        if (browser != null) {
            browser.sendMouseMove(x, y);
        }
    }

    public static void mousePress(int x, int y, int button) {
        if (browser != null) {
            browser.sendMousePress(x, y, button);
        }
    }

    public static void mouseRelease(int x, int y, int button) {
        if (browser != null) {
            browser.sendMouseRelease(x, y, button);
        }
    }

    public static void scroll(int x, int y, double delta) {
        if (browser != null) {
            browser.sendMouseWheel(x, y, delta, 0);
        }
    }

    public static void pressKey(int glfwKey, int scanCode, int modifiers) {
        if (browser != null) {
            browser.sendKeyPress(cefKey(glfwKey), scanCode, cefModifiers(modifiers));
        }
    }

    public static void releaseKey(int glfwKey, int scanCode, int modifiers) {
        if (browser != null) {
            browser.sendKeyRelease(cefKey(glfwKey), scanCode, cefModifiers(modifiers));
        }
    }

    public static void typeChar(char codePoint, int modifiers) {
        if (browser != null && codePoint != 0) {
            browser.sendKeyTyped(codePoint, cefModifiers(modifiers));
        }
    }

    /** 上次使用的网址。 */
    public static String lastUrl() {
        try {
            Path file = urlFile();
            if (Files.exists(file)) {
                String text = Files.readString(file, StandardCharsets.UTF_8).trim();
                if (!text.isEmpty()) {
                    return text;
                }
            }
        } catch (Exception ignored) {
        }
        return DEFAULT_URL;
    }

    private static void saveUrl(String url) {
        try {
            Path file = urlFile();
            Files.createDirectories(file.getParent());
            Files.writeString(file, url, StandardCharsets.UTF_8);
        } catch (Exception ignored) {
        }
    }

    private static Path urlFile() {
        return FMLPaths.GAMEDIR.get().resolve("cubeplayer").resolve("web").resolve("url.txt");
    }

    /** GLFW 按键码转 Chromium 使用的 Windows 虚拟键码（常用键）。 */
    private static int cefKey(int glfwKey) {
        return switch (glfwKey) {
            case GLFW.GLFW_KEY_ENTER, GLFW.GLFW_KEY_KP_ENTER -> 13;
            case GLFW.GLFW_KEY_TAB -> 9;
            case GLFW.GLFW_KEY_BACKSPACE -> 8;
            case GLFW.GLFW_KEY_ESCAPE -> 27;
            case GLFW.GLFW_KEY_DELETE -> 46;
            case GLFW.GLFW_KEY_LEFT -> 37;
            case GLFW.GLFW_KEY_UP -> 38;
            case GLFW.GLFW_KEY_RIGHT -> 39;
            case GLFW.GLFW_KEY_DOWN -> 40;
            case GLFW.GLFW_KEY_HOME -> 36;
            case GLFW.GLFW_KEY_END -> 35;
            case GLFW.GLFW_KEY_PAGE_UP -> 33;
            case GLFW.GLFW_KEY_PAGE_DOWN -> 34;
            default -> glfwKey;
        };
    }

    /** GLFW 修饰键转 Chromium 的修饰位。 */
    private static int cefModifiers(int modifiers) {
        int result = 0;
        if ((modifiers & GLFW.GLFW_MOD_SHIFT) != 0) {
            result |= 2;
        }
        if ((modifiers & GLFW.GLFW_MOD_CONTROL) != 0) {
            result |= 4;
        }
        if ((modifiers & GLFW.GLFW_MOD_ALT) != 0) {
            result |= 8;
        }
        return result;
    }
}
