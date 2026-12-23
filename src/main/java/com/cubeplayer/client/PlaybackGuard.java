package com.cubeplayer.client;

import com.cubeplayer.CubePlayer;
import com.cubeplayer.client.audio.MusicPlayer;
import com.cubeplayer.registry.ModItems;
import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.ModList;
import net.minecraftforge.fml.common.Mod;

/**
 * 播放守卫：音乐归属于“开始播放的那台设备”，设备离开背包就立刻停止（网页播放一并关闭）。
 */
@Mod.EventBusSubscriber(modid = CubePlayer.MODID, value = Dist.CLIENT, bus = Mod.EventBusSubscriber.Bus.FORGE)
public final class PlaybackGuard {

    @SubscribeEvent
    public static void onClientTick(TickEvent.ClientTickEvent event) {
        if (event.phase != TickEvent.Phase.END) {
            return;
        }
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || mc.level == null) {
            stopAll();
            return;
        }
        if (!DeviceContext.hasOwner()) {
            // 没有记录归属（例如联机同步来的播放）时，身上没有任何设备才停止
            if (!hasAnyDevice(mc.player.getInventory())) {
                stopAll();
            }
            return;
        }
        if (!DeviceContext.ownerPresent(mc)) {
            stopAll();
            DeviceContext.clearOwner();
        }
    }

    private static void stopAll() {
        if (MusicPlayer.isPlaying()) {
            MusicPlayer.stop();
        }
        if (ModList.get().isLoaded("mcef")) {
            try {
                if (com.cubeplayer.client.web.WebSession.browser() != null) {
                    com.cubeplayer.client.web.WebSession.close();
                }
            } catch (Throwable ignored) {
            }
        }
    }

    /** 背包或副手里有 MP3 / MP4 任意一个都算持有播放设备。 */
    private static boolean hasAnyDevice(Inventory inventory) {
        for (ItemStack stack : inventory.items) {
            if (stack.is(ModItems.MP3.get()) || stack.is(ModItems.MP4.get())) {
                return true;
            }
        }
        for (ItemStack stack : inventory.offhand) {
            if (stack.is(ModItems.MP3.get()) || stack.is(ModItems.MP4.get())) {
                return true;
            }
        }
        return false;
    }

    private PlaybackGuard() {
    }
}
