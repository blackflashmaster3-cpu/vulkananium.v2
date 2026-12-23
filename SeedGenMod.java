package dev.seedgen;

import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.loader.api.FabricLoader;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/** Gate. Touches no Minecraft or Fabric API classes until every check passes. */
public final class SeedGenMod implements ClientModInitializer {
    static final Logger LOG = LoggerFactory.getLogger("SeedGen");

    public static boolean active;

    @Override
    public void onInitializeClient() {
        var errors = Requirements.check(Runtime.version().feature(),
                version("minecraft"), version("fabricloader"), version("fabric-api"));
        if (errors.isEmpty()) {
            try {
                var v = net.minecraft.SharedConstants.getCurrentVersion();
                if (v.protocolVersion() != 777) errors.add("Protocol 777 required, found " + v.protocolVersion());
                if (v.dataVersion().version() != 5023) errors.add("Data version 5023 required, found " + v.dataVersion().version());
            } catch (LinkageError e) {
                errors.add("Cannot read the game's version info: " + e);
            }
        }
        if (!errors.isEmpty()) {
            LOG.error("SeedGen Vulkanamium is DISABLED:\n - {}", String.join("\n - ", errors));
            return;
        }
        Commands.register();
        LodRenderer.register();
        IrisCompat.assign(LodRenderer.PIPELINE);
        active = true;
    }

    private static String version(String id) {
        return FabricLoader.getInstance().getModContainer(id)
                .map(c -> c.getMetadata().getVersion().getFriendlyString()).orElse(null);
    }
}
