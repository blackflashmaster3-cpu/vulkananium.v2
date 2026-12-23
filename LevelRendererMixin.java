package dev.seedgen.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.mojang.renderpearl.api.commands.RenderPass;
import com.mojang.renderpearl.api.textures.GpuSampler;
import com.mojang.renderpearl.api.textures.GpuTextureView;
import dev.seedgen.LodRenderer;
import dev.seedgen.SeedGenMod;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.chunk.ChunkSectionLayerGroup;
import net.minecraft.client.renderer.chunk.ChunkSectionsToRender;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** require = 0: on a mismatched game version this is skipped instead of crashing. */
@Mixin(LevelRenderer.class)
public class LevelRendererMixin {
    @WrapOperation(method = "executeClassicTransparency", require = 0, at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/renderer/chunk/ChunkSectionsToRender;renderGroup(Lnet/minecraft/client/renderer/chunk/ChunkSectionLayerGroup;Lcom/mojang/renderpearl/api/commands/RenderPass;Lcom/mojang/renderpearl/api/textures/GpuSampler;Lcom/mojang/renderpearl/api/textures/GpuTextureView;Z)V"))
    private void seedgen$drawLod(ChunkSectionsToRender instance, ChunkSectionLayerGroup group, RenderPass pass,
                                 GpuSampler sampler, GpuTextureView atlas, boolean wireframe, Operation<Void> original) {
        original.call(instance, group, pass, sampler, atlas, wireframe);
        if (SeedGenMod.active) LodRenderer.draw(pass);
    }
}
