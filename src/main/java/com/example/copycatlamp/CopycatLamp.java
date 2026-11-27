package com.example.copycatlamp;

import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.common.Mod;
import net.neoforged.fml.config.ModConfig;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.TagsUpdatedEvent;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import net.neoforged.neoforge.event.level.BlockEvent;
import net.neoforged.neoforge.event.level.ChunkEvent;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;
import net.neoforged.neoforge.event.tick.LevelTickEvent;

@Mod(CopycatLamp.MOD_ID)
public class CopycatLamp {
    public static final String MOD_ID = "copycatlamp";

    public CopycatLamp(IEventBus modBus, ModContainer container) {
        container.registerConfig(ModConfig.Type.COMMON, Config.SPEC);
        // Всё работает на сервере, поэтому подписываемся на игровую шину.
        NeoForge.EVENT_BUS.addListener((BlockEvent.NeighborNotifyEvent e) -> LampSync.onNeighborNotify(e));
        NeoForge.EVENT_BUS.addListener((PlayerInteractEvent.RightClickBlock e) -> LampSync.onRightClick(e));
        NeoForge.EVENT_BUS.addListener((ChunkEvent.Load e) -> LampSync.onChunkLoad(e));
        NeoForge.EVENT_BUS.addListener((LevelTickEvent.Post e) -> LampSync.onLevelTick(e));
        NeoForge.EVENT_BUS.addListener((TagsUpdatedEvent e) -> LampSync.clearLampCache());
        NeoForge.EVENT_BUS.addListener((ServerStoppedEvent e) -> LampSync.clear());
    }
}
