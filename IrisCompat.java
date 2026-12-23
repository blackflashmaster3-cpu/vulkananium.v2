package dev.seedgen;

import com.mojang.renderpearl.api.pipeline.RenderPipeline;
import net.fabricmc.loader.api.FabricLoader;

/** Hands our pipeline to the shader pack. Reflection, so Iris is not needed to build or run. */
final class IrisCompat {
    static void assign(RenderPipeline pipeline) {
        if (!FabricLoader.getInstance().isModLoaded("iris")) return;
        try {
            Class<?> api = Class.forName("net.irisshaders.iris.api.v0.IrisApi");
            Class<?> program = Class.forName("net.irisshaders.iris.api.v0.IrisProgram");
            Object basic = program.getField("BASIC").get(null);
            api.getMethod("assignPipeline", RenderPipeline.class, program)
                    .invoke(api.getMethod("getInstance").invoke(null), pipeline, basic);
        } catch (ReflectiveOperationException | LinkageError e) {
            SeedGenMod.LOG.warn("Could not register with Iris; terrain may be invisible with shaders", e);
        }
    }
}
