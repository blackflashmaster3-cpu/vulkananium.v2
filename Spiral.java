package dev.seedgen;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

public final class Spiral {
    public record Pos(int x, int z) {}

    /** Chunk offsets within a circle, nearest first. */
    public static List<Pos> offsets(int radius) {
        List<Pos> out = new ArrayList<>();
        for (int x = -radius; x <= radius; x++)
            for (int z = -radius; z <= radius; z++)
                if (x * x + z * z <= radius * radius) out.add(new Pos(x, z));
        out.sort(Comparator.comparingInt(p -> p.x() * p.x() + p.z() * p.z()));
        return out;
    }
}
