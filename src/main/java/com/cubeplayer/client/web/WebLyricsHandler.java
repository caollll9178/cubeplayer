package com.cubeplayer.client.web;

import org.cef.browser.CefBrowser;
import org.cef.browser.CefFrame;
import org.cef.callback.CefNative;
import org.cef.callback.CefQueryCallback;
import org.cef.handler.CefMessageRouterHandler;

/**
 * 网页 → Java 的消息通道，只用来收歌词上报（cp|进度|歌名|歌手|歌词行）。
 */
public final class WebLyricsHandler implements CefMessageRouterHandler, CefNative {

    @Override
    public boolean onQuery(CefBrowser browser, CefFrame frame, long queryId, String request,
                           boolean persistent, CefQueryCallback callback) {
        WebLyrics.report(request);
        callback.success("");
        return true;
    }

    @Override
    public void onQueryCanceled(CefBrowser browser, CefFrame frame, long queryId) {
    }

    @Override
    public void setNativeRef(String identifer, long nativeRef) {
    }

    @Override
    public long getNativeRef(String identifer) {
        return 0L;
    }
}
