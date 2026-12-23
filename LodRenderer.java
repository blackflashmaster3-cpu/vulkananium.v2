package dev.seedgen;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.renderpearl.api.commands.RenderPass;
import com.mojang.renderpearl.api.pipeline.DepthStencilState;
import com.mojang.renderpearl.api.pipeline.RenderPipeline;
import it.unimi.dsi.fastutil.ints.IntArrayList;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelRenderEvents;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelTerrainRenderContext;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.client.renderer.StagedVertexBuffer;
import net.minecraft.resources.Identifier;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import org.joml.Vector3f;
import org.joml.Vector4f;
import java.util.Optional;

/** Goes through Mojang's render API, so the same code serves OpenGL and Vulkan. */
public final class LodRenderer {
    static final RenderPipeline PIPELINE = RenderPipelines.register(
            RenderPipeline.builder(RenderPipelines.DEBUG_FILLED_SNIPPET)
                    .withLocation(Identifier.fromNamespaceAndPath("seedgen_vulkanamium", "pipeline/lod"))
                    .withDepthStencilState(Optional.of(DepthStencilState.DEFAULT))
                    .withCull(false)
                    .build());
    private static final StagedVertexBuffer BUFFER = new StagedVertexBuffer(() -> "SeedGen LOD", 16 * 1024 * 1024);
    private static StagedVertexBuffer.Draw draw;
    private static boolean drawn;

    static boolean drawn() { return drawn; }

    static void register() {
        LevelRenderEvents.BEFORE_RENDER_PASS.register(LodRenderer::prepare);
        LevelRenderEvents.END_MAIN.register(context -> BUFFER.endFrame());
    }

    private static void prepare(LevelTerrainRenderContext context) {
        draw = null;
        drawn &= Commands.job() != null;
        Job job = Commands.job();
        Minecraft mc = Minecraft.getInstance();
        if (job == null || mc.player == null) return;
        if (mc.level != job.level) { // dimension or server changed
            Commands.stop();
            return;
        }
        Vec3 cam = context.levelState().cameraRenderState.pos;
        Vec3 look = mc.player.getViewVector(1f);
        // Front third-person view looks the opposite way to the player.
        if (mc.options.getCameraType().isMirrored()) look = look.scale(-1);
        int view = mc.options.getEffectiveRenderDistance();
        int camX = (int) Math.floor(cam.x) >> 4, camZ = (int) Math.floor(cam.z) >> 4;
        VertexConsumer out = null;

        for (Job.Tile t : job.tiles.values()) {
            int dx = t.cx() - camX, dz = t.cz() - camZ;
            // Real chunks load in a rounded shape, not a square.
            long nx = Math.max(0, Math.abs(dx) - 1), nz = Math.max(0, Math.abs(dz) - 1);
            if (nx * nx + nz * nz < (long) view * view && mc.level.getChunkSource().hasChunk(t.cx(), t.cz())) continue;
            // Skip what is behind the camera.
            if (Math.abs(look.y) < 0.7 && dx * look.x + dz * look.z < -2) continue;
            if (out == null) {
                var format = PIPELINE.getVertexFormatBinding(0);
                draw = BUFFER.appendDraw(format, PIPELINE.getPrimitiveTopology(), null);
                out = BUFFER.getVertexBuilder(draw);
            }
            int step = dx * dx + dz * dz < 24 * 24 ? 1 : 4; // 4-block cells near, 16-block far
            emit(out, mesh(job, t, step), t.cx() * 16, t.cz() * 16, cam);
        }
        if (out != null) BUFFER.upload();
    }

