package com.restaurant67.forge;

import com.restaurant67.common.R67Constants;
import com.restaurant67.forge.intestine.IntestineMod;
import com.restaurant67.forge.network.R67Network;
import com.restaurant67.forge.sorcery.SorceryMod;
import com.restaurant67.forge.sorcery.SorceryDomainManager;
import com.restaurant67.forge.station.StationFloorPass;
import com.restaurant67.forge.station.StationNetwork;
import com.restaurant67.forge.station.StationRegistries;
import com.restaurant67.forge.toilet.ToiletModule;
import com.restaurant67.forge.tyrancy.TyrannyMod;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.fml.ModLoadingContext;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.config.ModConfig;
import net.minecraftforge.fml.javafmlmod.FMLJavaModLoadingContext;

/**
 * Restaurant 67 的 Forge 1.20.1 入口。
 */
@Mod(Restaurant67Mod.MODID)
public final class Restaurant67Mod {

    public static final String MODID = R67Constants.MOD_ID;

    public Restaurant67Mod() {
        IEventBus modBus = FMLJavaModLoadingContext.get().getModEventBus();
        R67Items.ITEMS.register(modBus);
        R67Effects.EFFECTS.register(modBus);
        R67EntityTypes.ENTITY_TYPES.register(modBus);
        R67Blocks.BLOCKS.register(modBus);
        R67Sounds.SOUNDS.register(modBus);
        R67Tabs.TABS.register(modBus);

        ModLoadingContext.get().registerConfig(ModConfig.Type.COMMON, R67Config.SPEC);

        // 注册领域同步网络通道（方案D）
        R67Network.register();

        // 注册静态事件监听（tick 驱动、目标/攻击兜底）
        MinecraftForge.EVENT_BUS.register(DomainManager.class);
        // 注册方案D封禁与同步事件（挖掘/爆炸/传送/活塞、登录同步）
        MinecraftForge.EVENT_BUS.register(DomainProtectionEvents.class);

        // 领域展开大扩展：各模块自包含注册（EXPANSION §0）
        IntestineMod.register(modBus);
        StationRegistries.register(modBus);
        StationNetwork.register();
        ToiletModule.register(modBus);
        SorceryMod.register(modBus);
        TyrannyMod.register(modBus);

        // 集成：奇异法术领域拥有者可在站台自由换层（StationFloorPass 扩展点）
        StationFloorPass.setProvider(entity -> {
            if (!(entity instanceof ServerPlayer player)) {
                return false;
            }
            MinecraftServer server = player.getServer();
            return server != null
                    && SorceryDomainManager.hasActiveGlobal(server, player.getUUID());
        });
    }
}