package com.cubeplayer.registry;

import com.cubeplayer.CubePlayer;
import com.cubeplayer.item.Mp3Item;
import com.cubeplayer.item.Mp4Item;
import net.minecraft.world.item.Item;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraftforge.registries.RegistryObject;

/**
 * 物品注册表。
 */
public final class ModItems {

    public static final DeferredRegister<Item> ITEMS =
            DeferredRegister.create(ForgeRegistries.ITEMS, CubePlayer.MODID);

    public static final RegistryObject<Item> MP3 =
            ITEMS.register("mp3", () -> new Mp3Item(new Item.Properties().stacksTo(1)));

    public static final RegistryObject<Item> MP4 =
            ITEMS.register("mp4", () -> new Mp4Item(new Item.Properties().stacksTo(1)));

    private ModItems() {
    }
}
