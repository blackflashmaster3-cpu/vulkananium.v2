package dev.seedgen;

import net.minecraft.core.registries.Registries;
import net.minecraft.data.registries.VanillaRegistries;
import net.minecraft.world.level.LevelHeightAccessor;
import net.minecraft.world.level.NoiseColumn;
import net.minecraft.world.level.biome.BiomeSource;
import net.minecraft.world.level.biome.MultiNoiseBiomeSource;
import net.minecraft.world.level.biome.MultiNoiseBiomeSourceParameterLists;
import net.minecraft.world.level.levelgen.NoiseBasedChunkGenerator;
import net.minecraft.world.level.levelgen.NoiseGeneratorSettings;
import net.minecraft.world.level.levelgen.RandomState;

/** Vanilla overworld density functions run locally. No carvers, features or structures. */
final class Predictor {
    private final BiomeSource biomes;
    private final NoiseBasedChunkGenerator generator;
    private final RandomState random;
    private final LevelHeightAccessor height = LevelHeightAccessor.create(-64, 384);

    record Column(int top, int color, boolean water) {}

    Predictor(long seed) {
        var lookup = VanillaRegistries.createLookup();
        biomes = MultiNoiseBiomeSource.createFromPreset(
                lookup.lookupOrThrow(Registries.MULTI_NOISE_BIOME_SOURCE_PARAMETER_LIST)
                        .getOrThrow(MultiNoiseBiomeSourceParameterLists.OVERWORLD));
        var settings = lookup.lookupOrThrow(Registries.NOISE_SETTINGS).getOrThrow(NoiseGeneratorSettings.OVERWORLD);
        generator = new NoiseBasedChunkGenerator(biomes, settings);
        random = RandomState.create(lookup, NoiseGeneratorSettings.OVERWORLD, seed);
    }

    /** y of the highest solid block, plus an approximate map color chosen by biome. */
    Column column(int x, int z, Palette palette) {
        NoiseColumn col = generator.getBaseColumn(x, z, height, random);
        int y = 319;
        while (y > -64 && (col.getBlock(y).isAir() || !col.getBlock(y).getFluidState().isEmpty())) y--;
        boolean water = y < 62 && !col.getBlock(y + 1).getFluidState().isEmpty();

        var holder = biomes.getNoiseBiome(x >> 2, Math.max(y, 63) >> 2, z >> 2, random.sampler());
        String biome = holder.unwrapKey().map(k -> k.identifier().getPath()).orElse("plains");
        var info = holder.value();
        int color;
        // Order matters: snowy_beach is snow, stony_peaks is stone.
        if (water) color = Palette.tint(palette.water(), info.getWaterColor() & 0xFFFFFF);
        else if (biome.contains("stony")) color = palette.stone();
        else if (biome.contains("snowy") || biome.contains("frozen") || biome.contains("peaks")) color = palette.snow();
        else if (biome.contains("desert") || biome.contains("beach")) color = palette.sand();
        else if (biome.contains("badlands")) color = palette.terracotta();
        else if (biome.contains("forest") || biome.contains("jungle") || biome.contains("taiga"))
            color = Palette.tint(palette.leaves(), info.getFoliageColor() & 0xFFFFFF);
        else color = Palette.tint(palette.grass(), info.getGrassColor(x, z) & 0xFFFFFF);
        return new Column(y, color, water);
    }
}
