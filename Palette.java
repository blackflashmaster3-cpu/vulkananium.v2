package dev.seedgen;

import com.mojang.blaze3d.platform.NativeImage;
import net.minecraft.client.Minecraft;
import net.minecraft.resources.Identifier;
import java.io.InputStream;

/** Average block texture colors from the active resource packs. Load on the client thread. */
record Palette(int grass, int leaves, int sand, int terracotta, int snow, int stone, int water) {
    static Palette load() {
        return new Palette(
                average("grass_block_top", 0x969696), average("oak_leaves", 0x808080),
                average("sand", 0xD8CC93), average("terracotta", 0x985E43),
                average("snow", 0xF0F8F8), average("stone", 0x7E7E7E), average("water_still", 0xB0B0B0));
    }

    private static int average(String name, int fallback) {
        var id = Identifier.fromNamespaceAndPath("minecraft", "textures/block/" + name + ".png");
        var resource = Minecraft.getInstance().getResourceManager().getResource(id);
        if (resource.isEmpty()) return fallback;
        try (InputStream in = resource.get().open(); NativeImage image = NativeImage.read(in)) {
            long r = 0, g = 0, b = 0, n = 0;
            for (int y = 0; y < image.getHeight(); y++) {
                for (int x = 0; x < image.getWidth(); x++) {
                    int p = image.getPixel(x, y); // ARGB
                    if ((p >>> 24) < 128) continue;
                    r += (p >> 16) & 255;
                    g += (p >> 8) & 255;
                    b += p & 255;
                    n++;
                }
            }
            return n == 0 ? fallback : (int) ((r / n) << 16 | (g / n) << 8 | (b / n));
        } catch (Exception e) {
            SeedGenMod.LOG.warn("Could not read {}", id, e);
            return fallback;
        }
    }

    static int tint(int color, int tint) {
        int r = ((color >> 16) & 255) * ((tint >> 16) & 255) / 255;
        int g = ((color >> 8) & 255) * ((tint >> 8) & 255) / 255;
        int b = (color & 255) * (tint & 255) / 255;
        return r << 16 | g << 8 | b;
    }
}
