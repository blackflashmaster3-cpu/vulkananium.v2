package dev.seedgen;

import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.arguments.StringArgumentType;
import net.fabricmc.fabric.api.client.command.v2.ClientCommandRegistrationCallback;
import net.fabricmc.fabric.api.client.command.v2.FabricClientCommandSource;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.levelgen.Heightmap;

import static net.fabricmc.fabric.api.client.command.v2.ClientCommands.argument;
import static net.fabricmc.fabric.api.client.command.v2.ClientCommands.literal;

final class Commands {
    private static final Config config = Config.load();
    private static Job job;
    private static int request;

    static void register() {
        ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> stop());
        ClientCommandRegistrationCallback.EVENT.register((dispatcher, access) -> dispatcher.register(literal("seedgen")
            .then(literal("start")
                .executes(c -> start(c.getSource(), null))
                .then(argument("seed", StringArgumentType.greedyString())
                    .executes(c -> start(c.getSource(), StringArgumentType.getString(c, "seed")))))
            .then(literal("stop").executes(c -> { stop(); return say(c.getSource(), "Stopped and cleared."); }))
            .then(literal("status").executes(c -> say(c.getSource(), job == null ? "Idle."
                : job.done() + " of " + job.total() + " chunks"
                    + (job.failed() ? ". Stopped on an error, see the log." : "")
                    + (LodRenderer.drawn() ? "" : ". Nothing drawn yet."))))
            .then(literal("radius").then(argument("chunks", IntegerArgumentType.integer(1, 512)).executes(c -> {
                config.radius = IntegerArgumentType.getInteger(c, "chunks");
                config.save();
                return say(c.getSource(), "Radius " + config.radius);
            })))
            .then(literal("threads").then(argument("count", IntegerArgumentType.integer(1, 256)).executes(c -> {
                config.threads = IntegerArgumentType.getInteger(c, "count");
                config.save();
                return say(c.getSource(), "Threads " + config.threads);
            })))));
    }

    static void stop() {
        request++;
        if (job != null) job.stop();
        job = null;
    }

    static Job job() { return job; }

    private static int say(FabricClientCommandSource source, String text) {
        source.sendFeedback(Component.literal("[SeedGen] " + text));
        return 1;
    }

    private static int start(FabricClientCommandSource source, String seedText) {
        Minecraft mc = Minecraft.getInstance();
        var level = mc.level;
        var player = mc.player;
        if (level == null || player == null || level.dimension() != Level.OVERWORLD)
            return say(source, "Overworld only.");

        var server = mc.getCurrentServer();
        var local = mc.getSingleplayerServer();
        String key = server != null ? server.ip
                : local != null ? "sp:" + local.getWorldData().getLevelName() : "singleplayer";
        Long seed = seedText != null ? Long.valueOf(parseSeed(seedText.trim())) : config.seeds.get(key);
        if (seed == null) return say(source, "Use /seedgen start <seed>");

        stop();
        int id = request;
        int cx = player.getBlockX() >> 4, cz = player.getBlockZ() >> 4;
        // Read real heights on the client thread, then compare off-thread.
        int[][] real = new int[25][];
        for (int i = 0; i < 25; i++) {
            int x = player.getBlockX() + (i % 5 - 2) * 16, z = player.getBlockZ() + (i / 5 - 2) * 16;
            if (level.getChunkSource().hasChunk(x >> 4, z >> 4))
                real[i] = new int[]{x, z, level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x, z) - 1};
        }
        long s = seed;
        Palette palette = Palette.load();
        say(source, "Checking the seed against nearby terrain...");
        Thread.ofPlatform().daemon().start(() -> {
            try {
                Predictor predictor = new Predictor(s);
                int tested = 0, matched = 0;
                for (int[] p : real) {
                    if (p == null) continue;
                    var c = predictor.column(p[0], p[1], palette);
                    int expected = c.water() ? 62 : c.top();
                    tested++;
                    if (Math.abs(expected - p[2]) <= 4) matched++;
                }
                boolean ok = tested >= 9 && matched * 10 >= tested * 6;
                String report = matched + "/" + tested + " heights match";
                mc.execute(() -> {
                    if (id != request || mc.level != level) return;
                    if (!ok) {
                        say(source, "Not generating: " + report + ". Check the seed, or move to natural terrain.");
                        return;
                    }
                    config.seeds.put(key, s);
                    config.save();
                    job = new Job(predictor, level, cx, cz, config);
                    job.start();
                    say(source, report + ". Generating " + job.total() + " chunks.");
                });
            } catch (Throwable e) {
                SeedGenMod.LOG.error("Could not set up prediction", e);
                mc.execute(() -> say(source, "Setup failed, see the log."));
            }
        });
        return 1;
    }

    /** Same rule as vanilla: a number is used as is, any other text is hashed. */
    private static long parseSeed(String s) {
        try {
            return Long.parseLong(s);
        } catch (NumberFormatException e) {
            return s.hashCode();
        }
    }
}
