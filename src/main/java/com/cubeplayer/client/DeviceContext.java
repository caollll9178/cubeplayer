package com.cubeplayer.client;

import com.cubeplayer.registry.ModItems;
import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;

/**
 * 设备归属：记录“当前打开的 MP3/MP4 在背包的哪个格子”，
 * 播放开始时把这个格子记为播放的主人。主人离开背包就停止播放。
 */
public final class DeviceContext {

    /** 当前打开界面所对应的设备格子；-1 表示不是从物品打开的。 */
    private static int screenSlot = -1;
    private static boolean screenMp3;

    /** 正在播放的设备格子；-1 表示没有归属。 */
    private static int ownerSlot = -1;
    private static boolean ownerMp3;

    private DeviceContext() {
    }

    /** 打开设备界面时记录它所在的格子。 */
    public static void enterDevice(boolean mp3, int slot) {
        screenSlot = slot;
        screenMp3 = mp3;
    }

    /** 开始播放时把当前设备认作播放主人。 */
    public static void claim() {
        if (screenSlot >= 0) {
            ownerSlot = screenSlot;
            ownerMp3 = screenMp3;
        }
    }

    public static boolean hasOwner() {
        return ownerSlot >= 0;
    }

    /** 播放主人是否还在背包里。 */
    public static boolean ownerPresent(Minecraft mc) {
        if (ownerSlot < 0) {
            return true;
        }
        if (mc.player == null) {
            return false;
        }
        Inventory inventory = mc.player.getInventory();
        ItemStack stack;
        if (ownerSlot == 40) {
            stack = inventory.offhand.get(0);
        } else if (ownerSlot >= 0 && ownerSlot < inventory.items.size()) {
            stack = inventory.items.get(ownerSlot);
        } else {
            return false;
        }
        Item wanted = ownerMp3 ? ModItems.MP3.get() : ModItems.MP4.get();
        return stack.is(wanted);
    }

    public static void clearOwner() {
        ownerSlot = -1;
    }
}
