package com.cubeplayer;

import com.cubeplayer.registry.ModItems;
import com.cubeplayer.registry.ModTabs;
import com.mojang.logging.LogUtils;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.javafmlmod.FMLJavaModLoadingContext;
import org.slf4j.Logger;

/**
 * CubePlayer 主类：负责把物品和创造模式页签注册进 Forge。
 */
@Mod(CubePlayer.MODID)
public class CubePlayer {

    public static final String MODID = "cubeplayer";
    public static final Logger LOGGER = LogUtils.getLogger();

    public CubePlayer() {
        IEventBus bus = FMLJavaModLoadingContext.get().getModEventBus();
        ModItems.ITEMS.register(bus);
        ModTabs.TABS.register(bus);
        com.cubeplayer.network.ModNetwork.register();

        LOGGER.info("[CubePlayer] 模组加载成功，准备就绪。");
    }
}