    /** Builds a chunk's quads once, and again only when its detail or neighbours change. */
    private static int[] mesh(Job job, Job.Tile t, int step) {
        // Both neighbours were present last time: nothing can have changed.
        if (t.mesh != null && t.meshKey == (step | 24)) return t.mesh;
        Job.Tile east = job.tiles.get(Job.key(t.cx() + 1, t.cz()));
        Job.Tile south = job.tiles.get(Job.key(t.cx(), t.cz() + 1));
        int key = step | (east != null ? 8 : 0) | (south != null ? 16 : 0);
        if (t.mesh != null && t.meshKey == key) return t.mesh;

        // A flat one-color chunk (most ocean) needs only one top quad.
        boolean flat = true;
        for (int c = 1; c < 16 && flat; c++)
            flat = t.height()[c] == t.height()[0] && t.color()[c] == t.color()[0];
        int cells = flat ? 4 : step, size = cells * 4;

        IntArrayList q = new IntArrayList();
        for (int cz = 0; cz < 4; cz += cells) {
            for (int cx = 0; cx < 4; cx += cells) {
                int c = cz * 4 + cx, h = t.height()[c], rgb = t.color()[c];
                int x = cx * 4, z = cz * 4;
                add(q, 0, x, z, size, h, h, rgb);
                // East and south walls, checked every 4 blocks so coarse cells leave fewer gaps.
                for (int i = 0; i < size; i += 4) {
                    wall(q, t, east, x + size, z + i, 1, x + size, z + i, h, rgb);
                    wall(q, t, south, x + i, z + size, 2, x + i, z + size, h, rgb);
                }
            }
        }
        t.mesh = q.toIntArray();
        t.meshKey = key;
        return t.mesh;
    }

    private static void wall(IntArrayList q, Job.Tile own, Job.Tile neighbour, int nx, int nz,
                             int kind, int x, int z, int h, int rgb) {
        Job.Tile t = nx < 16 && nz < 16 ? own : neighbour;
        if (t == null) return;
        int c = ((nz & 15) / 4) * 4 + (nx & 15) / 4;
        int other = t.height()[c];
        // The higher side owns the cliff face, so a shore is not painted water blue.
        if (other != h) add(q, kind, x, z, 4, h, other, other > h ? t.color()[c] : rgb);
    }

    private static void add(IntArrayList q, int kind, int x, int z, int size, int y, int other, int rgb) {
        q.add(kind | x << 2 | z << 7 | size << 12);
        q.add((y & 0xFFFF) | other << 16);
        q.add(rgb);
    }

    private static void emit(VertexConsumer out, int[] m, int baseX, int baseZ, Vec3 cam) {
        for (int i = 0; i < m.length; i += 3) {
            int kind = m[i] & 3, size = m[i] >> 12, rgb = m[i + 2];
            float x0 = (float) (baseX + ((m[i] >> 2) & 31) - cam.x), x1 = x0 + size;
            float z0 = (float) (baseZ + ((m[i] >> 7) & 31) - cam.z), z1 = z0 + size;
            float y = (float) ((short) m[i + 1] - cam.y), o = (float) ((m[i + 1] >> 16) - cam.y);
            if (kind == 0) quad(out, rgb, 1f, x0, y, z1, x1, y, z1, x1, y, z0, x0, y, z0);
            else if (kind == 1) quad(out, rgb, 0.7f, x0, y, z0, x0, y, z1, x0, o, z1, x0, o, z0);
            else quad(out, rgb, 0.55f, x0, y, z0, x1, y, z0, x1, o, z0, x0, o, z0);
        }
    }

    private static void quad(VertexConsumer out, int rgb, float shade, float... p) {
        float r = ((rgb >> 16) & 255) / 255f * shade;
        float g = ((rgb >> 8) & 255) / 255f * shade;
        float b = (rgb & 255) / 255f * shade;
        for (int i = 0; i < 12; i += 3) out.addVertex(p[i], p[i + 1], p[i + 2]).setColor(r, g, b, 1f);
    }

    /** Called from the level renderer mixin, inside the open render pass. */
    public static void draw(RenderPass pass) {
        if (draw == null) return;
        var info = BUFFER.getExecuteInfo(draw);
        if (info == null) return;
        var transforms = RenderSystem.getDynamicUniforms().writeTransform(
                RenderSystem.getModelViewMatrixCopy(), new Vector4f(1, 1, 1, 1), new Vector3f(), new Matrix4f());
        pass.setPipeline(RenderSystem.getCompiledPipeline(PIPELINE));
        RenderSystem.bindDefaultUniforms(pass);
        pass.setUniform("DynamicTransforms", transforms);
        pass.setVertexBuffer(0, info.vertexBuffer().slice());
        pass.setIndexBuffer(info.indexBuffer(), info.indexType());
        pass.drawIndexed(info.indexCount(), 1, info.firstIndex(), info.baseVertex(), 0);
        drawn = true;
    }
}
