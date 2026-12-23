package dev.seedgen;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import net.fabricmc.loader.api.FabricLoader;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.Map;

final class Config {
    int radius = 64;
    int threads = Math.max(1, Runtime.getRuntime().availableProcessors() / 2);
    Map<String, Long> seeds = new HashMap<>();

    private static final Path FILE = FabricLoader.getInstance().getConfigDir().resolve("seedgen.json");
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();

    static Config load() {
        Config c = new Config();
        try {
            if (Files.exists(FILE)) c = GSON.fromJson(Files.readString(FILE), Config.class);
        } catch (IOException | RuntimeException e) {
            SeedGenMod.LOG.warn("Bad config, using defaults", e);
        }
        if (c == null) c = new Config();
        c.radius = Math.clamp(c.radius, 1, 512);
        c.threads = Math.clamp(c.threads, 1, 256);
        if (c.seeds == null) c.seeds = new HashMap<>();
        return c;
    }

    void save() {
        try {
            Files.writeString(FILE, GSON.toJson(this));
        } catch (IOException e) {
            SeedGenMod.LOG.warn("Could not save config", e);
        }
    }
}
