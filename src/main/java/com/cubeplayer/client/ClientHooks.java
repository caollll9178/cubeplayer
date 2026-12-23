package com.cubeplayer.client;

import com.cubeplayer.client.screen.Mp3Screen;
import com.cubeplayer.client.screen.Mp4Screen;
import net.minecraft.client.Minecraft;

/**
 * 客户端专用入口，只在客户端被调用。
 */
public final class ClientHooks {

    private ClientHooks() {
    }

    public static void openMp3Screen(int slot) {
        DeviceContext.enterDevice(true, slot);
        Minecraft.getInstance().setScreen(new Mp3Screen());
    }

    public static void openMp4Screen(int slot) {
        DeviceContext.enterDevice(false, slot);
        Minecraft.getInstance().setScreen(new Mp4Screen());
    }
}
