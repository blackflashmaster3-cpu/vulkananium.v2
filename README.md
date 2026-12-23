# SeedGen Vulkanamium 0.2.0 (not yet compiled)

Predicts distant Overworld terrain from a known seed and draws it with its own renderer.

## Get the jar
Put these files in a GitHub repository (including .github/workflows/build.yml), open Actions,
run "Build jar" and download `seedgen-jar`. Locally: JDK 25 and `gradle build`.

## Use
Needs Fabric API. `/seedgen start <seed>`, `status`, `stop`, `radius <1-512>`, `threads <1-256>`.
Turn Improved Transparency off. If far terrain is cut off, raise Cloud Distance.

## Limits
- Iris shader packs are untested (basic program only, no shadows). No fog or lighting. No Xaero or JourneyMap integration.
- No trees, caves, structures or custom worldgen. Colors come from resource pack textures and biome tints;
  run `stop` then `start` after changing packs.
- Terrain is kept in memory only and centered where you ran `start`.
- The mesh is cached per chunk but uploaded every frame, so large radii cost FPS. Start at radius 16.
