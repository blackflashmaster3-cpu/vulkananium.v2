package dev.seedgen;

import net.minecraft.client.multiplayer.ClientLevel;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicInteger;

/** Predicts chunks on worker threads and keeps them in memory for the renderer. */
final class Job {
    /** 4x4 cells per chunk, each 4x4 blocks. */
    static final class Tile {
        private final int cx, cz;
        private final short[] height;
        private final int[] color;
        // Mesh cache, only touched by the render thread.
        int[] mesh;
        int meshKey;

        Tile(int cx, int cz, short[] height, int[] color) {
            this.cx = cx;
            this.cz = cz;
            this.height = height;
            this.color = color;
        }

        int cx() { return cx; }
        int cz() { return cz; }
        short[] height() { return height; }
        int[] color() { return color; }
    }

    final ClientLevel level;
    final Map<Long, Tile> tiles = new ConcurrentHashMap<>();
    private final AtomicInteger next = new AtomicInteger();
    private final List<Spiral.Pos> offsets;
    private final Predictor predictor;
    private final int centerX, centerZ, threads;
    private final Palette palette = Palette.load();
    private volatile boolean running = true;
    private volatile boolean failed;

    Job(Predictor predictor, ClientLevel level, int centerX, int centerZ, Config config) {
        this.predictor = predictor;
        this.level = level;
        this.centerX = centerX;
        this.centerZ = centerZ;
        this.threads = config.threads;
        this.offsets = Spiral.offsets(config.radius);
    }

    int total() { return offsets.size(); }
    int done() { return tiles.size(); }
    boolean failed() { return failed; }
    void stop() { running = false; }

    static long key(int cx, int cz) {
        return ((long) cx << 32) | (cz & 0xFFFFFFFFL);
    }

    void start() {
        for (int i = 0; i < threads; i++) {
            Thread t = new Thread(this::work, "seedgen-" + i);
            t.setDaemon(true);
            t.setPriority(Thread.MIN_PRIORITY);
            t.start();
        }
    }

    private void work() {
        int i;
        while (running && (i = next.getAndIncrement()) < offsets.size()) {
            int cx = centerX + offsets.get(i).x(), cz = centerZ + offsets.get(i).z();
            try {
                short[] height = new short[16];
                int[] color = new int[16];
                for (int c = 0; c < 16; c++) {
                    var col = predictor.column(cx * 16 + (c % 4) * 4 + 2, cz * 16 + (c / 4) * 4 + 2, palette);
                    height[c] = (short) ((col.water() ? 62 : col.top()) + 1);
                    color[c] = col.color();
                }
                tiles.put(key(cx, cz), new Tile(cx, cz, height, color));
            } catch (Exception e) {
                SeedGenMod.LOG.error("Generation stopped at chunk {},{}", cx, cz, e);
                failed = true;
                running = false;
            }
        }
    }
}
