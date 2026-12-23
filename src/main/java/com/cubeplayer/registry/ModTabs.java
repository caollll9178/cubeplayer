package com.cubeplayer.registry;

import com.cubeplayer.CubePlayer;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.RegistryObject;

/**
 * 创造模式页签。
 */
public final class ModTabs {

    public static final DeferredRegister<CreativeModeTab> TABS =
            DeferredRegister.create(Registries.CREATIVE_MODE_TAB, CubePlayer.MODID);

    public static final RegistryObject<CreativeModeTab> MAIN = TABS.register("main",
            () -> CreativeModeTab.builder()
                    .title(Component.translatable("itemGroup.cubeplayer"))
                    .icon(() -> new ItemStack(ModItems.MP3.get()))
                    .displayItems((params, output) -> {
                        output.accept(ModItems.MP3.get());
                        output.accept(ModItems.MP4.get());
                    })
                    .build());

    private ModTabs() {
    }
}
