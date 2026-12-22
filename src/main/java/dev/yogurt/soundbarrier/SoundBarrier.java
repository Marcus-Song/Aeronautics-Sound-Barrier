package dev.yogurt.soundbarrier;

import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.common.Mod;
import net.neoforged.fml.config.ModConfig;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Sonic booms, vapour cones and shock rings for fast Sable / Create Aeronautics physics structures.
 * Everything runs on the client: each client measures the speed of the structures it can see.
 */
@Mod(SoundBarrier.MOD_ID)
public final class SoundBarrier {
    public static final String MOD_ID = "soundbarrier";
    public static final Logger LOG = LoggerFactory.getLogger(MOD_ID);

    public SoundBarrier(IEventBus modBus, ModContainer container) {
        container.registerConfig(ModConfig.Type.CLIENT, SonicConfig.SPEC);
        LOG.info("Aeronautics: Sound Barrier loaded");
    }
}
