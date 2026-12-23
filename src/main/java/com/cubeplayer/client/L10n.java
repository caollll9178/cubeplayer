package com.cubeplayer.client;

import net.minecraft.client.Minecraft;

import java.util.Locale;

/**
 * 中英双语文本：游戏语言是英语时返回英文，其余情况返回中文。
 */
public final class L10n {

    private static String cachedCode;
    private static boolean cachedEnglish;

    private L10n() {
    }

    public static boolean isEnglish() {
        try {
            String code = Minecraft.getInstance().getLanguageManager().getSelected();
            if (code == null) {
                return false;
            }
            if (!code.equals(cachedCode)) {
                cachedCode = code;
                cachedEnglish = code.toLowerCase(Locale.ROOT).startsWith("en");
            }
            return cachedEnglish;
        } catch (Throwable ignored) {
            return false;
        }
    }

    /** zh 为中文，en 为英文。 */
    public static String t(String zh, String en) {
        return isEnglish() ? en : zh;
    }
}
