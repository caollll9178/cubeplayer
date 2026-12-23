package com.cubeplayer.client.web;

import org.cef.CefSettings;
import org.cef.browser.CefBrowser;
import org.cef.browser.CefFrame;
import org.cef.handler.CefDisplayHandler;

/**
 * 控制台通道：网页里 console.log("CPLYRIC|...") 会被这里接住，
 * 作为 cpQuery 消息通道的备份（有些页面里 cpQuery 不可用）。
 */
public final class WebConsoleHandler implements CefDisplayHandler {

    @Override
    public void onAddressChange(CefBrowser browser, CefFrame frame, String url) {
    }

    @Override
    public void onTitleChange(CefBrowser browser, String title) {
    }

    @Override
    public boolean onTooltip(CefBrowser browser, String text) {
        return false;
    }

    @Override
    public void onStatusMessage(CefBrowser browser, String value) {
    }

    @Override
    public boolean onConsoleMessage(CefBrowser browser, CefSettings.LogSeverity level, String message,
                                    String source, int line) {
        if (message != null && message.startsWith("CPLYRIC|")) {
            WebLyrics.report(message);
            return true;
        }
        return false;
    }

    @Override
    public boolean onCursorChange(CefBrowser browser, int cursorType) {
        return false;
    }
}
